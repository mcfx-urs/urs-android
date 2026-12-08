package ch.mcfx.urs.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import ch.mcfx.urs.R
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.assets.AssetAddScreen
import ch.mcfx.urs.assets.AssetSetScreen
import ch.mcfx.urs.assets.AssetsRoutes
import ch.mcfx.urs.body.BodyEditScreen
import ch.mcfx.urs.body.BodyRoutes
import ch.mcfx.urs.body.BodyScreen
import ch.mcfx.urs.reminders.ReminderEditScreen
import ch.mcfx.urs.reminders.RemindersRoutes
import ch.mcfx.urs.reminders.RemindersScreen
import ch.mcfx.urs.assets.AssetsScreen
import ch.mcfx.urs.auth.BiometricUnlockScreen
import ch.mcfx.urs.auth.LoginScreen
import ch.mcfx.urs.baking.BakePlanDetailScreen
import ch.mcfx.urs.baking.BakingHistoryScreen
import ch.mcfx.urs.baking.BakingHubScreen
import ch.mcfx.urs.baking.BakingRoutes
import ch.mcfx.urs.chores.ChoresScreen
import ch.mcfx.urs.journal.JournalDayScreen
import ch.mcfx.urs.journal.JournalOverviewScreen
import ch.mcfx.urs.journal.JournalRoutes
import ch.mcfx.urs.journal.JournalScreen
import ch.mcfx.urs.notes.NoteDetailScreen
import ch.mcfx.urs.notes.NotesHistoryScreen
import ch.mcfx.urs.notes.NotesHubScreen
import ch.mcfx.urs.notes.NotesRoutes
import ch.mcfx.urs.beer.BeerScreen
import ch.mcfx.urs.voicenotes.VoiceNotesScreen
import ch.mcfx.urs.fuel.FuelAddScreen
import ch.mcfx.urs.fuel.FuelHubScreen
import ch.mcfx.urs.fuel.FuelPriceAddScreen
import ch.mcfx.urs.fuel.FuelRoutes
import ch.mcfx.urs.fuel.FuelScreen
import ch.mcfx.urs.fuel.FuelStationMapScreen
import ch.mcfx.urs.fuel.FuelStationsScreen
import ch.mcfx.urs.fuel.FuelStatsScreen
import ch.mcfx.urs.fuel.StationsViewModel
import ch.mcfx.urs.fuel.TransferAddScreen
import ch.mcfx.urs.home.HomeScreen
import ch.mcfx.urs.data.local.publicId
import kotlinx.coroutines.launch
import ch.mcfx.urs.inventory.InventoriesScreen
import ch.mcfx.urs.inventory.InventoryRoutes
import ch.mcfx.urs.inventory.ProductListScreen
import ch.mcfx.urs.kanban.KanbanBoardDetailScreen
import ch.mcfx.urs.kanban.KanbanBoardsScreen
import ch.mcfx.urs.kanban.KanbanRoutes
import ch.mcfx.urs.breadcrumbs.BreadcrumbsScreen
import ch.mcfx.urs.obd.ObdLiveScreen
import ch.mcfx.urs.obd.ObdRoutes
import ch.mcfx.urs.obd.ObdSetupScreen
import ch.mcfx.urs.settings.AboutScreen
import ch.mcfx.urs.settings.ChangelogScreen
import ch.mcfx.urs.settings.AccountSettingsScreen
import ch.mcfx.urs.settings.AdminScreen
import ch.mcfx.urs.settings.DefaultVehicleSettingsScreen
import ch.mcfx.urs.settings.EmploymentConditionsScreen
import ch.mcfx.urs.settings.GeneralSettingsScreen
import ch.mcfx.urs.settings.ImageReviewScreen
import ch.mcfx.urs.imagegen.ImageGenSettingsScreen
import ch.mcfx.urs.imagegen.ImageGeneratorScreen
import ch.mcfx.urs.settings.LanguageSettingsScreen
import ch.mcfx.urs.settings.LocationCaptureLogScreen
import ch.mcfx.urs.settings.LocationHistorySettingsScreen
import ch.mcfx.urs.settings.NotificationSettingsScreen
import ch.mcfx.urs.settings.ProductManagementScreen
import ch.mcfx.urs.settings.SettingsRoutes
import ch.mcfx.urs.settings.SettingsScreen
import ch.mcfx.urs.settings.TagsSettingsScreen
import ch.mcfx.urs.settings.ThemeSettingsScreen
import ch.mcfx.urs.settings.VpnSettingsScreen
import ch.mcfx.urs.settings.WatchRelaySettingsScreen
import ch.mcfx.urs.service.ServiceAddScreen
import ch.mcfx.urs.service.ServiceRoutes
import ch.mcfx.urs.service.ServiceScreen
import ch.mcfx.urs.shoppinglist.ListDetailScreen
import ch.mcfx.urs.shoppinglist.ShoppingListRoutes
import ch.mcfx.urs.shoppinglist.ShoppingListsScreen
import ch.mcfx.urs.ui.components.UrsDiscardChangesDialog
import ch.mcfx.urs.ui.components.UrsIconButton
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTopBar
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.vehicle.VehicleAddScreen
import ch.mcfx.urs.vehicle.VehicleHubScreen
import ch.mcfx.urs.vehicle.VehicleRoutes
import ch.mcfx.urs.vehicle.VehicleScreen
import ch.mcfx.urs.vehicle.VehicleViewScreen
import ch.mcfx.urs.worktime.WorkTimeAddScreen
import ch.mcfx.urs.worktime.WorkTimeRoutes
import ch.mcfx.urs.worktime.WorkTimeScreen

