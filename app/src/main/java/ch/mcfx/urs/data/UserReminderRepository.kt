package ch.mcfx.urs.data

import android.content.Context
import ch.mcfx.urs.data.local.OutboxDao
import ch.mcfx.urs.data.local.OutboxMutationEntity
import ch.mcfx.urs.data.local.OutboxUserReminderDeletePayload
import ch.mcfx.urs.data.local.OutboxUserReminderPayload
import ch.mcfx.urs.data.local.OutboxUserReminderUpdatePayload
import ch.mcfx.urs.data.local.SyncStatus
import ch.mcfx.urs.data.local.UserReminderDao
import ch.mcfx.urs.data.local.UserReminderEntity
import ch.mcfx.urs.data.remote.UrsApi
import ch.mcfx.urs.data.remote.UserReminderDto
import ch.mcfx.urs.data.sync.PullCursorStore
import ch.mcfx.urs.data.sync.PullOutcome
import ch.mcfx.urs.data.sync.SyncManager
import ch.mcfx.urs.data.sync.pullCatching
import ch.mcfx.urs.data.sync.pullDelta
import ch.mcfx.urs.notifications.UserReminderAlarmScheduler
import ch.mcfx.urs.notifications.UserReminderAlertStore
import ch.mcfx.urs.notifications.UserReminderNotifier
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Standalone reminders (mcfx-urs/urs-android#126) — same offline-first
 * Room+Outbox shape as [BodyMeasurementRepository]. Every change also
 * re-arms the exact alarm of the reminder; [alertIfDue] is what a fired alarm
 * (and a reminder found overdue after a reboot or pull) ends up in.
 */
class UserReminderRepository(
    private val context: Context,
    private val api: UrsApi,
    private val dao: UserReminderDao,
    private val outboxDao: OutboxDao,
    private val syncManager: SyncManager,
    private val applicationScope: CoroutineScope,
    private val json: Json,
    private val cursorStore: PullCursorStore,
    private val alertStore: UserReminderAlertStore,
) {
    fun observeReminders(): Flow<List<UserReminderEntity>> = dao.observeAll()

    suspend fun getReminder(localId: Long): UserReminderEntity? = dao.getById(localId)

    suspend fun create(title: String, remindAt: String) {
        val payload = OutboxUserReminderPayload(title = title, remindAt = remindAt)
        val outboxId = outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_CREATE_USER_REMINDER,
                payloadJson = json.encodeToString(payload),
                createdAt = System.currentTimeMillis(),
            ),
        )
        val localId = dao.upsert(
            UserReminderEntity(outboxId = outboxId, title = title, remindAt = remindAt, syncStatus = SyncStatus.PENDING),
        )
        rearm(localId)
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun update(localId: Long, title: String, remindAt: String, status: String) {
        dao.updateFields(localId, title, remindAt, status, SyncStatus.PENDING)
        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_UPDATE_USER_REMINDER,
                payloadJson = json.encodeToString(
                    OutboxUserReminderUpdatePayload(
                        localReminderId = localId, title = title, remindAt = remindAt, status = status,
                    ),
                ),
                createdAt = System.currentTimeMillis(),
            ),
        )
        rearm(localId)
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun markDone(localId: Long) {
        val current = dao.getById(localId) ?: return
        update(localId, current.title, current.remindAt, UserReminderEntity.STATUS_DONE)
    }

    /** Reopens a done reminder at its time, or moves an open one [minutes] from now. */
    suspend fun snooze(localId: Long, minutes: Int) {
        val current = dao.getById(localId) ?: return
        val remindAt = LocalDateTime.now().plusMinutes(minutes.toLong()).withSecond(0).withNano(0).format(STORE_FORMAT)
        update(localId, current.title, remindAt, UserReminderEntity.STATUS_OPEN)
    }

    suspend fun delete(localId: Long) {
        val current = dao.getById(localId) ?: return
        current.outboxId?.let { outboxDao.delete(it) }
        dao.delete(localId)
        forget(localId)

        val serverId = current.serverId ?: return
        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_DELETE_USER_REMINDER,
                payloadJson = json.encodeToString(OutboxUserReminderDeletePayload(serverId = serverId)),
                createdAt = System.currentTimeMillis(),
            ),
        )
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun refreshFromBackend(): PullOutcome {
        syncManager.syncNow()
        val outcome = pullCatching("UserReminderRepository") {
            cursorStore.pullDelta(
                domain = CURSOR_KEY,
                hasLocalData = { dao.count() > 0 },
                fetch = { since -> api.getUserRemindersDelta(since) },
                applyFull = { items ->
                    val before = dao.getSyncedIds()
                    dao.upsertFromServer(items.map { it.toEntity() })
                    val after = dao.getSyncedIds().toSet()
                    before.filter { it !in after }.forEach { forget(it) }
                },
                applyDelta = { items, deletedIds ->
                    items.forEach { dao.upsertOne(it.toEntity()) }
                    deletedIds.forEach { deleteSyncedFromServer(it) }
                },
            )
        }
        rearmAll()
        return outcome
    }

    // Delta-pull delete of a reminder removed on the server; rows with a pending local change are left alone.
    private suspend fun deleteSyncedFromServer(serverId: String) {
        val localId = dao.findLocalIdByServerId(serverId) ?: return
        val row = dao.getById(localId) ?: return
        if (row.syncStatus != SyncStatus.SYNCED) return
        dao.delete(localId)
        forget(localId)
    }

    /**
     * Re-arms the alarm of every open reminder: one in the future gets an
     * exact alarm, one whose time passed without an alert yet fires now, one
     * that already alerted for its current time stays silent (overdue in the
     * list). Called after every pull and after a reboot.
     */
    suspend fun rearmAll() {
        dao.getOpen().forEach { rearm(it) }
    }

    private suspend fun rearm(localId: Long) {
        val reminder = dao.getById(localId)
        if (reminder == null) {
            forget(localId)
        } else {
            rearm(reminder)
        }
    }

    private suspend fun rearm(reminder: UserReminderEntity) {
        if (reminder.status != UserReminderEntity.STATUS_OPEN) {
            forget(reminder.id)
            return
        }
        UserReminderAlarmScheduler.cancel(context, reminder.id)
        if (alertStore.lastAlertedFor(reminder.id) == reminder.remindAt) return
        val triggerAt = reminder.triggerAtMillis() ?: return
        if (triggerAt <= System.currentTimeMillis()) {
            alertIfDue(reminder.id)
        } else {
            UserReminderAlarmScheduler.schedule(context, reminder.id, triggerAt)
        }
    }

    /** Shows the alert of [localId] if it is still open, due and has not alerted for its current time. */
    suspend fun alertIfDue(localId: Long) {
        val reminder = dao.getById(localId) ?: return
        if (reminder.status != UserReminderEntity.STATUS_OPEN) return
        if (alertStore.lastAlertedFor(localId) == reminder.remindAt) return
        val triggerAt = reminder.triggerAtMillis() ?: return
        if (triggerAt > System.currentTimeMillis() + EARLY_TOLERANCE_MILLIS) return
        alertStore.markAlerted(localId, reminder.remindAt)
        UserReminderNotifier.show(context, reminder)
    }

    private fun forget(localId: Long) {
        UserReminderAlarmScheduler.cancel(context, localId)
        UserReminderNotifier.cancel(context, localId)
        alertStore.forget(localId)
    }

    private companion object {
        const val CURSOR_KEY = "UserReminder"
        // AlarmManager may deliver a few seconds early; the stored time has no seconds.
        const val EARLY_TOLERANCE_MILLIS = 5_000L
        val STORE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}

private fun UserReminderEntity.triggerAtMillis(): Long? = runCatching {
    LocalDateTime.parse(remindAt, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}.getOrNull()

private fun UserReminderDto.toEntity() = UserReminderEntity(
    serverId = id, outboxId = null, title = title, remindAt = remindAt, status = status,
    syncStatus = SyncStatus.SYNCED,
)
