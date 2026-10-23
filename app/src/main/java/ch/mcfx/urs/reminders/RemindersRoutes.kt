package ch.mcfx.urs.reminders

// Reminder routes, registered directly in the same top-level NavHost
// (ch.mcfx.urs.navigation.AppNavigation) — same pattern as BodyRoutes.
object RemindersRoutes {
    const val LIST = "reminders/list"
    const val ADD = "reminders/add"
    const val EDIT = "reminders/edit/{reminderId}"

    fun edit(reminderId: Long) = "reminders/edit/$reminderId"
}