@Composable
fun AppNavigation(onNavControllerReady: (NavHostController) -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as UrsApplication

    // Silent, best-effort only: the app is fully usable without any VPN set
    // up at all. If a tunnel is already configured and permissions are
    // already granted, try to bring it up in the background; otherwise do
    // nothing here — no prompts, no banner. Screens that actually need the
    // backend show their own existing error/retry state if it's unreachable.
    // Placed ahead of the isLoggedIn/biometric gates below:
    // both of those `return` early, so this never ran at all while either
    // screen was showing, leaving LoginScreen to hit the backend over
    // whatever network happened to be active with no tunnel brought up.
    LaunchedEffect(Unit) {
        app.container.networkGate.ensureReachable()
    }

    // Gates the whole app behind login — swaps out the entire
    // drawer+NavHost UI below for LoginScreen whenever there's no valid
    // session, rather than trying to model "logged out" as just another
    // NavHost route. AuthTokenStore.isLoggedIn is driven off the refresh
    // token's presence, not the access token, and AuthAuthenticator clears
    // it automatically the moment a refresh attempt itself fails (expired/
    // revoked refresh token) — so this recomposes back to LoginScreen from
    // anywhere in the app the instant that happens, with no back-stack
    // entry left behind to accidentally return to.
    val isLoggedIn by app.container.authTokenStore.isLoggedIn.collectAsStateWithLifecycle()
    if (!isLoggedIn) {
        LoginScreen()
        return
    }

    // Local re-entry gate on top of the real session above (opt-in, see
    // Settings → Account) — re-evaluated on every app-level foreground by
    // UrsApplication's ProcessLifecycleOwner observer, not just here, so
    // the 24h window (the user's own requirement, 2026-07-17) is checked
    // even if this composable never leaves composition across a
    // background/foreground cycle.
    val biometricGate = app.container.biometricGate
    val isBiometricUnlocked by biometricGate.isUnlocked.collectAsStateWithLifecycle()
    if (biometricGate.isEnabled && !isBiometricUnlocked && biometricGate.needsUnlock()) {
        val coroutineScope = rememberCoroutineScope()
        BiometricUnlockScreen(
            gate = biometricGate,
            onUsePasswordInstead = { coroutineScope.launch { app.container.authRepository.logout() } },
        )
        return
    }

    val navController = rememberNavController()

    // Hands the controller back to MainActivity so a notification tap can
    // deep-link while the app is already running (onNewIntent) as well as
    // on cold start (handled once here, for the Activity's launching intent).
    LaunchedEffect(navController) { onNavControllerReady(navController) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Destination.HOME.route

    // Reported by whichever form screen (Note/Fuel) is currently showing, via
    // its onDirtyChanged callback below — lets the Home icon warn before
    // discarding unsaved edits instead of navigating away silently. Reset on
    // every route change so a stale "dirty" from a screen just left behind
    // doesn't linger and block the next screen's own Home tap.
    var currentScreenHasUnsavedChanges by remember { mutableStateOf(false) }
    var confirmingDiscardOnHome by remember { mutableStateOf(false) }
    LaunchedEffect(currentRoute) { currentScreenHasUnsavedChanges = false }

    Column(modifier = Modifier.fillMaxSize().background(UrsTheme.colors.background)) {
        // Home renders its own header (logo/gear + collapsing welcome/hero
        // row) inline as part of its scrollable content instead of this
        // shared bar — see HomeScreen's HomeHeader. Since currentRoute (and
        // so this bar's presence) flips the instant navigate() is called —
        // one frame ahead of NavHost's own crossfade of the body below,
        // which takes the same 150ms as the enter/exitTransitions on
        // NavHost — an unanimated `if` here used to pop this bar in/out
        // instantly, shoving the still-transitioning body down/up in a
        // single frame instead of together with it. expandVertically/
        // shrinkVertically animate the height change itself (not just
        // opacity), so the body is pushed gradually in step with the same
        // 150ms window instead of snapping.
        AnimatedVisibility(
            visible = currentRoute != Destination.HOME.route,
            enter = expandVertically(tween(150)) + fadeIn(tween(150)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(150)),
        ) {
            val topBarTint = if (isAccentTopBarRoute(currentRoute)) UrsTheme.colors.accent else UrsTheme.colors.onSurface
            UrsTopBar(
                navigationIcon = {
                    // The only in-app "back" affordance anywhere below Home:
                    // always jumps straight to Home, never one level up.
                    UrsIconButton(
                        onClick = {
                            if (currentScreenHasUnsavedChanges) {
                                confirmingDiscardOnHome = true
                            } else {
                                navController.navigateHome()
                            }
                        },
                        contentDescription = stringResource(R.string.nav_home),
                        imageVector = Icons.Filled.Home,
                        tint = topBarTint,
                    )
                },
                title = {
                    UrsText(
                        stringResource(currentScreenLabel(currentRoute)),
                        style = UrsTheme.typography.screenTitle,
                        color = topBarTint,
                    )
                },
            )
        }
        // Reserve the system navigation bar's space for every screen in one
        // place. The app draws edge-to-edge (framework-enforced on this
        // targetSdk — no opt-out), so without this each screen has to inset
        // its own bottom edge, and any screen that forgets ends up with its
        // last content unreachable behind the nav bar (only visible in
        // 3-button mode, where the inset is non-zero). Applying it here means
        // no screen can regress. windowInsetsPadding consumes the inset for
        // descendants, so a screen that still adds its own bottom inset just
        // gets zero — no double padding. The few full-bleed screens (osmdroid
        // maps) accept the resulting bottom band.
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
            NavHost(
                navController = navController,
                startDestination = Destination.HOME.route,
                // Navigation Compose's own default (since 2.8) is a slide,
                // not the "no animation" it used to be — noticeably slower
                // than a plain fade and animates more properties per frame.
                // A short fade reads as snappier and is cheaper to render.
                enterTransition = { fadeIn(animationSpec = tween(150)) },
                exitTransition = { fadeOut(animationSpec = tween(150)) },
                popEnterTransition = { fadeIn(animationSpec = tween(150)) },
                popExitTransition = { fadeOut(animationSpec = tween(150)) },
            ) {
                    composable(Destination.HOME.route) {
                        HomeScreen(
                            onNavigate = { navController.navigateToDestination(it) },
                            onNavigateRoute = { route -> navController.navigate(route) },
                        )
                    }
                    composable(Destination.VEHICLE.route) {
                        VehicleHubScreen(onNavigate = { route -> navController.navigate(route) })
                    }
                    composable(VehicleRoutes.LIST) {
                        VehicleScreen(
                            onAddVehicle = { navController.navigate(VehicleRoutes.ADD) },
                            onEditVehicle = { vehicleId -> navController.navigate(VehicleRoutes.edit(vehicleId)) },
                            onViewVehicle = { vehicleId -> navController.navigate(VehicleRoutes.view(vehicleId)) },
                        )
                    }
                    composable(VehicleRoutes.ADD) {
                        VehicleAddScreen(onDone = { navController.popBackStack() })
                    }
                    composable(VehicleRoutes.EDIT) { backStackEntry ->
                        val vehicleId = backStackEntry.arguments?.getString("vehicleId") ?: return@composable
                        VehicleAddScreen(vehicleId = vehicleId, onDone = { navController.popBackStack() })
                    }
                    composable(VehicleRoutes.VIEW) { backStackEntry ->
                        val vehicleId = backStackEntry.arguments?.getString("vehicleId") ?: return@composable
                        VehicleViewScreen(
                            vehicleId = vehicleId,
                            onEdit = { navController.navigate(VehicleRoutes.edit(vehicleId)) },
                        )
                    }
                    composable(ServiceRoutes.LIST) {
                        ServiceScreen(
                            onAddService = { navController.navigate(ServiceRoutes.ADD) },
                            onEditService = { serviceId -> navController.navigate(ServiceRoutes.edit(serviceId)) },
                        )
                    }
                    composable(ServiceRoutes.ADD) {
                        ServiceAddScreen(onDone = { navController.popBackStack() })
                    }
                    composable(
                        route = ServiceRoutes.EDIT,
                        arguments = listOf(navArgument("serviceId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val serviceId = backStackEntry.arguments?.getLong("serviceId") ?: return@composable
                        ServiceAddScreen(serviceId = serviceId, onDone = { navController.popBackStack() })
                    }
                    composable(Destination.FUEL.route) {
                        FuelHubScreen(onNavigate = { route -> navController.navigate(route) })
                    }
                    composable(FuelRoutes.FILLS) {
                        FuelScreen(
                            onAddFillUp = { navController.navigate(FuelRoutes.ADD) },
                            onEditFillUp = { fillId -> navController.navigate(FuelRoutes.edit(fillId)) },
                        )
                    }
                    composable(FuelRoutes.ADD) {
                        FuelAddScreen(
                            onDone = { navController.popBackStack() },
                            onDirtyChanged = { currentScreenHasUnsavedChanges = it },
                        )
                    }
                    composable(
                        route = FuelRoutes.EDIT,
                        arguments = listOf(navArgument("fillId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val fillId = backStackEntry.arguments?.getLong("fillId") ?: return@composable
                        FuelAddScreen(
                            fillId = fillId,
                            onDone = { navController.popBackStack() },
                            onDirtyChanged = { currentScreenHasUnsavedChanges = it },
                        )
                    }
                    composable(FuelRoutes.STATIONS) {
                        FuelStationsScreen(
                            onOpenMapConfirm = { navController.navigate(FuelRoutes.STATIONS_MAP) },
                            isSuperUser = app.container.authTokenStore.isSuperUser,
                        )
                    }
                    composable(FuelRoutes.STATIONS_MAP) { backStackEntry ->
                        val stationsEntry = remember(backStackEntry) { navController.getBackStackEntry(FuelRoutes.STATIONS) }
                        val stationsViewModel: StationsViewModel = viewModel(stationsEntry, factory = StationsViewModel.Factory)
                        FuelStationMapScreen(
                            viewModel = stationsViewModel,
                            onConfirm = { navController.popBackStack() },
                        )
                    }
                    composable(FuelRoutes.STATS) { FuelStatsScreen() }
                    composable(FuelRoutes.PRICE) {
                        FuelPriceAddScreen(onDone = { navController.popBackStack() })
                    }
                    composable(FuelRoutes.TRANSFER) {
                        TransferAddScreen(onDone = { navController.popBackStack() })
                    }
                    composable(
                        route = Destination.INVENTORY.route,
                        // First deep-link target in the app (Issue #1) — a
                        // grouped/summary low-stock notification opens the
                        // inventories list (Inventory has its own
                        // top-level, multi-instance list-of-containers screen,
                        // same shape Shopping List always had).
                        deepLinks = listOf(navDeepLink { uriPattern = "urs://${Destination.INVENTORY.route}" }),
                    ) {
                        InventoriesScreen(
                            onOpenInventory = { inventory ->
                                navController.navigate(InventoryRoutes.products(inventory.publicId, inventory.name))
                            },
                        )
                    }
                    composable(
                        route = InventoryRoutes.PRODUCTS,
                        arguments = listOf(
                            navArgument("inventoryId") { type = NavType.StringType },
                            navArgument("inventoryName") { type = NavType.StringType },
                        ),
                        // Per-product low-stock reminder target — more
                        // specific than the inventories-list summary deep link
                        // above, since a single-product reminder can point
                        // straight at the product's own inventory.
                        deepLinks = listOf(navDeepLink { uriPattern = "urs://${InventoryRoutes.PRODUCTS}" }),
                    ) { backStackEntry ->
                        val inventoryId = backStackEntry.arguments?.getString("inventoryId") ?: return@composable
                        val inventoryName = backStackEntry.arguments?.getString("inventoryName") ?: ""
                        ProductListScreen(
                            inventoryId = inventoryId,
                            inventoryName = inventoryName,
                        )
                    }
                    composable(Destination.SHOPPING_LIST.route) {
                        ShoppingListsScreen(
                            onOpenList = { list -> navController.navigate(ShoppingListRoutes.listDetail(list.publicId)) },
                        )
                    }
                    composable(
                        route = ShoppingListRoutes.LIST_DETAIL,
                        arguments = listOf(navArgument("listId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val listId = backStackEntry.arguments?.getString("listId") ?: return@composable
                        ListDetailScreen(listId = listId)
                    }
                    composable(Destination.BAKING.route) {
                        BakingHubScreen(
                            onOpenPlan = { plan -> navController.navigate(BakingRoutes.planDetail(plan.publicId)) },
                            onOpenHistory = { navController.navigate(BakingRoutes.HISTORY) },
                        )
                    }
                    composable(
                        route = BakingRoutes.PLAN_DETAIL,
                        arguments = listOf(navArgument("planId") { type = NavType.StringType }),
                        // Reached by BakingStepAlarmReceiver's fired notification.
                        deepLinks = listOf(navDeepLink { uriPattern = "urs://${BakingRoutes.PLAN_DETAIL}" }),
                    ) { backStackEntry ->
                        val planId = backStackEntry.arguments?.getString("planId") ?: return@composable
                        BakePlanDetailScreen(planId = planId)
                    }
                    composable(BakingRoutes.HISTORY) { BakingHistoryScreen() }
                    composable(Destination.NOTES.route) { backStackEntry ->
                        // The entry's own SavedStateHandle, not the ViewModel's: that is the one the detail screen writes to.
                        val noteCompleted by backStackEntry.savedStateHandle
                            .getStateFlow(NotesRoutes.NOTE_COMPLETED_RESULT, false)
                            .collectAsStateWithLifecycle()
                        NotesHubScreen(
                            onOpenNote = { noteId -> navController.navigate(NotesRoutes.detail(noteId)) },
                            onNewNote = { navController.navigate(NotesRoutes.NEW) },
                            onOpenHistory = { navController.navigate(NotesRoutes.HISTORY) },
                            noteCompleted = noteCompleted,
                            onNoteCompletedShown = { backStackEntry.savedStateHandle[NotesRoutes.NOTE_COMPLETED_RESULT] = false },
                        )
                    }
                    composable(NotesRoutes.NEW) {
                        NoteDetailScreen(
                            onDone = { navController.popBackStack() },
                            // Opened from the Home tile's shortcut there is no Notes overview underneath: show it after saving.
                            onSaved = {
                                if (navController.previousBackStackEntry?.destination?.route == Destination.NOTES.route) {
                                    navController.popBackStack()
                                } else {
                                    navController.navigate(Destination.NOTES.route) {
                                        popUpTo(NotesRoutes.NEW) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onDirtyChanged = { currentScreenHasUnsavedChanges = it },
                        )
                    }
                    composable(
                        route = NotesRoutes.DETAIL,
                        arguments = listOf(navArgument("noteId") { type = NavType.StringType }),
                        // Reached by NoteAlarmReceiver's fired reminder notification.
                        deepLinks = listOf(navDeepLink { uriPattern = "urs://${NotesRoutes.DETAIL}" }),
                    ) { backStackEntry ->
                        val noteId = backStackEntry.arguments?.getString("noteId") ?: return@composable
                        NoteDetailScreen(
                            noteId = noteId,
                            onCompleted = {
                                navController.previousBackStackEntry?.savedStateHandle?.set(NotesRoutes.NOTE_COMPLETED_RESULT, true)
                            },
                            onReopened = {
                                navController.previousBackStackEntry?.savedStateHandle?.set(NotesRoutes.NOTE_REOPENED_RESULT, true)
                            },
                            onDone = { navController.popBackStack() },
                            onDirtyChanged = { currentScreenHasUnsavedChanges = it },
                        )
                    }
                    composable(NotesRoutes.HISTORY) { backStackEntry ->
                        val noteReopened by backStackEntry.savedStateHandle
                            .getStateFlow(NotesRoutes.NOTE_REOPENED_RESULT, false)
                            .collectAsStateWithLifecycle()
                        NotesHistoryScreen(
                            onOpenNote = { noteId -> navController.navigate(NotesRoutes.detail(noteId)) },
                            noteReopened = noteReopened,
                            onNoteReopenedShown = { backStackEntry.savedStateHandle[NotesRoutes.NOTE_REOPENED_RESULT] = false },
                        )
                    }
                    composable(
                        route = Destination.CHORES.route,
                        // Reached by the overdue-chore reminder notification.
                        deepLinks = listOf(navDeepLink { uriPattern = "urs://${Destination.CHORES.route}" }),
                    ) { ChoresScreen() }
                    composable(Destination.JOURNAL.route) {
                        JournalScreen(
                            onOpenDay = { date -> navController.navigate(JournalRoutes.day(date.toString())) },
                            onOpenOverview = { navController.navigate(JournalRoutes.OVERVIEW) },
                        )
                    }
                    composable(
                        route = JournalRoutes.DAY,
                        arguments = listOf(navArgument("date") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val date = backStackEntry.arguments?.getString("date") ?: return@composable
                        JournalDayScreen(date = java.time.LocalDate.parse(date))
                    }
                    composable(JournalRoutes.OVERVIEW) { JournalOverviewScreen() }
                    composable(Destination.VOICE_NOTES.route) { VoiceNotesScreen() }
                    composable(Destination.KANBAN.route) {
                        KanbanBoardsScreen(
                            onOpenBoard = { board -> navController.navigate(KanbanRoutes.boardDetail(board.publicId)) },
                        )
                    }
                    composable(
                        route = KanbanRoutes.BOARD_DETAIL,
                        arguments = listOf(navArgument("boardId") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val boardId = backStackEntry.arguments?.getString("boardId") ?: return@composable
                        KanbanBoardDetailScreen(boardId = boardId)
                    }
                    composable(Destination.ASSETS.route) {
                        AssetsScreen(
                            onAddItem = { navController.navigate(AssetsRoutes.add()) },
                            onEditItem = { itemId -> navController.navigate(AssetsRoutes.edit(itemId)) },
                            onDuplicateItem = { itemId -> navController.navigate(AssetsRoutes.add(fromItemId = itemId)) },
                            onOpenSet = { setId -> navController.navigate(AssetsRoutes.set(setId)) },
                            onAddItemToSet = { setId -> navController.navigate(AssetsRoutes.add(setId = setId)) },
                        )
                    }
                    composable(
                        route = AssetsRoutes.ADD,
                        arguments = listOf(
                            navArgument("setId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("fromItemId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) { backStackEntry ->
                        AssetAddScreen(
                            setId = backStackEntry.arguments?.getString("setId"),
                            fromItemId = backStackEntry.arguments?.getString("fromItemId")?.toLongOrNull(),
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = AssetsRoutes.EDIT,
                        arguments = listOf(navArgument("itemId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val itemId = backStackEntry.arguments?.getLong("itemId") ?: return@composable
                        AssetAddScreen(itemId = itemId, onDone = { navController.popBackStack() })
                    }
                    composable(
                        route = AssetsRoutes.SET,
                        arguments = listOf(navArgument("setId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val setId = backStackEntry.arguments?.getLong("setId") ?: return@composable
                        AssetSetScreen(
                            setId = setId,
                            onDone = { navController.popBackStack() },
                            onEditItem = { itemId -> navController.navigate(AssetsRoutes.edit(itemId)) },
                            onAddItemToSet = { publicId -> navController.navigate(AssetsRoutes.add(setId = publicId)) },
                        )
                    }
                    composable(Destination.BODY.route) {
                        BodyScreen(
                            onAdd = { navController.navigate(BodyRoutes.ADD) },
                            onEdit = { measurementId -> navController.navigate(BodyRoutes.edit(measurementId)) },
                        )
                    }
                    composable(BodyRoutes.ADD) {
                        BodyEditScreen(onDone = { navController.popBackStack() })
                    }
                    composable(
                        route = BodyRoutes.EDIT,
                        arguments = listOf(navArgument("measurementId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val measurementId = backStackEntry.arguments?.getLong("measurementId") ?: return@composable
                        BodyEditScreen(measurementId = measurementId, onDone = { navController.popBackStack() })
                    }
                    composable(Destination.IMAGE_GENERATOR.route) {
                        ImageGeneratorScreen(onOpenSettings = { navController.navigate(SettingsRoutes.IMAGE_GENERATOR) })
                    }
                    composable(Destination.REMINDERS.route) {
                        RemindersScreen(
                            onAdd = { navController.navigate(RemindersRoutes.ADD) },
                            onEdit = { reminderId -> navController.navigate(RemindersRoutes.edit(reminderId)) },
                        )
                    }
                    composable(RemindersRoutes.ADD) {
                        ReminderEditScreen(onDone = { navController.popBackStack() })
                    }
                    composable(
                        route = RemindersRoutes.EDIT,
                        arguments = listOf(navArgument("reminderId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val reminderId = backStackEntry.arguments?.getLong("reminderId") ?: return@composable
                        ReminderEditScreen(reminderId = reminderId, onDone = { navController.popBackStack() })
                    }
                    composable(Destination.BEER.route) { BeerScreen() }
                    composable(Destination.WORK_TIME.route) {
                        WorkTimeScreen(
                            onAddEntry = { navController.navigate(WorkTimeRoutes.ADD) },
                            onEditEntry = { entryId -> navController.navigate(WorkTimeRoutes.edit(entryId)) },
                        )
                    }
                    composable(WorkTimeRoutes.ADD) {
                        WorkTimeAddScreen(onDone = { navController.popBackStack() })
                    }
                    composable(
                        route = WorkTimeRoutes.EDIT,
                        arguments = listOf(navArgument("entryId") { type = NavType.LongType }),
                    ) { backStackEntry ->
                        val entryId = backStackEntry.arguments?.getLong("entryId") ?: return@composable
                        WorkTimeAddScreen(entryId = entryId, onDone = { navController.popBackStack() })
                    }
                    composable(Destination.BREADCRUMBS.route) { BreadcrumbsScreen() }
                    composable(ObdRoutes.LIVE) {
                        ObdLiveScreen(onOpenSetup = { navController.navigate(ObdRoutes.SETUP) })
                    }
                    composable(ObdRoutes.SETUP) { ObdSetupScreen() }
                    composable(Destination.SETTINGS.route) {
                        SettingsScreen(
                            isSuperUser = app.container.authTokenStore.isSuperUser,
                            onNavigate = { route -> navController.navigate(route) },
                        )
                    }
                    composable(SettingsRoutes.DEFAULT_VEHICLE) { DefaultVehicleSettingsScreen() }
                    composable(SettingsRoutes.GENERAL) {
                        GeneralSettingsScreen(
                            onNavigate = { route -> navController.navigate(route) },
                        )
                    }
                    composable(SettingsRoutes.VPN) { VpnSettingsScreen() }
                    composable(SettingsRoutes.NOTIFICATIONS) { NotificationSettingsScreen() }
                    composable(SettingsRoutes.ACCOUNT) {
                        AccountSettingsScreen(
                            onNavigateToEmploymentConditions = { navController.navigate(SettingsRoutes.EMPLOYMENT_CONDITIONS) },
                        )
                    }
                    composable(SettingsRoutes.EMPLOYMENT_CONDITIONS) { EmploymentConditionsScreen() }
                    composable(SettingsRoutes.ABOUT) {
                        AboutScreen(
                            onOpenLocationCaptureLog = { navController.navigate(SettingsRoutes.LOCATION_CAPTURE_LOG) },
                            onOpenChangelog = { navController.navigate(SettingsRoutes.CHANGELOG) },
                        )
                    }
                    composable(SettingsRoutes.LOCATION_CAPTURE_LOG) { LocationCaptureLogScreen() }
                    composable(SettingsRoutes.CHANGELOG) { ChangelogScreen() }
                    composable(SettingsRoutes.LOCATION_HISTORY) { LocationHistorySettingsScreen() }
                    composable(SettingsRoutes.WATCH_RELAY) { WatchRelaySettingsScreen() }
                    composable(SettingsRoutes.THEME) { ThemeSettingsScreen() }
                    composable(SettingsRoutes.LANGUAGE) { LanguageSettingsScreen() }
                    composable(SettingsRoutes.PRODUCT_MANAGEMENT) {
                        ProductManagementScreen(
                            isSuperUser = app.container.authTokenStore.isSuperUser,
                            onNavigateToImageReview = { navController.navigate(SettingsRoutes.IMAGE_REVIEW) },
                        )
                    }
                    composable(SettingsRoutes.TAGS) { TagsSettingsScreen() }
                    composable(SettingsRoutes.ADMIN) { AdminScreen() }
                    composable(SettingsRoutes.IMAGE_REVIEW) { ImageReviewScreen() }
                    composable(SettingsRoutes.IMAGE_GENERATOR) { ImageGenSettingsScreen() }
                }
            }
        }

    if (confirmingDiscardOnHome) {
        UrsDiscardChangesDialog(
            onDiscard = {
                confirmingDiscardOnHome = false
                navController.navigateHome()
            },
            onKeepEditing = { confirmingDiscardOnHome = false },
        )
    }
    }

private fun NavHostController.navigateToDestination(destination: Destination) {
    navigate(destination.route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * The Home-icon's "jump straight to Home" action, used from every non-Home
 * screen regardless of nesting depth — deliberately simpler than
 * [navigateToDestination]'s save/restoreState (that pattern is for
 * switching between Home's own top-level tiles and preserving each one's
 * scroll position; jumping home from a deeply nested screen, e.g. three
 * levels into Settings, doesn't need any of that, and save/restoreState
 * silently failed to actually navigate at all from that depth — confirmed
 * on-device, not just a theoretical concern).
 */
private fun NavHostController.navigateHome() {
    navigate(Destination.HOME.route) {
        popUpTo(graph.startDestinationId)
        launchSingleTop = true
    }
}

private val FUEL_ROUTE_LABELS = mapOf(
    FuelRoutes.FILLS to R.string.fuel_tile_fills,
    FuelRoutes.ADD to R.string.fuel_tile_add,
    FuelRoutes.STATIONS to R.string.fuel_tile_stations,
    FuelRoutes.STATIONS_MAP to R.string.station_map_title,
    FuelRoutes.STATS to R.string.fuel_tile_stats,
    FuelRoutes.PRICE to R.string.fuel_tile_price,
    FuelRoutes.TRANSFER to R.string.fuel_tile_transfer,
)

private val SETTINGS_ROUTE_LABELS = mapOf(
    SettingsRoutes.GENERAL to R.string.settings_tile_general,
    SettingsRoutes.DEFAULT_VEHICLE to R.string.settings_tile_default_vehicle,
    SettingsRoutes.VPN to R.string.settings_tile_vpn,
    SettingsRoutes.NOTIFICATIONS to R.string.settings_tile_notifications,
    SettingsRoutes.ACCOUNT to R.string.settings_tile_account,
    SettingsRoutes.EMPLOYMENT_CONDITIONS to R.string.employment_conditions_title,
    SettingsRoutes.ABOUT to R.string.settings_tile_about,
    SettingsRoutes.LOCATION_HISTORY to R.string.settings_tile_location_history,
    SettingsRoutes.LOCATION_CAPTURE_LOG to R.string.about_location_capture_details_title,
    SettingsRoutes.CHANGELOG to R.string.about_changelog_title,
    SettingsRoutes.WATCH_RELAY to R.string.settings_tile_watch_relay,
    SettingsRoutes.THEME to R.string.settings_tile_theme,
    SettingsRoutes.LANGUAGE to R.string.settings_tile_language,
    SettingsRoutes.PRODUCT_MANAGEMENT to R.string.settings_tile_product_management,
    SettingsRoutes.TAGS to R.string.settings_tile_tags,
    SettingsRoutes.ADMIN to R.string.settings_tile_admin,
    SettingsRoutes.IMAGE_REVIEW to R.string.settings_tile_image_review,
    SettingsRoutes.IMAGE_GENERATOR to R.string.settings_tile_image_generator,
)

private val VEHICLE_ROUTE_LABELS = mapOf(
    VehicleRoutes.LIST to R.string.vehicle_list_title,
    VehicleRoutes.ADD to R.string.vehicle_add_title,
    VehicleRoutes.VIEW to R.string.vehicle_view_title,
)

private val SERVICE_ROUTE_LABELS = mapOf(
    ServiceRoutes.LIST to R.string.service_list_title,
    ServiceRoutes.ADD to R.string.service_add_title,
)

private val OBD_ROUTE_LABELS = mapOf(
    ObdRoutes.LIVE to R.string.obd_live_title,
    ObdRoutes.SETUP to R.string.obd_setup_title,
)

private val INVENTORY_ROUTE_LABELS = mapOf(
    InventoryRoutes.PRODUCTS to R.string.inventory_products_title,
)

private val SHOPPING_LIST_ROUTE_LABELS = mapOf(
    ShoppingListRoutes.LIST_DETAIL to R.string.shoppinglist_list_detail_title,
)

private val BAKING_ROUTE_LABELS = mapOf(
    BakingRoutes.PLAN_DETAIL to R.string.baking_plan_detail_title,
    BakingRoutes.HISTORY to R.string.baking_history_title,
)

private val NOTES_ROUTE_LABELS = mapOf(
    NotesRoutes.NEW to R.string.note_detail_title_new,
    NotesRoutes.DETAIL to R.string.note_detail_title_edit,
    NotesRoutes.HISTORY to R.string.notes_history_title,
)

private val KANBAN_ROUTE_LABELS = mapOf(
    KanbanRoutes.BOARD_DETAIL to R.string.kanban_board_detail_title,
)

private val JOURNAL_ROUTE_LABELS = mapOf(
    JournalRoutes.DAY to R.string.nav_journal,
    JournalRoutes.OVERVIEW to R.string.nav_journal,
)

private val ASSETS_ROUTE_LABELS = mapOf(
    AssetsRoutes.ADD to R.string.assets_add_title,
    AssetsRoutes.EDIT to R.string.assets_edit_title,
    AssetsRoutes.SET to R.string.assets_set_title,
)

private val BODY_ROUTE_LABELS = mapOf(
    BodyRoutes.ADD to R.string.body_add_title,
)

private val REMINDERS_ROUTE_LABELS = mapOf(
    RemindersRoutes.ADD to R.string.reminder_add_title,
)

// Home, Fuel, Inventory and Shopping List currently get the accent-colored
// top-bar/drawer-icon treatment; every Fuel/Inventory/Shopping List subpage
// route is prefixed accordingly, so a prefix check covers those too without
// listing each one.
private fun isAccentTopBarRoute(route: String): Boolean =
    route.startsWith("fuel/") ||
        route.startsWith("inventory/") ||
        route.startsWith("shoppinglist/") ||
        route.startsWith("vehicle/") ||
        route.startsWith("service/")

private fun currentScreenLabel(route: String): Int =
    Destination.entries.find { it.route == route }?.labelRes
        ?: FUEL_ROUTE_LABELS[route]
        ?: VEHICLE_ROUTE_LABELS[route]
        ?: SERVICE_ROUTE_LABELS[route]
        ?: OBD_ROUTE_LABELS[route]
        ?: SETTINGS_ROUTE_LABELS[route]
        ?: INVENTORY_ROUTE_LABELS[route]
        ?: SHOPPING_LIST_ROUTE_LABELS[route]
        ?: BAKING_ROUTE_LABELS[route]
        ?: NOTES_ROUTE_LABELS[route]
        ?: KANBAN_ROUTE_LABELS[route]
        ?: JOURNAL_ROUTE_LABELS[route]
        ?: ASSETS_ROUTE_LABELS[route]
        ?: BODY_ROUTE_LABELS[route]
        ?: REMINDERS_ROUTE_LABELS[route]
        ?: R.string.app_name
