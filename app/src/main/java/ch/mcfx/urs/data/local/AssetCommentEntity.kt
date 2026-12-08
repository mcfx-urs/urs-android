package ch.mcfx.urs.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One free-text comment on an asset item or set (mcfx-urs/urs-android#141).
 * [parentKind] is [KIND_ITEM] or [KIND_SET]; [parentId] holds the parent's
 * publicId, corrected to the real id once the parent is synced.
 */
@Entity(tableName = "asset_comment")
data class AssetCommentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // Null until this row has been confirmed by the backend — the real comment_id.
    val serverId: String? = null,
    // Links back to the OutboxMutationEntity row still driving this comment's create, null once synced.
    val outboxId: Long? = null,
    val parentKind: String,
    val parentId: String,
    val text: String,
    val date: String,
    val syncStatus: SyncStatus,
) {
    companion object {
        const val KIND_ITEM = "item"
        const val KIND_SET = "set"
    }
}
