package ch.mcfx.urs.assets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.data.AssetCategory
import ch.mcfx.urs.data.local.AssetItemEntity
import ch.mcfx.urs.data.local.priceValue
import ch.mcfx.urs.data.local.publicId
import ch.mcfx.urs.data.local.subtitle
import ch.mcfx.urs.data.local.title
import ch.mcfx.urs.data.toRaw
import ch.mcfx.urs.ui.components.UrsBottomSheet
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsCard
import ch.mcfx.urs.ui.components.UrsDivider
import ch.mcfx.urs.ui.components.UrsDropdownField
import ch.mcfx.urs.ui.components.UrsFab
import ch.mcfx.urs.ui.components.UrsIcon
import ch.mcfx.urs.ui.components.UrsIconButton
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsProgressIndicator
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.ursScreenContentPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing

private val FabIconStyle = TextStyle(fontSize = 28.sp)
private val FormErrorColor = Color(0xFFD64545)

@Composable
fun AssetsScreen(
    onAddItem: () -> Unit,
    onEditItem: (Long) -> Unit,
    onDuplicateItem: (Long) -> Unit,
    onOpenSet: (Long) -> Unit,
    onAddItemToSet: (String) -> Unit,
    viewModel: AssetsViewModel = viewModel(factory = AssetsViewModel.Factory),
) {
    val listState by viewModel.listState.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val actionSheetItem by viewModel.actionSheetItem.collectAsStateWithLifecycle()
    val pendingDeleteItem by viewModel.pendingDeleteItem.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.load() }

    Box(modifier = Modifier.fillMaxSize()) {
        if (listState.loading) {
            UrsProgressIndicator(Modifier.align(Alignment.Center))
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                FilterRow(
                    categoryFilter = categoryFilter,
                    statusFilter = statusFilter,
                    onCategorySelect = viewModel::setCategoryFilter,
                    onStatusSelect = viewModel::setStatusFilter,
                )
                TotalValueBar(listState)
                AssetList(
                    state = listState,
                    onItemClick = { onEditItem(it.id) },
                    onItemLongPress = viewModel::openActionSheet,
                    onOpenSet = onOpenSet,
                    onAddItemToSet = onAddItemToSet,
                )
            }
        }

        UrsFab(onClick = onAddItem, modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l)) {
            UrsText(text = "+", style = FabIconStyle, color = UrsTheme.colors.onAccent)
        }
    }

    actionSheetItem?.let { item ->
        UrsBottomSheet(onDismissRequest = viewModel::closeActionSheet) {
            Column(modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l)) {
                ActionSheetRow(label = stringResource(R.string.assets_edit), icon = Icons.Filled.Edit, onClick = {
                    viewModel.closeActionSheet()
                    onEditItem(item.id)
                })
                ActionSheetRow(label = stringResource(R.string.assets_duplicate), icon = Icons.Filled.ContentCopy, onClick = {
                    viewModel.closeActionSheet()
                    onDuplicateItem(item.id)
                })
                ActionSheetRow(
                    label = stringResource(R.string.assets_delete),
                    icon = Icons.Filled.Delete,
                    onClick = viewModel::requestDelete,
                    tint = FormErrorColor,
                )
            }
        }
    }

    if (pendingDeleteItem != null) {
        UrsBottomSheet(onDismissRequest = viewModel::cancelDelete) {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.l).padding(bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                UrsText(stringResource(R.string.assets_delete_confirm_title), style = UrsTheme.typography.cardTitle)
                UrsText(stringResource(R.string.assets_delete_confirm_body), style = UrsTheme.typography.body, color = UrsTheme.colors.onSurfaceMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    UrsOutlinedButton(text = stringResource(R.string.cancel), onClick = viewModel::cancelDelete, modifier = Modifier.weight(1f))
                    UrsButton(text = stringResource(R.string.assets_delete), onClick = viewModel::confirmDelete, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    categoryFilter: AssetCategory?,
    statusFilter: String?,
    onCategorySelect: (AssetCategory?) -> Unit,
    onStatusSelect: (String?) -> Unit,
) {
    val allLabel = stringResource(R.string.assets_filter_all)
    val statusLabels = assetStatusLabels()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l).padding(top = Spacing.l),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsDropdownField(
            label = stringResource(R.string.assets_filter_category),
            options = listOf<AssetCategory?>(null) + AssetCategory.entries,
            selectedLabel = categoryFilter?.toRaw() ?: allLabel,
            optionLabel = { it?.toRaw() ?: allLabel },
            onSelect = onCategorySelect,
            modifier = Modifier.weight(1f),
        )
        UrsDropdownField(
            label = stringResource(R.string.assets_filter_status),
            options = listOf<String?>(null) + AssetItemEntity.STATUSES,
            selectedLabel = statusFilter?.let { statusLabels.getValue(it) } ?: allLabel,
            optionLabel = { it?.let { s -> statusLabels.getValue(s) } ?: allLabel },
            onSelect = onStatusSelect,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TotalValueBar(state: AssetsListState) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l).padding(top = Spacing.m),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            UrsText(stringResource(R.string.assets_total_value), style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
            if (state.withoutPrice > 0) {
                UrsText(
                    stringResource(R.string.assets_without_price, state.withoutPrice),
                    style = UrsTheme.typography.caption,
                    color = UrsTheme.colors.onSurfaceMuted,
                )
            }
        }
        UrsText(formatChf(state.total), style = UrsTheme.typography.cardTitle)
    }
}

@Composable
private fun AssetList(
    state: AssetsListState,
    onItemClick: (AssetItemEntity) -> Unit,
    onItemLongPress: (AssetItemEntity) -> Unit,
    onOpenSet: (Long) -> Unit,
    onAddItemToSet: (String) -> Unit,
) {
    if (state.entries.isEmpty()) {
        Box(Modifier.fillMaxSize()) {
            UrsText(
                stringResource(if (state.filtering) R.string.assets_list_no_match else R.string.assets_list_empty),
                modifier = Modifier.align(Alignment.Center),
                color = UrsTheme.colors.onSurfaceMuted,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = ursScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        items(
            state.entries,
            key = { entry ->
                when (entry) {
                    is AssetListEntry.SetGroup -> "set-${entry.set.id}"
                    is AssetListEntry.Loose -> "item-${entry.item.id}"
                }
            },
        ) { entry ->
            when (entry) {
                is AssetListEntry.Loose -> UrsCard(radius = Radius.row, modifier = Modifier.fillMaxWidth()) {
                    ItemRow(entry.item, onItemClick, onItemLongPress)
                }
                is AssetListEntry.SetGroup -> SetGroupCard(entry, onItemClick, onItemLongPress, onOpenSet, onAddItemToSet)
            }
        }
    }
}

@Composable
private fun SetGroupCard(
    group: AssetListEntry.SetGroup,
    onItemClick: (AssetItemEntity) -> Unit,
    onItemLongPress: (AssetItemEntity) -> Unit,
    onOpenSet: (Long) -> Unit,
    onAddItemToSet: (String) -> Unit,
) {
    val statusLabels = assetStatusLabels()
    UrsCard(radius = Radius.row, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(Spacing.l)) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onOpenSet(group.set.id) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                UrsText(group.set.name, style = UrsTheme.typography.cardTitle)
                val meta = buildList {
                    add(stringResource(R.string.assets_set_item_count, group.items.size))
                    if (group.status != AssetItemEntity.STATUS_ACTIVE) add(statusLabels.getValue(group.status))
                }.joinToString(" · ")
                UrsText(meta, style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
            }
            UrsText(formatChf(group.items.sumOf { it.priceValue }), style = UrsTheme.typography.cardTitle)
            UrsIconButton(
                onClick = { onAddItemToSet(group.set.publicId) },
                contentDescription = stringResource(R.string.assets_set_add_item),
                imageVector = Icons.Filled.Add,
            )
        }
        group.items.forEach { item ->
            UrsDivider()
            ItemRow(item, onItemClick, onItemLongPress, nested = true)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemRow(
    item: AssetItemEntity,
    onClick: (AssetItemEntity) -> Unit,
    onLongPress: (AssetItemEntity) -> Unit,
    nested: Boolean = false,
) {
    val statusLabels = assetStatusLabels()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { onClick(item) }, onLongClick = { onLongPress(item) })
            .padding(vertical = if (nested) Spacing.s else 0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UrsText(item.title, style = if (nested) UrsTheme.typography.body else UrsTheme.typography.cardTitle, modifier = Modifier.weight(1f))
            UrsText(item.price?.let { formatChf(item.priceValue) } ?: "–", style = UrsTheme.typography.cardTitle)
        }
        Spacer(Modifier.height(Spacing.xs))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            UrsText(
                listOf(item.subtitle, item.category.toRaw(), item.location).filter { it.isNotBlank() }.joinToString(" · "),
                style = UrsTheme.typography.caption,
                color = UrsTheme.colors.onSurfaceMuted,
                modifier = Modifier.weight(1f),
            )
            if (item.status != AssetItemEntity.STATUS_ACTIVE) {
                UrsText(statusLabels.getValue(item.status), style = UrsTheme.typography.caption, color = UrsTheme.colors.onSurfaceMuted)
            }
        }
    }
}

@Composable
private fun ActionSheetRow(label: String, icon: ImageVector, onClick: () -> Unit, tint: Color = UrsTheme.colors.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UrsIcon(imageVector = icon, contentDescription = null, tint = tint)
        UrsText(label, style = UrsTheme.typography.cardTitle, color = tint)
    }
}
