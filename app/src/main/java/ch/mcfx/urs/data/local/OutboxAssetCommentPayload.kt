package ch.mcfx.urs.data.local

import kotlinx.serialization.Serializable

/** [parentId] is the item's or set's publicId as it stood when queued, resolved at replay time. */
@Serializable
data class OutboxAssetCommentPayload(val parentKind: String, val parentId: String, val text: String, val date: String)

@Serializable
data class OutboxAssetCommentUpdatePayload(val localCommentId: Long, val text: String, val date: String)

@Serializable
data class OutboxAssetCommentDeletePayload(val parentKind: String, val serverId: String)
