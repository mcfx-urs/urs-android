package ch.mcfx.urs.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyMeasurementDao {

    @Query("SELECT * FROM body_measurement ORDER BY measuredAt DESC, id DESC")
    fun observeAll(): Flow<List<BodyMeasurementEntity>>

    @Query("SELECT * FROM body_measurement WHERE id = :id")
    suspend fun getById(id: Long): BodyMeasurementEntity?

    @Query("SELECT * FROM body_measurement WHERE outboxId = :outboxId LIMIT 1")
    suspend fun getByOutboxId(outboxId: Long): BodyMeasurementEntity?

    @Query("SELECT COUNT(*) FROM body_measurement")
    suspend fun count(): Int

    @Query("SELECT id FROM body_measurement WHERE serverId = :serverId LIMIT 1")
    suspend fun findLocalIdByServerId(serverId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(measurement: BodyMeasurementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(measurement: BodyMeasurementEntity): Long

    /** Backend-refresh write path — see [AssetDao.upsertFromServer]. */
    @Transaction
    suspend fun upsertFromServer(measurements: List<BodyMeasurementEntity>) {
        val serverIds = mutableListOf<String>()
        measurements.forEach { m ->
            val serverId = m.serverId ?: return@forEach
            serverIds += serverId
            replace(m.copy(id = findLocalIdByServerId(serverId) ?: 0))
        }
        deleteSyncedAbsentFromServer(serverIds)
    }

    /** Single-row write path without [upsertFromServer]'s absence reconciliation (delta pulls). */
    @Transaction
    suspend fun upsertOne(measurement: BodyMeasurementEntity) {
        val serverId = measurement.serverId ?: return
        replace(measurement.copy(id = findLocalIdByServerId(serverId) ?: 0))
    }

    @Query("DELETE FROM body_measurement WHERE syncStatus = 'SYNCED' AND serverId NOT IN (:serverIds)")
    suspend fun deleteSyncedAbsentFromServer(serverIds: List<String>)

    @Query(
        "UPDATE body_measurement SET measuredAt = :measuredAt, weightKg = :weightKg, fatPercent = :fatPercent, " +
            "musclePercent = :musclePercent, waterPercent = :waterPercent, boneKg = :boneKg, bmi = :bmi, " +
            "pulseBpm = :pulseBpm, syncStatus = :syncStatus WHERE id = :id",
    )
    suspend fun updateFields(
        id: Long, measuredAt: String, weightKg: Double?, fatPercent: Double?, musclePercent: Double?,
        waterPercent: Double?, boneKg: Double?, bmi: Double?, pulseBpm: Int?, syncStatus: SyncStatus,
    )

    @Query("UPDATE body_measurement SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun clearPending(id: Long)

    @Query("UPDATE body_measurement SET syncStatus = 'SYNCED', serverId = :serverId, outboxId = NULL WHERE id = :id")
    suspend fun markSynced(id: Long, serverId: String)

    @Query("DELETE FROM body_measurement WHERE id = :id")
    suspend fun delete(id: Long)
}
