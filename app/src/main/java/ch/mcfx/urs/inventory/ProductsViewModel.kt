package ch.mcfx.urs.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.BarcodeLookup
import ch.mcfx.urs.data.CatalogRepository
import ch.mcfx.urs.data.remote.BarcodeSuggestionDto
import ch.mcfx.urs.ui.components.CloneDraftController
import ch.mcfx.urs.data.InventoryRepository
import ch.mcfx.urs.data.ShoppingListRepository
import ch.mcfx.urs.data.alphabeticSortKey
import ch.mcfx.urs.data.local.CatalogCategoryEntity
import ch.mcfx.urs.data.local.CatalogProductEntity
import ch.mcfx.urs.data.local.InventoryProductEntity
import ch.mcfx.urs.data.local.ListEntity
import ch.mcfx.urs.data.local.publicId
import ch.mcfx.urs.data.remote.CatalogImageDto
import ch.mcfx.urs.notifications.NotificationChannels
import ch.mcfx.urs.notifications.ReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One tracked product tile — [InventoryProductEntity] joined with the catalog product it links to. */
data class InventoryProductTile(
    val product: InventoryProductEntity,
    val name: String,
    val categoryName: String,
    val catalogImageId: Int?,
)

/** One category's tracked products, already sorted — same shape as Shopping List's `ShoppingListCategoryGroup`. */
data class InventoryCategoryGroup(val categoryName: String, val products: List<InventoryProductTile>)

sealed interface ProductsUiState {
    data object Loading : ProductsUiState
    data class Data(val groups: List<InventoryCategoryGroup>) : ProductsUiState
}

data class AddProductFormState(
    val submitting: Boolean = false,
    val submitFailed: Boolean = false,
    // Set once a barcode scan resolved (locally, via Open Food Facts, or
    // neither) — stored on the product created from this form either way
    // (mcfx-urs/urs-android#91). Null = this form wasn't opened via a scan.
    val scannedBarcode: String? = null,
    val scanning: Boolean = false,
    // Set when a scan resolves to neither a local/backend catalog match nor
    // an Open Food Facts result — otherwise the form gives no indication a
    // scan happened at all (mcfx-urs/urs-android#101, same bug as Shopping
    // List's own quick-create form).
    val barcodeNotFound: Boolean = false,
    // Open Food Facts hint (via the backend) for the scanned barcode, if any.
    val barcodeSuggestion: BarcodeSuggestionDto? = null,
    // Explicit category pick for the product about to be created
    // (mcfx-urs/urs-android#115) — null creates it uncategorized, same as
    // before this field existed.
    val categoryId: String? = null,
)

// Long-press popup state: quantity + the two warning-color thresholds +
// an optional daily low-stock reminder, all for one specific product.
data class ProductSettingsFormState(
    val product: InventoryProductTile? = null,
    val quantity: String = "",
    val firstThreshold: String = "",
    val secondThreshold: String = "",
    val reminderEnabled: Boolean = false,
    val reminderHour: String = "",
    val reminderMinute: String = "",
    val reminderThreshold: String = "",
    val error: String? = null,
    val submitting: Boolean = false,
    // The sheet shows the shopping-list picker instead of the settings
    // fields while true; the fields above keep their unsaved values.
    val listPickerOpen: Boolean = false,
    val listFeedback: ShoppingListFeedback? = null,
)

/** Result of adding the sheet's product to a shopping list, shown below the quantity buttons. */
sealed interface ShoppingListFeedback {
    val productName: String
    val listName: String

    data class Added(override val productName: String, override val listName: String, val itemLocalId: Long) : ShoppingListFeedback
    data class AlreadyOnList(override val productName: String, override val listName: String) : ShoppingListFeedback
}

