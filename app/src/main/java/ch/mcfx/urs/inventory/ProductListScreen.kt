package ch.mcfx.urs.inventory

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import ch.mcfx.urs.settings.PortraitCaptureActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import ch.mcfx.urs.R
import ch.mcfx.urs.data.local.CatalogCategoryEntity
import ch.mcfx.urs.data.local.CatalogProductEntity
import ch.mcfx.urs.data.local.ListEntity
import ch.mcfx.urs.data.local.SyncStatus
import ch.mcfx.urs.ui.components.CatalogImagePicker
import ch.mcfx.urs.ui.components.CloneFromScanSheet
import ch.mcfx.urs.ui.components.UrsBottomSheet
import ch.mcfx.urs.ui.components.UrsButton
import ch.mcfx.urs.ui.components.UrsCard
import ch.mcfx.urs.ui.components.UrsCheckbox
import ch.mcfx.urs.ui.components.UrsConfirmBar
import ch.mcfx.urs.ui.components.UrsDropdownField
import ch.mcfx.urs.ui.components.UrsFab
import ch.mcfx.urs.ui.components.UrsIcon
import ch.mcfx.urs.ui.components.UrsIconButton
import ch.mcfx.urs.ui.components.UrsOutlinedButton
import ch.mcfx.urs.ui.components.UrsProgressIndicator
import ch.mcfx.urs.ui.components.UrsSquareTile
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.UrsTextField
import ch.mcfx.urs.ui.components.ursScreenContentPadding
import ch.mcfx.urs.ui.icons.IconCatalog
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing

private val FabIconStyle = TextStyle(fontSize = 28.sp)
private const val ShoppingListFeedbackTimeoutMillis = 4000L

@Composable
fun ProductListScreen(
    inventoryId: String,
    inventoryName: String,
    viewModel: ProductsViewModel = viewModel(
        factory = ProductsViewModel.factory(inventoryId, inventoryName, stringResource(R.string.inventory_uncategorized)),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val showForm by viewModel.showForm.collectAsStateWithLifecycle()
    val settingsForm by viewModel.settingsForm.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()
    val imageSuggestionsOpen by viewModel.imageSuggestionsOpen.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            UrsText(
                inventoryName,
                style = UrsTheme.typography.screenTitle,
                color = UrsTheme.colors.accent,
                modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
            )
            when (val state = uiState) {
                ProductsUiState.Loading -> Box(Modifier.fillMaxSize()) {
                    UrsProgressIndicator(Modifier.align(Alignment.Center))
                }

                is ProductsUiState.Data -> ProductGrid(
                    groups = state.groups,
                    onOpenSettings = viewModel::openSettings,
                )
            }
        }

        if (uiState is ProductsUiState.Data) {
            UrsFab(
                onClick = viewModel::openForm,
                modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
            ) {
                UrsText(text = "+", style = FabIconStyle, color = UrsTheme.colors.onAccent)
            }
        }
    }

    val categories by viewModel.categories.collectAsStateWithLifecycle()

    if (showForm) {
        UrsBottomSheet(onDismissRequest = viewModel::closeForm) {
            AddInventoryProductForm(form = formState, query = query, results = results, categories = categories, viewModel = viewModel)
        }
    }

    if (showSettings) {
        val shoppingLists by viewModel.shoppingLists.collectAsStateWithLifecycle()
        UrsBottomSheet(onDismissRequest = viewModel::closeSettings) {
            if (settingsForm.listPickerOpen) {
                ShoppingListPicker(form = settingsForm, lists = shoppingLists, viewModel = viewModel)
            } else {
                ProductSettingsForm(form = settingsForm, viewModel = viewModel)
            }
        }
    }

    CloneFromScanSheet(controller = viewModel.cloneDraft, onSubmit = viewModel::submitClone)

    if (imageSuggestionsOpen) {
        UrsBottomSheet(onDismissRequest = viewModel::cancelImageSuggestions) {
            UrsText(
                text = stringResource(R.string.product_image_suggestions_title),
                style = UrsTheme.typography.cardTitle,
                modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
            )
            CatalogImagePicker(
                loadPage = viewModel::searchImages,
                initialQuery = query,
                onSelect = viewModel::confirmCreateAndTrackWithImage,
            )
            UrsOutlinedButton(
                text = stringResource(R.string.product_image_suggestions_skip),
                onClick = { viewModel.confirmCreateAndTrackWithImage(null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.m),
            )
        }
    }
}

