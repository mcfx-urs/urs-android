package ch.mcfx.urs.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.chores.parseChoreColor
import ch.mcfx.urs.chores.readableTextColor
import ch.mcfx.urs.data.TagDomain
import ch.mcfx.urs.data.remote.TagDto
import ch.mcfx.urs.ui.components.UrsBottomSheet
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsCard
import ch.mcfx.urs.ui.components.UrsColorWheelDialog
import ch.mcfx.urs.ui.components.UrsFilterChip
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsPill
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing

// No "error" role in the design system's palette yet — same local-constant
// pattern already used in the other screens.
private val FormErrorColor = Color(0xFFD64545)

/**
 * Settings → Tags — lists the tags of one feature pool at a time
 * (mcfx-urs/urs-backend#26) with their current colors. Tapping a tag opens
 * an editor to recolor (mcfx-urs/urs-android#103), rename or delete it; the
 * color uses the free-form color-wheel picker Life Map/Breadcrumbs'
 * track-color setting already uses ([UrsColorWheelDialog]) — any individual
 * color, not a fixed palette, since a small fixed pool doesn't actually solve
 * two tags colliding once there are more tags than palette entries.
 */
@Composable
fun TagsSettingsScreen(viewModel: TagsSettingsViewModel = viewModel(factory = TagsSettingsViewModel.Factory)) {
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val selectedDomain by viewModel.selectedDomain.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            TagDomain.entries.forEach { domain ->
                UrsFilterChip(
                    label = stringResource(domain.labelRes()),
                    selected = domain == selectedDomain,
                    onClick = { viewModel.selectDomain(domain) },
                )
            }
        }

        if (tags.isEmpty()) {
            Box(Modifier.fillMaxSize()) {
                UrsText(
                    text = stringResource(R.string.tags_settings_empty),
                    color = UrsTheme.colors.onSurfaceMuted,
                    modifier = Modifier.align(Alignment.Center).padding(Spacing.l),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                items(tags, key = { it.name }) { tag ->
                    TagRow(tag = tag, onClick = { viewModel.openEditor(tag) })
                }
            }
        }
    }

    val currentEditor = editor
    if (currentEditor != null) {
        UrsBottomSheet(onDismissRequest = viewModel::closeEditor) {
            if (currentEditor.confirmingDelete) {
                DeleteTagSheet(
                    error = currentEditor.error,
                    saving = currentEditor.saving,
                    onConfirm = viewModel::confirmDelete,
                    onCancel = viewModel::cancelDelete,
                )
            } else {
                TagEditorSheet(
                    editor = currentEditor,
                    onNameChange = viewModel::setName,
                    onPickColor = viewModel::openColorPicker,
                    onSave = viewModel::save,
                    onDelete = viewModel::requestDelete,
                )
            }
        }
        if (currentEditor.colorPickerOpen) {
            UrsColorWheelDialog(
                initialColor = parseChoreColor(currentEditor.color).toArgb(),
                title = currentEditor.name,
                onConfirm = { argb -> viewModel.setColor(String.format("#%06X", argb and 0xFFFFFF)) },
                onDismiss = viewModel::closeColorPicker,
            )
        }
    }
}

private fun TagDomain.labelRes(): Int = when (this) {
    TagDomain.NOTE -> R.string.tags_domain_note
    TagDomain.KANBAN -> R.string.tags_domain_kanban
    TagDomain.ASSET -> R.string.tags_domain_asset
    TagDomain.STORE -> R.string.tags_domain_store
}

@Composable
private fun TagRow(tag: TagDto, onClick: () -> Unit) {
    val color = parseChoreColor(tag.color)
    UrsCard(
        radius = Radius.row,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        UrsPill(text = tag.name, containerColor = color, contentColor = readableTextColor(color))
    }
}

@Composable
private fun TagEditorSheet(
    editor: TagEditorState,
    onNameChange: (String) -> Unit,
    onPickColor: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsTextField(
            value = editor.name,
            onValueChange = onNameChange,
            label = stringResource(R.string.tags_edit_name),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onPickColor).padding(vertical = Spacing.s),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(parseChoreColor(editor.color)))
            UrsText(stringResource(R.string.tags_edit_color), style = UrsTheme.typography.cardTitle)
        }
        editor.error?.let {
            UrsText(
                stringResource(if (it == TagEditorError.NAME_TAKEN) R.string.tags_error_exists else R.string.error_save),
                color = FormErrorColor,
                style = UrsTheme.typography.body,
            )
        }
        UrsButton(
            text = stringResource(if (editor.saving) R.string.saving else R.string.save),
            onClick = onSave,
            enabled = editor.name.isNotBlank() && !editor.saving,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsOutlinedButton(
            text = stringResource(R.string.tags_edit_delete),
            onClick = onDelete,
            enabled = !editor.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DeleteTagSheet(error: TagEditorError?, saving: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsText(stringResource(R.string.tags_delete_confirm_title), style = UrsTheme.typography.cardTitle)
        UrsText(
            stringResource(R.string.tags_delete_confirm_body),
            style = UrsTheme.typography.body,
            color = UrsTheme.colors.onSurfaceMuted,
        )
        if (error != null) {
            UrsText(stringResource(R.string.error_save), color = FormErrorColor, style = UrsTheme.typography.body)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsOutlinedButton(text = stringResource(R.string.cancel), onClick = onCancel, modifier = Modifier.weight(1f))
            UrsButton(
                text = stringResource(R.string.tags_edit_delete),
                onClick = onConfirm,
                enabled = !saving,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