class ProductsViewModel(
    private val inventoryRepository: InventoryRepository,
    private val catalogRepository: CatalogRepository,
    private val shoppingListRepository: ShoppingListRepository,
    private val inventoryId: String,
    private val inventoryName: String,
    private val reminderScheduler: ReminderScheduler,
    private val uncategorizedLabel: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProductsUiState>(ProductsUiState.Loading)
    val uiState: StateFlow<ProductsUiState> = _uiState.asStateFlow()

    private val _formState = MutableStateFlow(AddProductFormState())
    val formState: StateFlow<AddProductFormState> = _formState.asStateFlow()

    private val _showForm = MutableStateFlow(false)
    val showForm: StateFlow<Boolean> = _showForm.asStateFlow()

    // Deliberately independent of _formState (see AddProductViewModel's own
    // query/results split, the same shape this mirrors) — the search itself
    // writes to _results, so collecting it as part of the same state this
    // search loop keys off of would re-trigger the search on every one of
    // its own results, an easy but real feedback-loop bug.
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<List<CatalogProductEntity>>(emptyList())
    val results: StateFlow<List<CatalogProductEntity>> = _results.asStateFlow()

    private val _settingsForm = MutableStateFlow(ProductSettingsFormState())
    val settingsForm: StateFlow<ProductSettingsFormState> = _settingsForm.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    // Image-suggestion step (mcfx-urs/urs-android#91 point 4) — same shape
    // as AddProductViewModel's own: only entered from createAndTrackProduct()
    // when the product came from a barcode scan (formState.scannedBarcode
    // != null); a plain manual quick-create skips straight to
    // performCreateAndTrack as before.
    private val _imageSuggestionsOpen = MutableStateFlow(false)
    val imageSuggestionsOpen: StateFlow<Boolean> = _imageSuggestionsOpen.asStateFlow()

    suspend fun searchImages(query: String, offset: Int) = catalogRepository.searchImages(query, offset)

    // Turns a scanned, unknown barcode into a clone of an existing product.
    val cloneDraft = CloneDraftController(viewModelScope, catalogRepository)

    fun openCloneSheet() {
        val form = _formState.value
        val barcode = form.scannedBarcode ?: return
        cloneDraft.open(barcode, form.barcodeSuggestion)
    }

    fun submitClone() {
        cloneDraft.submit { clone ->
            inventoryRepository.createProduct(inventoryId = inventoryId, catalogProductId = clone.id, quantity = 0)
            _showForm.value = false
        }
    }

    // Category picker offered alongside the "type/scan a new product" form
    // (mcfx-urs/urs-android#115) — same catalog-wide list Product
    // Management's own picker uses.
    val categories: StateFlow<List<CatalogCategoryEntity>> = catalogRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shoppingLists: StateFlow<List<ListEntity>> = shoppingListRepository.observeLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var pendingCreateName: String? = null
    private var pendingCreateCategoryId: String? = null

    init {
        viewModelScope.launch {
            combine(inventoryRepository.observeProducts(inventoryId), catalogRepository.observeAll()) { products, catalogProducts ->
                val catalogById = catalogProducts.associateBy { it.id }
                val tiles = products.mapNotNull { product ->
                    val catalog = catalogById[product.catalogProductId] ?: return@mapNotNull null
                    InventoryProductTile(
                        product = product,
                        name = catalog.name,
                        categoryName = catalog.categoryName,
                        catalogImageId = catalog.catalogImageId,
                    )
                }
                tiles
                    .groupBy { it.categoryName.ifBlank { uncategorizedLabel } }
                    .entries
                    .sortedBy { it.key.alphabeticSortKey() }
                    .map { (categoryName, groupTiles) ->
                        InventoryCategoryGroup(
                            categoryName = categoryName,
                            products = groupTiles.sortedBy { it.name.alphabeticSortKey() },
                        )
                    }
            }.collect { _uiState.value = ProductsUiState.Data(it) }
        }
        // collectLatest (not flatMapLatest) — same reasoning as
        // AddProductViewModel's own search collector.
        viewModelScope.launch {
            _query.collectLatest { q ->
                if (q.isBlank()) {
                    _results.value = emptyList()
                    return@collectLatest
                }
                catalogRepository.search(q).collect { _results.value = it }
            }
        }
        load()
    }

    fun load() {
        viewModelScope.launch { inventoryRepository.refreshFromBackend() }
        viewModelScope.launch { catalogRepository.refreshFromBackend() }
    }

    fun openForm() {
        _formState.value = AddProductFormState()
        _query.value = ""
        _results.value = emptyList()
        _imageSuggestionsOpen.value = false
        pendingCreateName = null
        pendingCreateCategoryId = null
        _showForm.value = true
    }

    fun closeForm() {
        _showForm.value = false
    }

    fun setQuery(value: String) {
        _query.value = value
        _formState.update { it.copy(barcodeNotFound = false) }
    }

    fun setCategory(categoryId: String?) {
        _formState.update { it.copy(categoryId = categoryId) }
    }

    /** Track an existing catalog product in this inventory — see [InventoryRepository.createProduct]'s dedup doc comment. */
    fun trackExistingProduct(product: CatalogProductEntity) {
        viewModelScope.launch {
            inventoryRepository.createProduct(inventoryId = inventoryId, catalogProductId = product.id, quantity = 0)
            _showForm.value = false
        }
    }

    /**
     * "Type a new product name" path — creates a genuinely new shared
     * catalog product first (direct, synchronous REST call, see
     * [CatalogRepository.createProduct]'s doc comment), then tracks it in
     * this inventory. Attaches [AddProductFormState.scannedBarcode] when the
     * form was opened via a barcode scan (mcfx-urs/urs-android#91). A
     * scanned barcode with no catalog match routes through the
     * image-suggestion step first (point 4 of that same issue) instead of
     * creating right away.
     */
    fun createAndTrackProduct() {
        val form = _formState.value
        val name = _query.value.trim()
        if (name.isBlank() || form.submitting) return

        if (form.scannedBarcode != null) {
            pendingCreateName = name
            pendingCreateCategoryId = form.categoryId
            _imageSuggestionsOpen.value = true
            return
        }
        performCreateAndTrack(name, categoryId = form.categoryId, barcode = null, imageId = null)
    }

    /** Image-suggestion sheet's outcome — `imageId` null on "Skip", the picked [CatalogImageDto.id] otherwise. */
    fun confirmCreateAndTrackWithImage(imageId: String?) {
        val name = pendingCreateName ?: return
        val categoryId = pendingCreateCategoryId
        _imageSuggestionsOpen.value = false
        pendingCreateName = null
        pendingCreateCategoryId = null
        performCreateAndTrack(name, categoryId = categoryId, barcode = _formState.value.scannedBarcode, imageId = imageId)
    }

    /** Closes the image-suggestion sheet without creating anything — e.g. a back-press/scrim dismiss. */
    fun cancelImageSuggestions() {
        _imageSuggestionsOpen.value = false
        pendingCreateName = null
        pendingCreateCategoryId = null
    }

    private fun performCreateAndTrack(name: String, categoryId: String?, barcode: String?, imageId: String?) {
        viewModelScope.launch {
            _formState.update { it.copy(submitting = true, submitFailed = false) }
            try {
                val catalogProduct = catalogRepository.createProduct(name = name, catalogCategoryId = categoryId, barcode = barcode)
                if (imageId != null) {
                    catalogRepository.updateProduct(catalogProduct.id, catalogProduct.name, catalogProduct.catalogCategoryId, imageId)
                }
                inventoryRepository.createProduct(inventoryId = inventoryId, catalogProductId = catalogProduct.id, quantity = 0)
                _showForm.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _formState.update { it.copy(submitting = false, submitFailed = true) }
            }
        }
    }

    /**
     * Barcode scan result (mcfx-urs/urs-android#91): a local/backend catalog
     * match tracks immediately, same outcome as picking a text-search
     * result. No match queries Open Food Facts to prefill the "type a new
     * name" query field; no match there either just leaves the form open
     * for fully-manual entry — [AddProductFormState.scannedBarcode] is set
     * regardless, so the eventual new product still gets the barcode
     * attached.
     */
    fun onBarcodeScanned(barcode: String) {
        _formState.update { it.copy(scanning = true, barcodeNotFound = false) }
        viewModelScope.launch {
            val result = try {
                catalogRepository.lookupByBarcode(barcode)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                BarcodeLookup.Failed
            }
            if (result is BarcodeLookup.Found) {
                _formState.update { it.copy(scanning = false) }
                trackExistingProduct(result.product)
                return@launch
            }
            val suggestion = (result as? BarcodeLookup.Unknown)?.suggestion
            if (suggestion != null) {
                _query.value = suggestion.name
            }
            _formState.update {
                it.copy(
                    scanning = false,
                    scannedBarcode = barcode,
                    barcodeNotFound = suggestion == null,
                    barcodeSuggestion = suggestion,
                )
            }
        }
    }

    private fun persistQuantity(serverId: String, newQuantity: Int?) {
        viewModelScope.launch {
            try {
                inventoryRepository.updateProductQuantity(productId = serverId, newQuantity = newQuantity)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort: the row/sheet simply keeps showing the last-known quantity if this failed server-side.
            }
        }
    }

    // Quick-adjust buttons in the settings sheet (±1 for a single unit, ±7
    // for weekly-batch products, e.g. medication prepared once a week) — the
    // tile grid has no inline stepper of its own any more, this is the only
    // way to adjust quantity by a fixed step. Acts on (and updates) the
    // sheet's own quantity field rather than the tile's live value, so it
    // composes with a not-yet-submitted manual edit to that same field
    // instead of discarding it.
    fun adjustSettingsQuantity(delta: Int) {
        val form = _settingsForm.value
        val serverId = form.product?.product?.serverId ?: return
        val newQuantity = ((form.quantity.toIntOrNull() ?: 0) + delta).coerceAtLeast(0)
        _settingsForm.update { it.copy(quantity = newQuantity.toString(), error = null) }
        persistQuantity(serverId, newQuantity)
    }

    fun deleteProduct(tile: InventoryProductTile) {
        // Same "nothing to delete server-side yet" guard as elsewhere.
        val serverId = tile.product.serverId ?: return
        viewModelScope.launch {
            try {
                inventoryRepository.deleteProduct(serverId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort: the tile grid simply keeps showing the product if the delete failed server-side.
            }
        }
    }

    /** Delete action inside the settings sheet — the tile grid has no inline delete button any more. */
    fun deleteSettingsProduct() {
        val tile = _settingsForm.value.product ?: return
        deleteProduct(tile)
        _showSettings.value = false
    }

    // Long-press popup: quantity + thresholds + reminder, all for one
    // product. Prefilled from whatever's already persisted on the backend —
    // reminderEnabled is derived from those fields being non-empty rather
    // than tracked separately, so a fresh load() always reflects reality.
    fun openSettings(tile: InventoryProductTile) {
        val product = tile.product
        _settingsForm.value = ProductSettingsFormState(
            product = tile,
            quantity = product.quantity?.toString().orEmpty(),
            firstThreshold = product.firstThreshold?.toString().orEmpty(),
            secondThreshold = product.secondThreshold?.toString().orEmpty(),
            reminderEnabled = product.reminderHour != null && product.reminderMinute != null && product.reminderThreshold != null,
            reminderHour = product.reminderHour?.toString().orEmpty(),
            reminderMinute = product.reminderMinute?.toString().orEmpty(),
            reminderThreshold = product.reminderThreshold?.toString().orEmpty(),
        )
        _showSettings.value = true
    }

    fun closeSettings() {
        _showSettings.value = false
    }

    fun openListPicker() = _settingsForm.update { it.copy(listPickerOpen = true, listFeedback = null) }

    fun closeListPicker() = _settingsForm.update { it.copy(listPickerOpen = false) }

    /** Adds the sheet's product to [list] unless it is already on it, then returns to the settings view. */
    fun addToShoppingList(list: ListEntity) {
        val tile = _settingsForm.value.product ?: return
        _settingsForm.update { it.copy(listPickerOpen = false) }
        viewModelScope.launch {
            val listId = list.publicId
            val catalogProductId = tile.product.catalogProductId
            val feedback = if (shoppingListRepository.isProductOnList(listId, catalogProductId)) {
                ShoppingListFeedback.AlreadyOnList(tile.name, list.name)
            } else {
                val localId = shoppingListRepository.addExistingProduct(listId, catalogProductId, note = null)
                ShoppingListFeedback.Added(tile.name, list.name, localId)
            }
            _settingsForm.update { if (it.product?.product?.id == tile.product.id) it.copy(listFeedback = feedback) else it }
        }
    }

    fun undoShoppingListAdd() {
        val added = _settingsForm.value.listFeedback as? ShoppingListFeedback.Added ?: return
        _settingsForm.update { it.copy(listFeedback = null) }
        viewModelScope.launch { shoppingListRepository.deleteItem(added.itemLocalId) }
    }

    fun dismissShoppingListFeedback() = _settingsForm.update { it.copy(listFeedback = null) }

    fun setSettingsQuantity(value: String) =
        _settingsForm.update { it.copy(quantity = value.filter(Char::isDigit), error = null) }

    fun setFirstThreshold(value: String) =
        _settingsForm.update { it.copy(firstThreshold = value.filter(Char::isDigit), error = null) }

    fun setSecondThreshold(value: String) =
        _settingsForm.update { it.copy(secondThreshold = value.filter(Char::isDigit), error = null) }

    fun setReminderEnabled(value: Boolean) = _settingsForm.update { it.copy(reminderEnabled = value, error = null) }

    fun setReminderHour(value: String) =
        _settingsForm.update { it.copy(reminderHour = value.filter(Char::isDigit).take(2), error = null) }

    fun setReminderMinute(value: String) =
        _settingsForm.update { it.copy(reminderMinute = value.filter(Char::isDigit).take(2), error = null) }

    fun setReminderThreshold(value: String) =
        _settingsForm.update { it.copy(reminderThreshold = value.filter(Char::isDigit), error = null) }

    fun submitSettings(
        thresholdOrderError: String,
        reminderFieldsError: String,
        saveError: String,
        reminderTitle: String,
        reminderBody: String,
    ) {
        val form = _settingsForm.value
        val tile = form.product ?: return
        val serverId = tile.product.serverId ?: return
        if (form.submitting) return

        val first = form.firstThreshold.toIntOrNull()
        val second = form.secondThreshold.toIntOrNull()
        if (first != null && second != null && first <= second) {
            _settingsForm.update { it.copy(error = thresholdOrderError) }
            return
        }

        val hour = form.reminderHour.toIntOrNull()
        val minute = form.reminderMinute.toIntOrNull()
        val reminderThreshold = form.reminderThreshold.toIntOrNull()
        if (form.reminderEnabled &&
            (hour == null || hour !in 0..23 || minute == null || minute !in 0..59 || reminderThreshold == null)
        ) {
            _settingsForm.update { it.copy(error = reminderFieldsError) }
            return
        }

        // Blank means "not tracked" here too — not defaulted to 0, so the
        // popup can also be used to pause tracking a product.
        val newQuantity = form.quantity.toIntOrNull()

        viewModelScope.launch {
            _settingsForm.update { it.copy(submitting = true, error = null) }
            try {
                if (newQuantity != tile.product.quantity) {
                    inventoryRepository.updateProductQuantity(productId = serverId, newQuantity = newQuantity)
                }
                inventoryRepository.updateProductSettings(
                    productId = serverId,
                    firstThreshold = first,
                    secondThreshold = second,
                    reminderThreshold = if (form.reminderEnabled) reminderThreshold else null,
                    reminderHour = if (form.reminderEnabled) hour else null,
                    reminderMinute = if (form.reminderEnabled) minute else null,
                )

                val reminderId = reminderIdFor(serverId)
                if (form.reminderEnabled && hour != null && minute != null && reminderThreshold != null) {
                    reminderScheduler.scheduleDaily(
                        id = reminderId,
                        channelId = NotificationChannels.INVENTORY,
                        hour = hour,
                        minute = minute,
                        title = reminderTitle,
                        body = reminderBody,
                        deepLinkRoute = InventoryRoutes.products(inventoryId, inventoryName),
                        conditionInventoryId = inventoryId,
                        conditionInventoryProductId = serverId,
                        conditionBelowQuantity = reminderThreshold,
                    )
                } else {
                    reminderScheduler.cancel(reminderId)
                }

                _showSettings.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _settingsForm.update { it.copy(submitting = false, error = saveError) }
            }
        }
    }

    companion object {
        // Namespaced away from small hand-picked IDs elsewhere (e.g. the
        // fixed test-notification ID) so a per-product reminder can never
        // collide with an unrelated notification/alarm.
        private const val INVENTORY_REMINDER_ID_BASE = 100_000

        private fun reminderIdFor(productId: String): Int =
            INVENTORY_REMINDER_ID_BASE + (productId.toIntOrNull() ?: productId.hashCode().and(0xFFFF))

        fun factory(
            inventoryId: String,
            inventoryName: String,
            uncategorizedLabel: String,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                ProductsViewModel(
                    app.container.inventoryRepository,
                    app.container.catalogRepository,
                    app.container.shoppingListRepository,
                    inventoryId,
                    inventoryName,
                    app.container.reminderScheduler,
                    uncategorizedLabel,
                )
            }
        }
    }
}
