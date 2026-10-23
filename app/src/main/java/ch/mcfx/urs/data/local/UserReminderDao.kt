package ch.mcfx.urs.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface UserReminderDao {

    @Query("SELECT * FROM user_reminder ORDER BY remindAt ASC, id ASC")
    fun observeAll(): Flow<List<UserReminderEntity>>

    @Query("SELECT * FROM user_reminder WHERE status = 'open'")
    suspend fun getOpen(): List<UserReminderEntity>

    @Query("SELECT * FROM user_reminder WHERE id = :id")
    suspend fun getById(id: Long): UserReminderEntity?

    @Query("SELECT * FROM user_reminder WHERE outboxId = :outboxId LIMIT 1")
    suspend fun getByOutboxId(outboxId: Long): UserReminderEntity?

    @Query("SELECT COUNT(*) FROM user_reminder")
    suspend fun count(): Int

    @Query("SELECT id FROM user_reminder WHERE serverId = :serverId LIMIT 1")
    suspend fun findLocalIdByServerId(serverId: String): Long?

    @Query("SELECT id FROM user_reminder WHERE syncStatus = 'SYNCED'")
    suspend fun getSyncedIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reminder: UserReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(reminder: UserReminderEntity): Long

    /** Backend-refresh write path — see [BodyMeasurementDao.upsertFromServer]. */
    @Transaction
    suspend fun upsertFromServer(reminders: List<UserReminderEntity>) {
        val serverIds = mutableListOf<String>()
        reminders.forEach { r ->
            val serverId = r.serverId ?: return@forEach
            serverIds += serverId
            replace(r.copy(id = findLocalIdByServerId(serverId) ?: 0))
        }
        deleteSyncedAbsentFromServer(serverIds)
    }

    /** Single-row write path without [upsertFromServer]'s absence reconciliation (delta pulls). */
    @Transaction
    suspend fun upsertOne(reminder: UserReminderEntity) {
        val serverId = reminder.serverId ?: return
        replace(reminder.copy(id = findLocalIdByServerId(serverId) ?: 0))
    }

    @Query("DELETE FROM user_reminder WHERE syncStatus = 'SYNCED' AND serverId NOT IN (:serverIds)")
    suspend fun deleteSyncedAbsentFromServer(serverIds: List<String>)

    @Query(
        "UPDATE user_reminder SET title = :title, remindAt = :remindAt, status = :status, " +
            "syncStatus = :syncStatus WHERE id = :id",
    )
    suspend fun updateFields(id: Long, title: String, remindAt: String, status: String, syncStatus: SyncStatus)

    @Query("UPDATE user_reminder SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun clearPending(id: Long)

    @Query("UPDATE user_reminder SET syncStatus = 'SYNCED', serverId = :serverId, outboxId = NULL WHERE id = :id")
    suspend fun markSynced(id: Long, serverId: String)

    @Query("DELETE FROM user_reminder WHERE id = :id")
    suspend fun delete(id: Long)
}
