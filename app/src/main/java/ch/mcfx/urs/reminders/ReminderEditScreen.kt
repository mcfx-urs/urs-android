package ch.mcfx.urs.reminders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.ui.components.UrsBottomSheet
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsDateField
import ch.mcfx.urs.ui.components.UrsFilterChip
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.UrsTimeField
import ch.mcfx.urs.ui.components.ursFormScrollPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Spacing

/** Add or edit one reminder: a title, a date and a time, with quick picks for the usual times. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderEditScreen(
    onDone: () -> Unit,
    /** Null adds a new reminder; set edits that existing row. */
    reminderId: Long? = null,
    viewModel: ReminderEditViewModel = viewModel(factory = ReminderEditViewModel.Factory),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(reminderId) { viewModel.load(reminderId) }
    LaunchedEffect(saved) { if (saved) onDone() }

    Column(modifier = Modifier.ursFormScrollPadding(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        UrsTextField(
            value = form.title,
            onValueChange = viewModel::setTitle,
            label = stringResource(R.string.reminder_title_label),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsDateField(
                value = form.date,
                onValueChange = viewModel::setDate,
                label = stringResource(R.string.reminder_date),
                modifier = Modifier.weight(1f),
            )
            UrsTimeField(
                value = form.time,
                onValueChange = viewModel::setTime,
                label = stringResource(R.string.reminder_time),
                modifier = Modifier.weight(1f),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            UrsFilterChip(stringResource(R.string.reminder_quick_hour), selected = false, onClick = viewModel::pickInOneHour)
            UrsFilterChip(stringResource(R.string.reminder_quick_evening), selected = false, onClick = viewModel::pickThisEvening)
            UrsFilterChip(stringResource(R.string.reminder_quick_tomorrow), selected = false, onClick = viewModel::pickTomorrowMorning)
        }

        UrsButton(
            text = stringResource(R.string.save),
            onClick = viewModel::save,
            enabled = form.title.isNotBlank() && form.loaded,
            modifier = Modifier.fillMaxWidth(),
        )
        if (reminderId != null) {
            UrsOutlinedButton(
                text = stringResource(R.string.reminder_delete),
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmDelete) {
        UrsBottomSheet(onDismissRequest = { confirmDelete = false }) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                UrsText(stringResource(R.string.reminder_delete_confirm_title), style = UrsTheme.typography.cardTitle)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    UrsOutlinedButton(text = stringResource(R.string.cancel), onClick = { confirmDelete = false }, modifier = Modifier.weight(1f))
                    UrsButton(text = stringResource(R.string.reminder_delete), onClick = viewModel::delete, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
