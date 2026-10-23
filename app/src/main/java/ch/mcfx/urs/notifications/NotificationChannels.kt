package ch.mcfx.urs.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.ContextCompat

// One channel per feature area, so the user can mute one without affecting
// others. Add a new entry here when a new feature area starts sending
// notifications — nothing else needs to change to register it.
object NotificationChannels {

    const val INVENTORY = "inventory"
    const val WATCH_RELAY = "watch_relay"
    const val BAKING = "baking"
    const val NOTES = "notes"
    const val CHORES = "chores"
    const val KANBAN = "kanban"
    const val REMINDERS = "reminders"

    private data class ChannelDef(
        val id: String,
        val name: String,
        val description: String,
        val importance: Int,
    )

    private val ALL = listOf(
        ChannelDef(
            id = INVENTORY,
            name = "Inventory",
            description = "Low-stock and other Inventory reminders",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        ChannelDef(
            id = WATCH_RELAY,
            name = "Watch relay",
            description = "Ongoing status notification while the watch relay is active",
            importance = NotificationManager.IMPORTANCE_LOW,
        ),
        ChannelDef(
            id = BAKING,
            name = "Baking",
            description = "Per-step reminders for an active baking plan",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        ChannelDef(
            id = NOTES,
            name = "Notes",
            description = "Reminders for your own notes",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        ChannelDef(
            id = CHORES,
            name = "Chores",
            description = "Reminders when a recurring chore is overdue",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        ChannelDef(
            id = KANBAN,
            name = "Kanban board",
            description = "Due-date reminders for your Kanban cards",
            importance = NotificationManager.IMPORTANCE_DEFAULT,
        ),
        ChannelDef(
            id = REMINDERS,
            name = "Reminders",
            description = "Alerts for your own reminders",
            importance = NotificationManager.IMPORTANCE_HIGH,
        ),
    )

    fun registerAll(context: Context) {
        val manager = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        ALL.forEach { def ->
            val channel = NotificationChannel(def.id, def.name, def.importance).apply {
                description = def.description
            }
            manager.createNotificationChannel(channel)
        }
    }
}
