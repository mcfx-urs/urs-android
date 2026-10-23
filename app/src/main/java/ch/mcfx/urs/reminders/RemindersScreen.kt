package ch.mcfx.urs.reminders

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.data.local.UserReminderEntity
import ch.mcfx.urs.notifications.NoteAlarmScheduler
import ch.mcfx.urs.ui.components.UrsCard
import ch.mcfx.urs.ui.components.UrsFab
import ch.mcfx.urs.ui.components.UrsIconButton
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsProgressIndicator
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.ursScreenContentPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing

private val FabIconStyle = TextStyle(fontSize = 28.sp)
private val OverdueColor = Color(0xFFD64545)

@Composable
fun RemindersScreen(
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: RemindersViewModel = viewModel(factory = RemindersViewModel.Factory),
) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    var showDone by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // A reminder alerts only with both permissions: without exact alarms no
    // alarm is set, without notifications the alarm fires but shows nothing.
    var notificationsGranted by remember { mutableStateOf(notificationsGranted(context)) }
    var exactAlarmsGranted by remember { mutableStateOf(NoteAlarmScheduler.canScheduleExactAlarms(context)) }
    var notificationRequestAsked by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { notificationsGranted = it }

    LaunchedEffect(Unit) {
        if (!notificationsGranted && !notificationRequestAsked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationRequestAsked = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Exact alarms are granted in system settings: re-check on return and arm
    // the alarms that could not be set while the permission was missing.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsGranted = notificationsGranted(context)
                val exact = NoteAlarmScheduler.canScheduleExactAlarms(context)
                if (exact && !exactAlarmsGranted) viewModel.rearmAll()
                exactAlarmsGranted = exact
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!notificationsGranted || !exactAlarmsGranted) {
                ReminderPermissionBanner(
                    notificationsGranted = notificationsGranted,
                    exactAlarmsGranted = exactAlarmsGranted,
                    // The system dialog no longer shows once it was declined;
                    // the app's notification settings always work.
                    onGrantNotifications = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    },
                    onGrantExactAlarms = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                        )
                    },
                    modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.l),
                )
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val current = sections
                when {
                    current == null -> UrsProgressIndicator(Modifier.align(Alignment.Center))
                    current.overdue.isEmpty() && current.upcoming.isEmpty() && current.done.isEmpty() -> UrsText(
                        stringResource(R.string.reminders_empty),
                        style = UrsTheme.typography.body,
                        color = UrsTheme.colors.onSurfaceMuted,
                        modifier = Modifier.align(Alignment.Center).padding(Spacing.xl),
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = ursScreenContentPadding(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.m),
                    ) {
                        items(current.overdue, key = { "o${it.id}" }) { r ->
                            ReminderRow(r, overdue = true, onClick = { onEdit(r.id) }, onDone = { viewModel.markDone(r) })
                        }
                        items(current.upcoming, key = { "u${it.id}" }) { r ->
                            ReminderRow(r, overdue = false, onClick = { onEdit(r.id) }, onDone = { viewModel.markDone(r) })
                        }
                        if (current.done.isNotEmpty()) {
                            item(key = "done-header") {
                                UrsText(
                                    stringResource(R.string.reminders_done_header, current.done.size),
                                    style = UrsTheme.typography.cardTitle,
                                    color = UrsTheme.colors.onSurfaceMuted,
                                    modifier = Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(vertical = Spacing.s),
                                )
                            }
                            if (showDone) {
                                items(current.done, key = { "d${it.id}" }) { r ->
                                    ReminderRow(r, overdue = false, onClick = { onEdit(r.id) }, onDone = null)
                                }
                            }
                        }
                    }
                }
            }
        }

        UrsFab(onClick = onAdd, modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l)) {
            UrsText(text = "+", style = FabIconStyle, color = UrsTheme.colors.onAccent)
        }
    }
}

private fun notificationsGranted(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            )

@Composable
private fun ReminderPermissionBanner(
    notificationsGranted: Boolean,
    exactAlarmsGranted: Boolean,
    onGrantNotifications: () -> Unit,
    onGrantExactAlarms: () -> Unit,
    modifier: Modifier = Modifier,
) {
    UrsCard(radius = Radius.row, modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            UrsText(stringResource(R.string.reminders_permission_missing), style = UrsTheme.typography.body, color = OverdueColor)
            if (!notificationsGranted) {
                UrsOutlinedButton(
                    text = stringResource(R.string.notifications_permission_label),
                    onClick = onGrantNotifications,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!exactAlarmsGranted) {
                UrsOutlinedButton(
                    text = stringResource(R.string.notifications_exact_alarm_label),
                    onClick = onGrantExactAlarms,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ReminderRow(reminder: UserReminderEntity, overdue: Boolean, onClick: () -> Unit, onDone: (() -> Unit)?) {
    val colors = UrsTheme.colors
    UrsCard(radius = Radius.row, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                UrsText(reminder.title, style = UrsTheme.typography.cardTitle)
                UrsText(
                    reminder.remindAt.take(16),
                    style = UrsTheme.typography.caption,
                    color = if (overdue) OverdueColor else colors.onSurfaceMuted,
                )
            }
            if (onDone != null) {
                UrsIconButton(
                    onClick = onDone,
                    contentDescription = stringResource(R.string.reminder_action_done),
                    imageVector = Icons.Filled.Check,
                )
            }
        }
    }
}
