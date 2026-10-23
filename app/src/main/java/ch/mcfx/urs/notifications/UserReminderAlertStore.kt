package ch.mcfx.urs.notifications

import android.content.Context

/**
 * Remembers for which reminder time a reminder has already alerted
 * (mcfx-urs/urs-android#126), so an ignored alert never fires a second time
 * — not after a pull, not after a reboot. Local only: a changed time (snooze,
 * edit) differs from the remembered one and arms a new alert.
 */
class UserReminderAlertStore(context: Context) {

    private val prefs = context.getSharedPreferences("user_reminder_alerts", Context.MODE_PRIVATE)

    fun lastAlertedFor(reminderId: Long): String? = prefs.getString(key(reminderId), null)

    fun markAlerted(reminderId: Long, remindAt: String) {
        prefs.edit().putString(key(reminderId), remindAt).apply()
    }

    fun forget(reminderId: Long) {
        prefs.edit().remove(key(reminderId)).apply()
    }

    private fun key(reminderId: Long) = "r$reminderId"
}
