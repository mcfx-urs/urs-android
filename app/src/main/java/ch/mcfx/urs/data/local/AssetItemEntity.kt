package ch.mcfx.urs.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import ch.mcfx.urs.data.AssetCategory

/**
 * Local, always-available mirror of one asset item (mcfx-urs/urs-android#141).
 * [setId] holds the [AssetSetEntity.publicId] of its set, or null without a
 * set. [price] and [purchaseDate] are null when not given. [statusDate] is the
 * backend's `yyyy-MM-dd HH:mm:ss` time of the last status change; a local
 * status change sets it to now, so a set's status can be computed offline.
 */
@Entity(tableName = "asset_item")
data class AssetItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // Null until this row has been confirmed by the backend — the real asset_item_id.
    val serverId: String? = null,
    // Links back to the OutboxMutationEntity row still driving this item's create, null once synced.
    val outboxId: Long? = null,
    val setId: String? = null,
    val brand: String = "",
    val model: String = "",
    val description: String = "",
    val price: String? = null,
    val purchaseDate: String? = null,
    val dealer: String = "",
    val category: AssetCategory,
    val location: String = "",
    val status: String = STATUS_ACTIVE,
    val statusDate: String = "",
    val tags: List<String> = emptyList(),
    val syncStatus: SyncStatus,
) {
    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_SOLD = "sold"
        const val STATUS_DISPOSED = "disposed"
        const val STATUS_LOST = "lost"
        val STATUSES = listOf(STATUS_ACTIVE, STATUS_SOLD, STATUS_DISPOSED, STATUS_LOST)
    }
}

/** Same stand-in-until-synced scheme as [KanbanCardEntity.publicId]. */
val AssetItemEntity.publicId: String
    get() = serverId ?: localIdStandIn(id)

/** The list title: the description, else brand and model. */
val AssetItemEntity.title: String
    get() = description.ifBlank { listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ") }

/** Brand and model, shown under a title that comes from the description. */
val AssetItemEntity.subtitle: String
    get() = if (description.isBlank()) "" else listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")

val AssetItemEntity.priceValue: Double
    get() = price?.toDoubleOrNull() ?: 0.0

/** Reverses [publicId]. */
fun localAssetItemId(value: String): Long? = parseLocalIdStandIn(value)
