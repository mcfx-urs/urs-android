package ch.mcfx.urs.assets

import android.net.Uri

// Assets routes, registered directly in the top-level NavHost
// (ch.mcfx.urs.navigation.AppNavigation) — same pattern as ServiceRoutes.
object AssetsRoutes {
    const val LIST = "assets/list"
    const val ADD = "assets/add?setId={setId}&fromItemId={fromItemId}"
    const val EDIT = "assets/edit/{itemId}"
    const val SET = "assets/set/{setId}"

    /** A new item, optionally pre-assigned to the set [setId] (publicId) or copied from [fromItemId]. */
    fun add(setId: String? = null, fromItemId: Long? = null): String = buildString {
        append("assets/add")
        val params = listOfNotNull(
            setId?.let { "setId=${Uri.encode(it)}" },
            fromItemId?.let { "fromItemId=$it" },
        )
        if (params.isNotEmpty()) append("?").append(params.joinToString("&"))
    }

    fun edit(itemId: Long) = "assets/edit/$itemId"

    fun set(setId: Long) = "assets/set/$setId"
}
