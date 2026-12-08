package ch.mcfx.urs.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AssetSetDao {

    @Query("SELECT * FROM asset_set ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<AssetSetEntity>>

    @Query("SELECT * FROM asset_set WHERE id = :id")
    suspend fun getById(id: Long): AssetSetEntity?

    @Query("SELECT * FROM asset_set WHERE outboxId = :outboxId LIMIT 1")
    suspend fun getByOutboxId(outboxId: Long): AssetSetEntity?

    @Query("SELECT COUNT(*) FROM asset_set")
    suspend fun count(): Int

    @Query("SELECT id FROM asset_set WHERE serverId = :serverId LIMIT 1")
    suspend fun findLocalIdByServerId(serverId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(set: AssetSetEntity): Long

    /** Backend-refresh write path — see [ListDao.upsertFromServer]. */
    @Transaction
    suspend fun upsertFromServer(sets: List<AssetSetEntity>) {
        sets.forEach { upsertOne(it) }
        deleteSyncedAbsentFromServer(sets.mapNotNull { it.serverId })
    }

    @Transaction
    suspend fun upsertOne(set: AssetSetEntity) {
        val serverId = set.serverId ?: return
        upsert(set.copy(id = findLocalIdByServerId(serverId) ?: 0))
    }

    @Query("DELETE FROM asset_set WHERE syncStatus = 'SYNCED' AND serverId NOT IN (:serverIds)")
    suspend fun deleteSyncedAbsentFromServer(serverIds: List<String>)

    @Query("UPDATE asset_set SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun clearPending(id: Long)

    @Query("UPDATE asset_set SET syncStatus = 'SYNCED', serverId = :serverId, outboxId = NULL WHERE id = :id")
    suspend fun markSynced(id: Long, serverId: String)

    @Query("DELETE FROM asset_set WHERE id = :id")
    suspend fun delete(id: Long)
}
