package ch.mcfx.urs.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local, always-available mirror of one body scale reading
 * (mcfx-urs/urs-android#128) — same offline-first shape as [AssetItemEntity].
 * Every value is optional: a reading may lack some of them.
 */
@Entity(tableName = "body_measurement")
data class BodyMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // Null until this row has been confirmed by the backend — the real body_measurement_id.
    val serverId: String? = null,
    // Links back to the OutboxMutationEntity row still driving this reading's sync, null once synced.
    val outboxId: Long? = null,
    // yyyy-MM-dd HH:mm:ss, local time.
    val measuredAt: String,
    val weightKg: Double? = null,
    val fatPercent: Double? = null,
    val musclePercent: Double? = null,
    val waterPercent: Double? = null,
    val boneKg: Double? = null,
    val bmi: Double? = null,
    val pulseBpm: Int? = null,
    val syncStatus: SyncStatus,
)
