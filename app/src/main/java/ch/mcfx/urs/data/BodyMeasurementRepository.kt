package ch.mcfx.urs.data

import ch.mcfx.urs.data.local.BodyMeasurementDao
import ch.mcfx.urs.data.local.BodyMeasurementEntity
import ch.mcfx.urs.data.local.OutboxBodyMeasurementDeletePayload
import ch.mcfx.urs.data.local.OutboxBodyMeasurementPayload
import ch.mcfx.urs.data.local.OutboxBodyMeasurementUpdatePayload
import ch.mcfx.urs.data.local.OutboxDao
import ch.mcfx.urs.data.local.OutboxMutationEntity
import ch.mcfx.urs.data.local.SyncStatus
import ch.mcfx.urs.data.remote.BodyMeasurementDto
import ch.mcfx.urs.data.remote.UrsApi
import ch.mcfx.urs.data.sync.PullCursorStore
import ch.mcfx.urs.data.sync.PullOutcome
import ch.mcfx.urs.data.sync.SyncManager
import ch.mcfx.urs.data.sync.pullCatching
import ch.mcfx.urs.data.sync.pullDelta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The editable values of one body scale reading; every value is optional. */
data class BodyMeasurementValues(
    val measuredAt: String,
    val weightKg: Double? = null,
    val fatPercent: Double? = null,
    val musclePercent: Double? = null,
    val waterPercent: Double? = null,
    val boneKg: Double? = null,
    val bmi: Double? = null,
    val pulseBpm: Int? = null,
)

/**
 * Body measurements (mcfx-urs/urs-android#128) — same offline-first Room+Outbox
 * shape as [AssetRepository], flat (no child rows).
 */
class BodyMeasurementRepository(
    private val api: UrsApi,
    private val dao: BodyMeasurementDao,
    private val outboxDao: OutboxDao,
    private val syncManager: SyncManager,
    private val applicationScope: CoroutineScope,
    private val json: Json,
    private val cursorStore: PullCursorStore,
) {
    fun observeMeasurements(): Flow<List<BodyMeasurementEntity>> = dao.observeAll()

    suspend fun getMeasurement(localId: Long): BodyMeasurementEntity? = dao.getById(localId)

    suspend fun create(values: BodyMeasurementValues) {
        val payload = OutboxBodyMeasurementPayload(
            measuredAt = values.measuredAt, weightKg = values.weightKg, fatPercent = values.fatPercent,
            musclePercent = values.musclePercent, waterPercent = values.waterPercent, boneKg = values.boneKg,
            bmi = values.bmi, pulseBpm = values.pulseBpm,
        )
        val outboxId = outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_CREATE_BODY_MEASUREMENT,
                payloadJson = json.encodeToString(payload),
                createdAt = System.currentTimeMillis(),
            ),
        )
        dao.upsert(values.toEntity(outboxId = outboxId, syncStatus = SyncStatus.PENDING))
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun update(localId: Long, values: BodyMeasurementValues) {
        dao.updateFields(
            localId, values.measuredAt, values.weightKg, values.fatPercent, values.musclePercent,
            values.waterPercent, values.boneKg, values.bmi, values.pulseBpm, SyncStatus.PENDING,
        )
        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_UPDATE_BODY_MEASUREMENT,
                payloadJson = json.encodeToString(
                    OutboxBodyMeasurementUpdatePayload(
                        localMeasurementId = localId, measuredAt = values.measuredAt, weightKg = values.weightKg,
                        fatPercent = values.fatPercent, musclePercent = values.musclePercent,
                        waterPercent = values.waterPercent, boneKg = values.boneKg, bmi = values.bmi,
                        pulseBpm = values.pulseBpm,
                    ),
                ),
                createdAt = System.currentTimeMillis(),
            ),
        )
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun delete(localId: Long) {
        val current = dao.getById(localId) ?: return
        current.outboxId?.let { outboxDao.delete(it) }
        dao.delete(localId)

        val serverId = current.serverId ?: return
        outboxDao.insert(
            OutboxMutationEntity(
                type = OutboxMutationEntity.TYPE_DELETE_BODY_MEASUREMENT,
                payloadJson = json.encodeToString(OutboxBodyMeasurementDeletePayload(serverId = serverId)),
                createdAt = System.currentTimeMillis(),
            ),
        )
        applicationScope.launch { syncManager.syncNow() }
    }

    suspend fun refreshFromBackend(): PullOutcome {
        syncManager.syncNow()
        return pullCatching("BodyMeasurementRepository") {
            cursorStore.pullDelta(
                domain = CURSOR_KEY,
                hasLocalData = { dao.count() > 0 },
                fetch = { since -> api.getBodyMeasurementsDelta(since) },
                applyFull = { items -> dao.upsertFromServer(items.map { it.toEntity() }) },
                applyDelta = { items, deletedIds ->
                    items.forEach { dao.upsertOne(it.toEntity()) }
                    deletedIds.forEach { deleteSyncedFromServer(it) }
                },
            )
        }
    }

    // Delta-pull delete of a reading removed on the server; rows with a pending local change are left alone.
    private suspend fun deleteSyncedFromServer(serverId: String) {
        val localId = dao.findLocalIdByServerId(serverId) ?: return
        val row = dao.getById(localId) ?: return
        if (row.syncStatus != SyncStatus.SYNCED) return
        dao.delete(localId)
    }

    private companion object {
        const val CURSOR_KEY = "BodyMeasurement"
    }
}

private fun BodyMeasurementValues.toEntity(outboxId: Long?, syncStatus: SyncStatus) = BodyMeasurementEntity(
    outboxId = outboxId, measuredAt = measuredAt, weightKg = weightKg, fatPercent = fatPercent,
    musclePercent = musclePercent, waterPercent = waterPercent, boneKg = boneKg, bmi = bmi, pulseBpm = pulseBpm,
    syncStatus = syncStatus,
)

private fun BodyMeasurementDto.toEntity() = BodyMeasurementEntity(
    serverId = id, outboxId = null, measuredAt = measuredAt, weightKg = weightKg, fatPercent = fatPercent,
    musclePercent = musclePercent, waterPercent = waterPercent, boneKg = boneKg, bmi = bmi, pulseBpm = pulseBpm,
    syncStatus = SyncStatus.SYNCED,
)
