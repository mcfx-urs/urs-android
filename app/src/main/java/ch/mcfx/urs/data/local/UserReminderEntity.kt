package ch.mcfx.urs.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local, always-available mirror of one standalone reminder
 * (mcfx-urs/urs-android#126) — same offline-first shape as
 * [BodyMeasurementEntity].
 */
@Entity(tableName = "user_reminder")
data class UserReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // Null until this row has been confirmed by the backend — the real reminder_id.
    val serverId: String? = null,
    // Links back to the OutboxMutationEntity row still driving this reminder's sync, null once synced.
    val outboxId: Long? = null,
    val title: String,
    // yyyy-MM-dd HH:mm:ss, local time.
    val remindAt: String,
    // [STATUS_OPEN] or [STATUS_DONE].
    val status: String = STATUS_OPEN,
    val syncStatus: SyncStatus,
) {
    companion object {
        const val STATUS_OPEN = "open"
        const val STATUS_DONE = "done"
    }
}
