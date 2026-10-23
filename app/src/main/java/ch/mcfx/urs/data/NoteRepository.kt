package ch.mcfx.urs.data

import android.content.Context
import ch.mcfx.urs.auth.AuthTokenStore
import ch.mcfx.urs.beer.BeerStats
import ch.mcfx.urs.data.local.NoteDao
import ch.mcfx.urs.data.local.NoteEntity
import ch.mcfx.urs.data.local.NoteWithTags
import ch.mcfx.urs.data.local.OutboxDao
import ch.mcfx.urs.data.local.OutboxMutationEntity
import ch.mcfx.urs.data.local.OutboxNoteCreatePayload
import ch.mcfx.urs.data.local.OutboxNoteDeletePayload
import ch.mcfx.urs.data.local.OutboxNoteStatusPayload
import ch.mcfx.urs.data.local.OutboxNoteUpdatePayload
import ch.mcfx.urs.data.local.SyncStatus
import ch.mcfx.urs.data.local.TagDao
import ch.mcfx.urs.data.local.TagEntity
import ch.mcfx.urs.data.local.localIdStandIn
import ch.mcfx.urs.data.local.localNoteId
import ch.mcfx.urs.data.local.publicId
import ch.mcfx.urs.data.remote.NoteDto
import ch.mcfx.urs.data.remote.UrsApi
import ch.mcfx.urs.data.sync.PullCursorStore
import ch.mcfx.urs.data.sync.PullOutcome
import ch.mcfx.urs.data.sync.SyncManager
import ch.mcfx.urs.data.sync.pullCatching
import ch.mcfx.urs.data.sync.pullDelta
import ch.mcfx.urs.notifications.NoteAlarmScheduler
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Offline-first write path for notes (GitHub issue #10) — same shape as
 * [BakingRepository], with the same device-alarm side effect (one exact
 * reminder alarm per note, [NoteAlarmScheduler]) but simpler: a note has no
 * child rows of its own kind and no parent/child sync ordering to worry
 * about, just a flat list of tags riding along in its own payload.
 */
class NoteRepository(
    private val context: Context,
    private val api: UrsApi,
    private val noteDao: NoteDao,
    private val tagDao: TagDao,
    private val tagRepository: TagRepository,
    private val outboxDao: OutboxDao,
    private val syncManager: SyncManager,
    private val tokenStore: AuthTokenStore,
    private val applicationScope: CoroutineScope,
    private val json: Json,
    private val cursorStore: PullCursorStore,
) {

    fun observeActive(): Flow<List<NoteWithTags>> = noteDao.observeWithTagsByStatus(currentUserId(), STATUS_ACTIVE)

    fun observeCompleted(): Flow<List<NoteWithTags>> = noteDao.observeWithTagsByStatus(currentUserId(), STATUS_COMPLETED)

    fun observeNote(localId: Long): Flow<NoteWithTags?> = noteDao.observeWithTagsById(localId)

    suspend fun getNote(localId: Long): NoteEntity? = noteDao.getById(localId)

    /** Resolves a note's [publicId] (a real serverId, or a not-yet-synced stand-in) back to its stable local row id — same shape as `BakingRepository.resolveLocalPlanId`. */
    suspend fun resolveLocalNoteId(noteId: String): Long? = localNoteId(noteId) ?: noteDao.findLocalIdByServerId(noteId)

    suspend fun getTags(localNoteId: Long): List<TagEntity> = tagDao.getByNoteId(localNoteId)

    suspend fun suggestTags(query: String): List<String> = tagRepository.suggest(TagDomain.NOTE, query)

    suspend fun createNote(title: String, content: String, reminderAtMillis: Long?, tags: List<String>) {
        val payload = OutboxNoteCreatePayload(title = title, content = content, reminderAtMillis = reminderAtMillis, tags = tags)
        val outboxId = outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_CREATE_NOTE,
                payloadJson = json.encodeToString(payload),
                createdAt = System.currentTimeMillis(),
            ),
        )
        val localId = noteDao.upsert(
            NoteEntity(
                outboxId = outboxId,
                userId = currentUserId(),
                title = title,
                content = content,
                reminderAtMillis = reminderAtMillis,
                status = STATUS_ACTIVE,
                syncStatus = SyncStatus.PENDING,
            ),
        )
        // Color unknown for a brand-new local-optimistic tag until the next
        // refreshFromBackend() pull resolves it - blank falls back to UrsPill's
        // own default styling, same as any other not-yet-synced placeholder.
        tagDao.insertAll(tags.map { TagEntity(noteId = localId, tagName = it, color = "") })
        reminderAtMillis?.let {
            NoteAlarmScheduler.scheduleNoteAlarm(context, alarmIdFor(localId), it, localIdStandIn(localId), title)
        }
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun updateNote(localId: Long, title: String, content: String, reminderAtMillis: Long?, tags: List<String>) {
        val current = noteDao.getById(localId) ?: return
        noteDao.updateFields(localId, title, content, reminderAtMillis, SyncStatus.PENDING)
        // Same local-optimistic placeholder as createNote - corrected by the next refreshFromBackend() pull.
        tagDao.replaceNoteTags(localId, tags.map { TagEntity(noteId = localId, tagName = it, color = "") })

        NoteAlarmScheduler.cancel(context, alarmIdFor(localId))
        if (reminderAtMillis != null && current.status == STATUS_ACTIVE) {
            NoteAlarmScheduler.scheduleNoteAlarm(context, alarmIdFor(localId), reminderAtMillis, current.publicId, title)
        }

        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_UPDATE_NOTE,
                payloadJson = json.encodeToString(
                    OutboxNoteUpdatePayload(localNoteId = localId, title = title, content = content, reminderAtMillis = reminderAtMillis, tags = tags),
                ),
                createdAt = System.currentTimeMillis(),
            ),
        )
        applicationScope.launch { syncManager.syncNow() }
    }

    /**
     * Clears just the reminder, leaving title/content/tags/status untouched
     * — routes through [updateNote] so the change is bundled into the same
     * kind of outbox update a manual edit-and-save already produces (a bare
     * local DAO write would leave the backend's copy of `reminderAtMillis`
     * unchanged, which the next sync would pull back down). Used by the
     * note-detail completion path in [setStatus] and by the reminder
     * notification's "Done" action ([ch.mcfx.urs.notifications.NoteReminderDoneReceiver]).
     */
    suspend fun clearReminder(localId: Long) {
        val current = noteDao.getById(localId) ?: return
        if (current.reminderAtMillis == null) return
        val tags = tagDao.getByNoteId(localId).map { it.tagName }
        updateNote(localId, current.title, current.content, reminderAtMillis = null, tags = tags)
    }

    /**
     * Toggles between active and completed — reopening is explicitly
     * supported, not final (GitHub issue #10's own open question, resolved
     * "yes"). A reminder on a reopened note is re-armed exactly like
     * [ch.mcfx.urs.data.BakingRepository.rearmPendingStepAlarms] handles a
     * trigger time already in the past: still handed to AlarmManager rather
     * than special-cased, so it fires almost immediately instead of being
     * silently suppressed. Completing a note clears its reminder outright
     * (GitHub issue #52) — nothing left to re-arm if it's ever reopened.
     */
    suspend fun setStatus(localId: Long, status: String) {
        if (status == STATUS_COMPLETED) clearReminder(localId)
        val current = noteDao.getById(localId) ?: return
        val completedAtMillis = if (status == STATUS_COMPLETED) System.currentTimeMillis() else null
        noteDao.updateStatus(localId, status, completedAtMillis, SyncStatus.PENDING)

        if (status == STATUS_COMPLETED) {
            NoteAlarmScheduler.cancel(context, alarmIdFor(localId))
        } else {
            current.reminderAtMillis?.let {
                NoteAlarmScheduler.scheduleNoteAlarm(context, alarmIdFor(localId), it, current.publicId, current.title)
            }
        }

        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_UPDATE_NOTE_STATUS,
                payloadJson = json.encodeToString(OutboxNoteStatusPayload(localNoteId = localId, status = status)),
                createdAt = System.currentTimeMillis(),
            ),
        )
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun deleteNote(localId: Long) {
        val current = noteDao.getById(localId) ?: return
        NoteAlarmScheduler.cancel(context, alarmIdFor(localId))
        current.outboxId?.let { outboxDao.delete(it) }
        tagDao.deleteByNoteId(localId)
        noteDao.delete(localId)

        val serverId = current.serverId ?: return
        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_DELETE_NOTE,
                payloadJson = json.encodeToString(OutboxNoteDeletePayload(serverId = serverId)),
                createdAt = System.currentTimeMillis(),
            ),
        )
        applicationScope.launch { syncManager.syncNow() }
    }

    /**
     * Re-arms every active note's reminder — called after a reboot (exact
     * alarms don't survive it) from
     * [ch.mcfx.urs.notifications.BootCompletedReceiver].
     */
    suspend fun rearmPendingReminders() {
        noteDao.getActiveWithReminder(currentUserId()).forEach { note ->
            note.reminderAtMillis?.let {
                NoteAlarmScheduler.scheduleNoteAlarm(context, alarmIdFor(note.id), it, note.publicId, note.title)
            }
        }
    }

    /**
     * Pulls the authenticated user's notes down into Room — the outbox
     * above only ever pushes local changes up, same gap
     * [LocationHistoryRepository.refreshFromBackend] closed for location
     * history. Without this, a note created on one device/install never
     * appears on another.
     */
    /**
     * [Mutex]-guarded, same shape as [SyncManager.syncNow] and
     * [PullCoordinator.pullAll] — [NotesViewModel][ch.mcfx.urs.notes.NotesViewModel]'s
     * own refresh-on-entry and [PullCoordinator]'s app-wide pull can both call
     * this independently, and without serializing them, two concurrent passes
     * interleaved their `note`/`note_tag` upserts (GitHub issue #71).
     */
    private val refreshMutex = Mutex()

    /** @return an ok [PullOutcome] if the refresh completed cleanly (see [PullCoordinator]). */
    suspend fun refreshFromBackend(): PullOutcome = refreshMutex.withLock {
        pullCatching("NoteRepository") {
            cursorStore.pullDelta(
                domain = CURSOR_KEY,
                hasLocalData = { noteDao.count() > 0 },
                fetch = { since -> api.getNotesDelta(since) },
                applyFull = { items -> items.forEach { upsertDto(it) } },
                applyDelta = { items, deletedIds ->
                    items.forEach { upsertDto(it) }
                    deletedIds.forEach { deleteSyncedByServerId(it) }
                },
            )
        }
    }

    /**
     * Stores a note the backend created on its own (a voice memo,
     * mcfx-urs/urs-android#122) and arms its reminder alarm right away,
     * without waiting for the next pull.
     */
    suspend fun adoptServerNote(dto: NoteDto) {
        upsertDto(dto)
        val note = noteDao.getSyncedByServerId(dto.id) ?: return
        val triggerAt = note.reminderAtMillis ?: return
        if (note.status == STATUS_ACTIVE && triggerAt > System.currentTimeMillis()) {
            NoteAlarmScheduler.scheduleNoteAlarm(context, alarmIdFor(note.id), triggerAt, note.publicId, note.title)
        }
    }

    private suspend fun upsertDto(dto: NoteDto) {
        val localId = noteDao.upsertFromServer(dto.toEntity(currentUserId()))
        if (localId >= 0) {
            tagDao.replaceNoteTags(localId, dto.tags.map { TagEntity(noteId = localId, tagName = it.name, color = it.color) })
        }
    }

    /** Delta-pull delete: same cleanup as [deleteNote], minus the outbox; rows with a pending local change are kept. */
    private suspend fun deleteSyncedByServerId(serverId: String) {
        val note = noteDao.getSyncedByServerId(serverId) ?: return
        NoteAlarmScheduler.cancel(context, alarmIdFor(note.id))
        tagDao.deleteByNoteId(note.id)
        noteDao.delete(note.id)
    }

    private fun currentUserId(): String = tokenStore.currentUserId.orEmpty()

    // Reserved id range — see BakingRepository.BAKING_STEP_ALARM_ID_BASE's
    // doc comment for the sibling ranges this must not collide with.
    private fun alarmIdFor(localId: Long) = NOTE_REMINDER_ID_BASE + (localId.toInt() and 0xFFFF)

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_COMPLETED = "completed"
        private const val NOTE_REMINDER_ID_BASE = 300_000
        private const val CURSOR_KEY = "Note"
    }
}

private fun String.toMillisOrNull(): Long? =
    BeerStats.parseDateTime(this)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()

private fun NoteDto.toEntity(userId: String) = NoteEntity(
    serverId = id,
    outboxId = null,
    userId = userId,
    title = title,
    content = content,
    reminderAtMillis = reminderAt.toMillisOrNull(),
    status = status,
    completedAtMillis = completedAt.toMillisOrNull(),
    syncStatus = SyncStatus.SYNCED,
)