@Composable
private fun ProductGrid(
    groups: List<InventoryCategoryGroup>,
    onOpenSettings: (InventoryProductTile) -> Unit,
) {
    if (groups.isEmpty()) {
        Box(Modifier.fillMaxSize()) {
            UrsText(
                stringResource(R.string.inventory_products_empty),
                modifier = Modifier.align(Alignment.Center),
                color = UrsTheme.colors.onSurfaceMuted,
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = ursScreenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        groups.forEach { group ->
            item(key = "header-${group.categoryName}", span = { GridItemSpan(maxLineSpan) }) {
                UrsText(
                    group.categoryName,
                    style = UrsTheme.typography.body,
                    color = UrsTheme.colors.accent,
                    modifier = Modifier.padding(top = Spacing.l, bottom = Spacing.xs),
                )
            }
            gridItems(group.products, key = { it.product.id }) { tile ->
                ProductTile(tile = tile, onClick = { onOpenSettings(tile) })
            }
        }
    }
}

@Composable
private fun ProductTile(tile: InventoryProductTile, onClick: () -> Unit) {
    val product = tile.product
    val quantity = product.quantity
    // Below either threshold (whichever is set) draws the same hazard
    // border as the shopping list's "only buy on sale" marker — the tile
    // format has no room for the row layout's separate orange/red warning
    // colors, so both threshold levels collapse into one visual cue here.
    val belowThreshold = quantity != null &&
        ((product.secondThreshold != null && quantity <= product.secondThreshold) ||
            (product.firstThreshold != null && quantity <= product.firstThreshold))
    val syncBadge = when (product.syncStatus) {
        SyncStatus.PENDING -> stringResource(R.string.fill_status_pending)
        SyncStatus.FAILED -> stringResource(R.string.fill_status_failed)
        SyncStatus.SYNCED -> null
    }

    UrsSquareTile(
        title = tile.name,
        catalogImageId = tile.catalogImageId,
        onClick = onClick,
        quantityBadge = quantity?.toString() ?: stringResource(R.string.inventory_product_not_tracked),
        topEndBadge = syncBadge,
        hazardBorder = belowThreshold,
    )
}

@Composable
private fun AddInventoryProductForm(
    form: AddProductFormState,
    query: String,
    results: List<CatalogProductEntity>,
    categories: List<CatalogCategoryEntity>,
    viewModel: ProductsViewModel,
) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.xl).heightIn(max = 480.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsText(stringResource(R.string.inventory_product_add), style = UrsTheme.typography.screenTitle)

        UrsTextField(
            value = query,
            onValueChange = viewModel::setQuery,
            label = stringResource(R.string.inventory_product_name),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Category for the product about to be created (mcfx-urs/urs-android#115) —
        // only meaningful once the "create custom product" button below is
        // actually reachable (no search results yet), but shown alongside the
        // name field so it's set before either the scan or the create button
        // is used, not as an afterthought.
        val selectedCategory = categories.find { it.id == form.categoryId }
        val noCategoryLabel = stringResource(R.string.product_management_no_category)
        UrsDropdownField(
            label = stringResource(R.string.product_management_category_label),
            options = listOf(null) + categories,
            selectedLabel = selectedCategory?.name ?: noCategoryLabel,
            optionLabel = { it?.name ?: noCategoryLabel },
            onSelect = { viewModel.setCategory(it?.id) },
            modifier = Modifier.fillMaxWidth(),
        )

        val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
            result.contents?.let { viewModel.onBarcodeScanned(it) }
        }
        UrsOutlinedButton(
            text = stringResource(if (form.scanning) R.string.product_scanning else R.string.product_scan_barcode),
            enabled = !form.scanning,
            onClick = {
                scanLauncher.launch(
                    ScanOptions()
                        .setDesiredBarcodeFormats(ScanOptions.PRODUCT_CODE_TYPES)
                        .setBeepEnabled(false)
                        .setOrientationLocked(true)
                        .setCaptureActivity(PortraitCaptureActivity::class.java),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (form.barcodeNotFound) {
            UrsText(
                stringResource(R.string.product_barcode_not_found),
                style = UrsTheme.typography.body,
                color = UrsTheme.colors.onSurfaceMuted,
            )
        }
        if (form.scannedBarcode != null) {
            UrsOutlinedButton(
                text = stringResource(R.string.product_scan_variant_open),
                onClick = viewModel::openCloneSheet,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (query.isNotBlank()) {
            if (results.isEmpty()) {
                UrsText(
                    stringResource(R.string.shoppinglist_add_product_no_results),
                    color = UrsTheme.colors.onSurfaceMuted,
                    style = UrsTheme.typography.body,
                )
                if (form.submitFailed) {
                    UrsText(stringResource(R.string.error_save), color = UrsTheme.colors.onSurfaceMuted, style = UrsTheme.typography.body)
                }
                UrsButton(
                    text = stringResource(R.string.shoppinglist_add_custom_product),
                    onClick = viewModel::createAndTrackProduct,
                    enabled = !form.submitting,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    items(results, key = { it.id }) { result ->
                        CatalogResultRow(result = result, onClick = { viewModel.trackExistingProduct(result) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogResultRow(result: CatalogProductEntity, onClick: () -> Unit) {
    UrsCard(
        radius = Radius.row,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsIcon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = UrsTheme.colors.accent,
                modifier = Modifier.width(24.dp),
            )
            UrsText(result.name, style = UrsTheme.typography.body)
        }
    }
}

@Composable
private fun ProductSettingsForm(form: ProductSettingsFormState, viewModel: ProductsViewModel) {
    val tile = form.product ?: return
    val thresholdOrderError = stringResource(R.string.inventory_settings_error_threshold_order)
    val reminderFieldsError = stringResource(R.string.inventory_settings_error_reminder_fields)
    val saveError = stringResource(R.string.error_save)
    val reminderTitle = stringResource(R.string.inventory_settings_reminder_title, tile.name)
    val reminderBody = stringResource(R.string.inventory_settings_reminder_body, tile.name)

    Column(
        modifier = Modifier.padding(horizontal = Spacing.xl).padding(bottom = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        UrsText(
            stringResource(R.string.inventory_settings_title, tile.name),
            style = UrsTheme.typography.screenTitle,
        )

        UrsTextField(
            value = form.quantity,
            onValueChange = viewModel::setSettingsQuantity,
            label = stringResource(R.string.inventory_settings_quantity),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // Quick-adjust buttons — ±1 for a single unit, ±7 for weekly-batch
        // products (e.g. medication prepared once a week). Fixed steps, not
        // configurable.
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            UrsOutlinedButton(
                text = stringResource(R.string.inventory_settings_quantity_minus_seven),
                onClick = { viewModel.adjustSettingsQuantity(-7) },
                modifier = Modifier.weight(1f),
            )
            UrsOutlinedButton(
                text = stringResource(R.string.inventory_settings_quantity_minus_one),
                onClick = { viewModel.adjustSettingsQuantity(-1) },
                modifier = Modifier.weight(1f),
            )
            UrsOutlinedButton(
                text = stringResource(R.string.inventory_settings_quantity_plus_one),
                onClick = { viewModel.adjustSettingsQuantity(1) },
                modifier = Modifier.weight(1f),
            )
            UrsOutlinedButton(
                text = stringResource(R.string.inventory_settings_quantity_plus_seven),
                onClick = { viewModel.adjustSettingsQuantity(7) },
                modifier = Modifier.weight(1f),
            )
        }
        UrsOutlinedButton(
            text = stringResource(R.string.inventory_add_to_shopping_list),
            onClick = viewModel::openListPicker,
            modifier = Modifier.fillMaxWidth(),
        )
        form.listFeedback?.let { feedback ->
            ShoppingListFeedbackBar(
                feedback = feedback,
                onUndo = viewModel::undoShoppingListAdd,
                onDismiss = viewModel::dismissShoppingListFeedback,
            )
        }
        UrsTextField(
            value = form.firstThreshold,
            onValueChange = viewModel::setFirstThreshold,
            label = stringResource(R.string.inventory_settings_first_threshold),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        UrsTextField(
            value = form.secondThreshold,
            onValueChange = viewModel::setSecondThreshold,
            label = stringResource(R.string.inventory_settings_second_threshold),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            UrsCheckbox(checked = form.reminderEnabled, onCheckedChange = viewModel::setReminderEnabled)
            Spacer(Modifier.width(Spacing.s))
            UrsText(stringResource(R.string.inventory_settings_reminder_enable), style = UrsTheme.typography.body)
        }

        if (form.reminderEnabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                UrsTextField(
                    value = form.reminderHour,
                    onValueChange = viewModel::setReminderHour,
                    label = stringResource(R.string.inventory_settings_reminder_hour),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                UrsTextField(
                    value = form.reminderMinute,
                    onValueChange = viewModel::setReminderMinute,
                    label = stringResource(R.string.inventory_settings_reminder_minute),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            UrsTextField(
                value = form.reminderThreshold,
                onValueChange = viewModel::setReminderThreshold,
                label = stringResource(R.string.inventory_settings_reminder_threshold),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (form.error != null) {
            UrsText(form.error, color = UrsTheme.colors.onSurfaceMuted, style = UrsTheme.typography.body)
        }

        UrsButton(
            text = stringResource(if (form.submitting) R.string.saving else R.string.save),
            onClick = {
                viewModel.submitSettings(
                    thresholdOrderError = thresholdOrderError,
                    reminderFieldsError = reminderFieldsError,
                    saveError = saveError,
                    reminderTitle = reminderTitle,
                    reminderBody = reminderBody,
                )
            },
            enabled = !form.submitting,
            modifier = Modifier.fillMaxWidth(),
        )
        // The tile grid has no inline delete button any more (mcfx-urs/urs-android#100) — this is now the only way to remove a tracked product.
        UrsOutlinedButton(
            text = stringResource(R.string.inventory_delete),
            onClick = viewModel::deleteSettingsProduct,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ShoppingListFeedbackBar(feedback: ShoppingListFeedback, onUndo: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(feedback) {
        delay(ShoppingListFeedbackTimeoutMillis)
        onDismiss()
    }
    val message = when (feedback) {
        is ShoppingListFeedback.Added ->
            stringResource(R.string.inventory_shopping_list_added, feedback.productName, feedback.listName)
        is ShoppingListFeedback.AlreadyOnList ->
            stringResource(R.string.inventory_shopping_list_already, feedback.productName, feedback.listName)
    }
    UrsConfirmBar(message = message) {
        if (feedback is ShoppingListFeedback.Added) {
            UrsText(
                stringResource(R.string.undo),
                style = UrsTheme.typography.body,
                color = UrsTheme.colors.accent,
                modifier = Modifier.clickable(onClick = onUndo).padding(Spacing.s),
            )
        }
    }
}

@Composable
private fun ShoppingListPicker(form: ProductSettingsFormState, lists: List<ListEntity>, viewModel: ProductsViewModel) {
    val tile = form.product ?: return
    BackHandler(onBack = viewModel::closeListPicker)

    Column(
        modifier = Modifier.padding(horizontal = Spacing.xl).padding(bottom = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UrsText(
                stringResource(R.string.inventory_shopping_list_picker_title, tile.name),
                style = UrsTheme.typography.screenTitle,
                modifier = Modifier.weight(1f),
            )
            UrsIconButton(
                onClick = viewModel::closeListPicker,
                contentDescription = stringResource(R.string.close),
                imageVector = Icons.Filled.Close,
            )
        }

        if (lists.isEmpty()) {
            UrsText(
                stringResource(R.string.shoppinglist_lists_empty),
                style = UrsTheme.typography.body,
                color = UrsTheme.colors.onSurfaceMuted,
            )
        } else {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                lists.forEach { list ->
                    ShoppingListPickerRow(list = list, onClick = { viewModel.addToShoppingList(list) })
                }
            }
        }
    }
}

@Composable
private fun ShoppingListPickerRow(list: ListEntity, onClick: () -> Unit) {
    val iconRes = IconCatalog.drawableFor(list.iconId)
    UrsCard(
        radius = Radius.row,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                if (iconRes != null) {
                    UrsIcon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = UrsTheme.colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            UrsText(list.name, style = UrsTheme.typography.body)
        }
    }
}
