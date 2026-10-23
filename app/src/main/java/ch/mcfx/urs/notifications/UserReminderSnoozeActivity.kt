package ch.mcfx.urs.notifications

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import ch.mcfx.urs.R
import ch.mcfx.urs.UrsApplication
import kotlinx.coroutines.launch

/**
 * The "Later…" dialog of a reminder alert (mcfx-urs/urs-android#126): a small
 * list of snooze durations over whatever is on screen, no app UI around it.
 * Starting an activity from a notification action needs an unlocked device.
 */
class UserReminderSnoozeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reminderId = intent.getLongExtra(UserReminderActionReceiver.EXTRA_REMINDER_ID, -1)
        if (reminderId < 0) {
            finish()
            return
        }
        val labels = SNOOZE_MINUTES.map { getString(R.string.reminder_snooze_minutes, it) }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.reminder_snooze_title)
            .setItems(labels) { _, which ->
                val container = (applicationContext as UrsApplication).container
                container.applicationScope.launch {
                    container.userReminderRepository.snooze(reminderId, SNOOZE_MINUTES[which])
                }
                UserReminderNotifier.cancel(this, reminderId)
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }

    private companion object {
        val SNOOZE_MINUTES = listOf(5, 10, 15, 30, 60)
    }
}
