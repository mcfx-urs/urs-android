package ch.mcfx.urs.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ch.mcfx.urs.UrsApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Done and quick-snooze actions of a reminder alert (mcfx-urs/urs-android#126). */
class UserReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1)
        if (reminderId < 0) return
        val app = context.applicationContext as UrsApplication
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_DONE -> app.container.userReminderRepository.markDone(reminderId)
                    ACTION_SNOOZE -> app.container.userReminderRepository.snooze(
                        reminderId,
                        intent.getIntExtra(EXTRA_MINUTES, UserReminderNotifier.SNOOZE_QUICK_MINUTES),
                    )
                }
            } finally {
                UserReminderNotifier.cancel(context, reminderId)
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_MINUTES = "minutes"
        const val ACTION_DONE = "ch.mcfx.urs.REMINDER_DONE"
        const val ACTION_SNOOZE = "ch.mcfx.urs.REMINDER_SNOOZE"
    }
}
