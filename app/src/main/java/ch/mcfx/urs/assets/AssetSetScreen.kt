package ch.mcfx.urs.assets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.data.local.AssetItemEntity
import ch.mcfx.urs.data.local.priceValue
import ch.mcfx.urs.data.local.subtitle
import ch.mcfx.urs.data.local.title
import ch.mcfx.urs.ui.components.UrsBottomSheet
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsDivider
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsProgressIndicator
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.ursFormScrollPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Spacing

private val FormErrorColor = Color(0xFFD64545)

@Composable
fun AssetSetScreen(
    setId: Long,
    onDone: () -> Unit,
    onEditItem: (Long) -> Unit,
    onAddItemToSet: (String) -> Unit,
    viewModel: AssetSetViewModel = viewModel(factory = AssetSetViewModel.Factory),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val newComment by viewModel.newComment.collectAsStateWithLifecycle()
    val confirmDelete by viewModel.confirmDelete.collectAsStateWithLifecycle()

    LaunchedEffect(setId) { viewModel.open(setId) }
    LaunchedEffect(done) { if (done) onDone() }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!ready) {
            UrsProgressIndicator(Modifier.align(Alignment.Center))
            return@Box
        }
        val statusLabels = assetStatusLabels()
        Column(
            modifier = Modifier.ursFormScrollPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UrsText(
                    if (status == AssetItemEntity.STATUS_ACTIVE) stringResource(R.string.assets_total_value) else statusLabels.getValue(status),
                    style = UrsTheme.typography.caption,
                    color = UrsTheme.colors.onSurfaceMuted,
                )
                UrsText(formatChf(items.sumOf { it.priceValue }), style = UrsTheme.typography.cardTitle)
            }
            UrsTextField(
                value = form.name,
                onValueChange = viewModel::setName,
                label = stringResource(R.string.assets_set_name),
                modifier = Modifier.fillMaxWidth(),
            )
            UrsTextField(
                value = form.description,
                onValueChange = viewModel::setDescription,
                label = stringResource(R.string.assets_set_description),
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
            if (form.submitFailed) {
                UrsText(stringResource(R.string.error_save), color = FormErrorColor, style = UrsTheme.typography.body)
            }
            UrsButton(
                text = stringResource(if (form.submitting) R.string.saving else R.string.save),
                onClick = viewModel::submit,
                enabled = form.isValid && !form.submitting,
                modifier = Modifier.fillMaxWidth(),
            )

            UrsText(stringResource(R.string.assets_set_items), style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
            if (items.isEmpty()) {
                UrsText(stringResource(R.string.assets_set_items_empty), style = UrsTheme.typography.body, color = UrsTheme.colors.onSurfaceMuted)
            }
            items.forEachIndexed { index, item ->
                if (index > 0) UrsDivider()
                SetItemRow(item, statusLabels, onClick = { onEditItem(item.id) })
            }
            UrsOutlinedButton(
                text = stringResource(R.string.assets_set_add_item),
                onClick = { viewModel.currentPublicId()?.let(onAddItemToSet) },
                modifier = Modifier.fillMaxWidth(),
            )

            AssetCommentsEditor(
                comments = comments,
                newComment = newComment,
                onTextChange = viewModel::setNewCommentText,
                onDateChange = viewModel::setNewCommentDate,
                onAdd = viewModel::addComment,
                onDelete = viewModel::deleteComment,
            )

            UrsOutlinedButton(
                text = stringResource(R.string.assets_set_delete),
                onClick = viewModel::requestDelete,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmDelete) {
        UrsBottomSheet(onDismissRequest = viewModel::cancelDelete) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                UrsText(stringResource(R.string.assets_set_delete_title), style = UrsTheme.typography.cardTitle)
                UrsText(
                    if (items.isEmpty()) {
                        stringResource(R.string.assets_set_delete_body_empty)
                    } else {
                        stringResource(R.string.assets_set_delete_body, items.size)
                    },
                    style = UrsTheme.typography.body,
                    color = UrsTheme.colors.onSurfaceMuted,
                )
                if (items.isEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        UrsOutlinedButton(text = stringResource(R.string.cancel), onClick = viewModel::cancelDelete, modifier = Modifier.weight(1f))
                        UrsButton(text = stringResource(R.string.assets_delete), onClick = { viewModel.delete(deleteItems = false) }, modifier = Modifier.weight(1f))
                    }
                } else {
                    UrsButton(
                        text = stringResource(R.string.assets_set_keep_items),
                        onClick = { viewModel.delete(deleteItems = false) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    UrsOutlinedButton(
                        text = stringResource(R.string.assets_set_delete_items),
                        onClick = { viewModel.delete(deleteItems = true) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    UrsOutlinedButton(text = stringResource(R.string.cancel), onClick = viewModel::cancelDelete, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun SetItemRow(item: AssetItemEntity, statusLabels: Map<String, String>, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UrsText(item.title, style = UrsTheme.typography.body, modifier = Modifier.weight(1f))
            UrsText(item.price?.let { formatChf(item.priceValue) } ?: "–", style = UrsTheme.typography.body)
        }
        val meta = listOfNotNull(
            item.subtitle.ifBlank { null },
            item.purchaseDate,
            item.dealer.ifBlank { null },
            if (item.status != AssetItemEntity.STATUS_ACTIVE) statusLabels.getValue(item.status) else null,
        ).joinToString(" · ")
        if (meta.isNotEmpty()) {
            UrsText(meta, style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
        }
    }
}
