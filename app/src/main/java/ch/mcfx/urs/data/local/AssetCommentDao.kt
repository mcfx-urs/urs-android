package ch.mcfx.urs.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AssetCommentDao {

    @Query("SELECT * FROM asset_comment WHERE parentKind = :kind AND parentId = :parentId ORDER BY date DESC, id DESC")
    fun observeByParent(kind: String, parentId: String): Flow<List<AssetCommentEntity>>

    @Query("SELECT * FROM asset_comment WHERE parentKind = :kind AND parentId = :parentId")
    suspend fun getByParent(kind: String, parentId: String): List<AssetCommentEntity>

    @Query("SELECT * FROM asset_comment WHERE id = :id")
    suspend fun getById(id: Long): AssetCommentEntity?

    @Query("SELECT * FROM asset_comment WHERE outboxId = :outboxId LIMIT 1")
    suspend fun getByOutboxId(outboxId: Long): AssetCommentEntity?

    @Query("SELECT id FROM asset_comment WHERE serverId = :serverId AND parentKind = :kind LIMIT 1")
    suspend fun findLocalIdByServerId(kind: String, serverId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(comment: AssetCommentEntity): Long

    @Transaction
    suspend fun upsertFromServer(kind: String, parentId: String, comments: List<AssetCommentEntity>) {
        comments.forEach { comment ->
            val serverId = comment.serverId ?: return@forEach
            upsert(comment.copy(id = findLocalIdByServerId(kind, serverId) ?: 0))
        }
        deleteSyncedAbsentFromServer(kind, parentId, comments.mapNotNull { it.serverId })
    }

    @Query(
        "DELETE FROM asset_comment WHERE parentKind = :kind AND parentId = :parentId AND syncStatus = 'SYNCED' " +
            "AND serverId NOT IN (:serverIds)",
    )
    suspend fun deleteSyncedAbsentFromServer(kind: String, parentId: String, serverIds: List<String>)

    @Query("UPDATE asset_comment SET text = :text, date = :date, syncStatus = :syncStatus WHERE id = :id")
    suspend fun updateFields(id: Long, text: String, date: String, syncStatus: SyncStatus)

    @Query("UPDATE asset_comment SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun clearPending(id: Long)

    @Query("UPDATE asset_comment SET syncStatus = 'SYNCED', serverId = :serverId, parentId = :parentId, outboxId = NULL WHERE id = :id")
    suspend fun markSynced(id: Long, serverId: String, parentId: String)

    /** Points the comments of a parent stand-in id at its real id once the parent is synced. */
    @Query("UPDATE asset_comment SET parentId = :newParentId WHERE parentKind = :kind AND parentId = :oldParentId")
    suspend fun replaceParentId(kind: String, oldParentId: String, newParentId: String)

    @Query("DELETE FROM asset_comment WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM asset_comment WHERE parentKind = :kind AND parentId = :parentId")
    suspend fun deleteByParent(kind: String, parentId: String)
}
