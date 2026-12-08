package ch.mcfx.urs.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AssetItemDao {

    @Query("SELECT * FROM asset_item ORDER BY id DESC")
    fun observeAll(): Flow<List<AssetItemEntity>>

    @Query("SELECT * FROM asset_item")
    suspend fun getAll(): List<AssetItemEntity>

    @Query("SELECT * FROM asset_item WHERE id = :id")
    suspend fun getById(id: Long): AssetItemEntity?

    @Query("SELECT * FROM asset_item WHERE outboxId = :outboxId LIMIT 1")
    suspend fun getByOutboxId(outboxId: Long): AssetItemEntity?

    @Query("SELECT * FROM asset_item WHERE setId = :setId")
    suspend fun getBySetId(setId: String): List<AssetItemEntity>

    @Query("SELECT COUNT(*) FROM asset_item")
    suspend fun count(): Int

    @Query("SELECT id FROM asset_item WHERE serverId = :serverId LIMIT 1")
    suspend fun findLocalIdByServerId(serverId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: AssetItemEntity): Long

    /** Backend-refresh write path — see [ListDao.upsertFromServer]. */
    @Transaction
    suspend fun upsertFromServer(items: List<AssetItemEntity>) {
        items.forEach { upsertOne(it) }
        deleteSyncedAbsentFromServer(items.mapNotNull { it.serverId })
    }

    /** Single-item write path without [upsertFromServer]'s absence reconciliation (delta pulls). */
    @Transaction
    suspend fun upsertOne(item: AssetItemEntity) {
        val serverId = item.serverId ?: return
        upsert(item.copy(id = findLocalIdByServerId(serverId) ?: 0))
    }

    @Query("DELETE FROM asset_item WHERE syncStatus = 'SYNCED' AND serverId NOT IN (:serverIds)")
    suspend fun deleteSyncedAbsentFromServer(serverIds: List<String>)

    @Query("UPDATE asset_item SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun clearPending(id: Long)

    @Query("UPDATE asset_item SET syncStatus = 'SYNCED', serverId = :serverId, outboxId = NULL WHERE id = :id")
    suspend fun markSynced(id: Long, serverId: String)

    /** Points every item of the set [oldSetId] at [newSetId] (a stand-in replaced by the real id, or null). */
    @Query("UPDATE asset_item SET setId = :newSetId WHERE setId = :oldSetId")
    suspend fun replaceSetId(oldSetId: String, newSetId: String?)

    @Query("DELETE FROM asset_item WHERE id = :id")
    suspend fun delete(id: Long)
}
