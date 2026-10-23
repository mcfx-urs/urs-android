package ch.mcfx.urs.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ch.mcfx.urs.R
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.local.UserReminderEntity
import ch.mcfx.urs.reminders.RemindersRoutes

/**
 * The alert of a fired reminder (mcfx-urs/urs-android#126): one notification
 * with Done, +10 min and Later… (a small dialog with the other snooze
 * durations). An ignored alert stays in the shade and is not repeated.
 */
object UserReminderNotifier {

    const val SNOOZE_QUICK_MINUTES = 10
    private const val NOTIFICATION_ID_BASE = 1_500_000_000

    fun notificationId(reminderId: Long): Int = NOTIFICATION_ID_BASE + reminderId.toInt()

    fun show(context: Context, reminder: UserReminderEntity) {
        val app = context.applicationContext as UrsApplication
        val id = reminder.id
        val actions = listOf(
            NotificationCompat.Action(
                0,
                context.getString(R.string.reminder_action_done),
                actionIntent(context, id, UserReminderActionReceiver.ACTION_DONE, requestOffset = 1),
            ),
            NotificationCompat.Action(
                0,
                context.getString(R.string.reminder_action_snooze_quick, SNOOZE_QUICK_MINUTES),
                actionIntent(context, id, UserReminderActionReceiver.ACTION_SNOOZE, requestOffset = 2),
            ),
            NotificationCompat.Action(
                0,
                context.getString(R.string.reminder_action_later),
                laterIntent(context, id),
            ),
        )
        app.container.notificationSender.show(
            channelId = NotificationChannels.REMINDERS,
            notificationId = notificationId(id),
            title = reminder.title,
            body = context.getString(R.string.reminder_alert_body),
            deepLinkRoute = RemindersRoutes.LIST,
            actions = actions,
        )
    }

    fun cancel(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(reminderId))
    }

    private fun actionIntent(context: Context, reminderId: Long, action: String, requestOffset: Int): PendingIntent {
        val intent = Intent(context, UserReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(UserReminderActionReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(UserReminderActionReceiver.EXTRA_MINUTES, SNOOZE_QUICK_MINUTES)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt() * 4 + requestOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun laterIntent(context: Context, reminderId: Long): PendingIntent {
        val intent = Intent(context, UserReminderSnoozeActivity::class.java).apply {
            putExtra(UserReminderActionReceiver.EXTRA_REMINDER_ID, reminderId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        return PendingIntent.getActivity(
            context,
            reminderId.toInt() * 4 + 3,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
