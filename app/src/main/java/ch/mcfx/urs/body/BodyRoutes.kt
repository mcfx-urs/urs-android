package ch.mcfx.urs.body

// Body measurement routes, registered directly in the same top-level NavHost
// (ch.mcfx.urs.navigation.AppNavigation) — same pattern as AssetsRoutes.
object BodyRoutes {
    const val LIST = "body/list"
    const val ADD = "body/add"
    const val EDIT = "body/edit/{measurementId}"

    fun edit(measurementId: Long) = "body/edit/$measurementId"
}
