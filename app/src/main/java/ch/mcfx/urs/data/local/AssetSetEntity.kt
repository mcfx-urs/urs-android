package ch.mcfx.urs.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local mirror of an asset set (mcfx-urs/urs-android#141). Its status and
 * value are computed from its items (see [assetSetStatus]), never stored.
 */
@Entity(tableName = "asset_set")
data class AssetSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // Null until this row has been confirmed by the backend — the real asset_set_id.
    val serverId: String? = null,
    // Links back to the OutboxMutationEntity row still driving this set's create, null once synced.
    val outboxId: Long? = null,
    val name: String,
    val description: String = "",
    val syncStatus: SyncStatus,
) {
    companion object {
        const val STATUS_EMPTY = "empty"
    }
}

val AssetSetEntity.publicId: String
    get() = serverId ?: localIdStandIn(id)

fun localAssetSetId(value: String): Long? = parseLocalIdStandIn(value)

/**
 * A set's status, same rule as the backend: active while one item is active,
 * empty without items, otherwise the status of the item whose status changed
 * last (ties broken by the later item).
 */
fun assetSetStatus(items: List<AssetItemEntity>): String {
    if (items.isEmpty()) return AssetSetEntity.STATUS_EMPTY
    if (items.any { it.status == AssetItemEntity.STATUS_ACTIVE }) return AssetItemEntity.STATUS_ACTIVE
    return items.maxWith(compareBy<AssetItemEntity> { it.statusDate }.thenBy { it.serverId?.toLongOrNull() ?: Long.MAX_VALUE }).status
}
