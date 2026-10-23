package ch.mcfx.urs.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * One-shot exact alarm per open reminder (mcfx-urs/urs-android#126) — a
 * separate scheduler from the note reminders: the alarm is keyed by the
 * reminder's local row id and carries only that id, the receiver reads the
 * current title and time from the database. Exact alarms don't survive a
 * reboot — `BootCompletedReceiver` re-arms every open reminder.
 */
object UserReminderAlarmScheduler {

    fun schedule(context: Context, reminderId: Long, triggerAtMillis: Long) {
        if (!NoteAlarmScheduler.canScheduleExactAlarms(context)) return
        alarmManager(context)?.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntentFor(context, reminderId),
        )
    }

    fun cancel(context: Context, reminderId: Long) {
        alarmManager(context)?.cancel(pendingIntentFor(context, reminderId))
    }

    private fun alarmManager(context: Context) = ContextCompat.getSystemService(context, AlarmManager::class.java)

    private fun pendingIntentFor(context: Context, reminderId: Long): PendingIntent {
        val intent = Intent(context, UserReminderAlarmReceiver::class.java).apply {
            putExtra(UserReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
