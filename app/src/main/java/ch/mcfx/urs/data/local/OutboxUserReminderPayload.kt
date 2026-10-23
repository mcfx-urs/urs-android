package ch.mcfx.urs.data.local

import kotlinx.serialization.Serializable

@Serializable
data class OutboxUserReminderPayload(
    val title: String,
    val remindAt: String,
    val status: String = UserReminderEntity.STATUS_OPEN,
)

/** Identifies its target by the row's stable local id, resolved to a serverId at replay time. */
@Serializable
data class OutboxUserReminderUpdatePayload(
    val localReminderId: Long,
    val title: String,
    val remindAt: String,
    val status: String = UserReminderEntity.STATUS_OPEN,
)

@Serializable
data class OutboxUserReminderDeletePayload(val serverId: String)
