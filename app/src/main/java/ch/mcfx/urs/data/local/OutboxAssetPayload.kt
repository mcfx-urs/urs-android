package ch.mcfx.urs.data.local

import kotlinx.serialization.Serializable

/**
 * A queued item creation. [setId] is the set's [AssetSetEntity.publicId] as it
 * stood when queued, resolved to the real id at replay time.
 */
@Serializable
data class OutboxAssetItemPayload(
    val setId: String? = null,
    val brand: String = "",
    val model: String = "",
    val description: String = "",
    val price: String? = null,
    val purchaseDate: String? = null,
    val dealer: String = "",
    val category: String,
    val location: String = "",
    val status: String,
    val tags: List<String> = emptyList(),
)

/** Identifies its target by the item's stable local row id, resolved at replay time. */
@Serializable
data class OutboxAssetItemUpdatePayload(
    val localItemId: Long,
    val setId: String? = null,
    val brand: String = "",
    val model: String = "",
    val description: String = "",
    val price: String? = null,
    val purchaseDate: String? = null,
    val dealer: String = "",
    val category: String,
    val location: String = "",
    val status: String,
    val tags: List<String> = emptyList(),
)

@Serializable
data class OutboxAssetItemDeletePayload(val serverId: String)

@Serializable
data class OutboxAssetSetPayload(val name: String, val description: String = "")

@Serializable
data class OutboxAssetSetUpdatePayload(val localSetId: Long, val name: String, val description: String = "")

/** [deleteItems] deletes the set's items with it; otherwise they stay without a set. */
@Serializable
data class OutboxAssetSetDeletePayload(val serverId: String, val deleteItems: Boolean)
