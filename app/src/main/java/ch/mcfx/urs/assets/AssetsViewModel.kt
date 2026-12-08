package ch.mcfx.urs.assets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.AssetCategory
import ch.mcfx.urs.data.AssetItemFields
import ch.mcfx.urs.data.AssetRepository
import ch.mcfx.urs.data.local.AssetCommentEntity
import ch.mcfx.urs.data.local.AssetItemEntity
import ch.mcfx.urs.data.local.AssetSetEntity
import ch.mcfx.urs.data.local.assetSetStatus
import ch.mcfx.urs.data.local.priceValue
import ch.mcfx.urs.data.local.publicId
import ch.mcfx.urs.data.local.title
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One row group of the list: a set with its visible items, or an item without a set. */
sealed interface AssetListEntry {
    val sortKey: String

    data class SetGroup(val set: AssetSetEntity, val items: List<AssetItemEntity>, val status: String) : AssetListEntry {
        override val sortKey: String get() = set.name
    }

    data class Loose(val item: AssetItemEntity) : AssetListEntry {
        override val sortKey: String get() = item.title
    }
}

data class AssetsListState(
    val loading: Boolean = true,
    val entries: List<AssetListEntry> = emptyList(),
    val visibleCount: Int = 0,
    val total: Double = 0.0,
    val withoutPrice: Int = 0,
    val filtering: Boolean = false,
)

/** The set picker's choice: no set, an existing set (by publicId) or a new set created on save. */
sealed interface SetChoice {
    data object None : SetChoice
    data class Existing(val setId: String) : SetChoice
    data object New : SetChoice
}

data class AssetItemFormState(
    // Null = creating a new item; set = editing this local row.
    val editingItemId: Long? = null,
    val setChoice: SetChoice = SetChoice.None,
    val newSetName: String = "",
    val brand: String = "",
    val model: String = "",
    val description: String = "",
    val price: String = "",
    val purchaseDate: String = LocalDate.now().toString(),
    val dealer: String = "",
    val category: AssetCategory? = null,
    val location: String = "",
    val status: String = AssetItemEntity.STATUS_ACTIVE,
    val tags: List<String> = emptyList(),
    val tagInput: String = "",
    val submitting: Boolean = false,
    val submitFailed: Boolean = false,
) {
    val isEditing: Boolean get() = editingItemId != null

    val isValid: Boolean
        get() = (model.isNotBlank() || description.isNotBlank()) &&
            category != null &&
            (price.isBlank() || (price.replace(',', '.').toDoubleOrNull()?.let { it >= 0 } == true)) &&
            (setChoice != SetChoice.New || newSetName.isNotBlank())
}

data class NewCommentInput(val text: String = "", val date: String = LocalDate.now().toString()) {
    val isValid: Boolean get() = text.isNotBlank()
}

private val titleOrder: Comparator<String> = String.CASE_INSENSITIVE_ORDER

/** Distinct non-blank values, most frequent first, that contain [input] but are not equal to it. */
fun suggestionsFor(values: List<String>, input: String, limit: Int = 5): List<String> {
    val needle = input.trim()
    if (needle.isEmpty()) return emptyList()
    return values.map { it.trim() }.filter { it.isNotEmpty() }
        .groupingBy { it }.eachCount().entries
        .filter { it.key.contains(needle, ignoreCase = true) && !it.key.equals(needle, ignoreCase = true) }
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy(titleOrder) { it.key })
        .take(limit)
        .map { it.key }
}

/**
 * Assets as items with optional sets (mcfx-urs/urs-android#141): the list
 * with its filters, and the item form with its comments.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AssetsViewModel(private val repository: AssetRepository) : ViewModel() {

    // Null = no filter.
    private val _categoryFilter = MutableStateFlow<AssetCategory?>(null)
    val categoryFilter: StateFlow<AssetCategory?> = _categoryFilter.asStateFlow()

    private val _statusFilter = MutableStateFlow<String?>(null)
    val statusFilter: StateFlow<String?> = _statusFilter.asStateFlow()

    val items: StateFlow<List<AssetItemEntity>> =
        repository.observeItems().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sets: StateFlow<List<AssetSetEntity>> =
        repository.observeSets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val loaded = MutableStateFlow(false)

    val listState: StateFlow<AssetsListState> =
        combine(repository.observeItems(), repository.observeSets(), _categoryFilter, _statusFilter) { items, sets, category, status ->
            buildListState(items, sets, category, status)
        }.combine(loaded) { state, isLoaded -> state.copy(loading = !isLoaded && state.entries.isEmpty()) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, AssetsListState())

    private val _formState = MutableStateFlow(AssetItemFormState())
    val formState: StateFlow<AssetItemFormState> = _formState.asStateFlow()

    private val _formReady = MutableStateFlow(false)
    val formReady: StateFlow<Boolean> = _formReady.asStateFlow()

    private val _formDone = MutableStateFlow(false)
    val formDone: StateFlow<Boolean> = _formDone.asStateFlow()

    // The publicId of the item being edited, for its comments.
    private val editingPublicId = MutableStateFlow<String?>(null)

    val comments: StateFlow<List<AssetCommentEntity>> = editingPublicId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeComments(AssetCommentEntity.KIND_ITEM, id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _newComment = MutableStateFlow(NewCommentInput())
    val newComment: StateFlow<NewCommentInput> = _newComment.asStateFlow()

    private val _actionSheetItem = MutableStateFlow<AssetItemEntity?>(null)
    val actionSheetItem: StateFlow<AssetItemEntity?> = _actionSheetItem.asStateFlow()

    private val _pendingDeleteItem = MutableStateFlow<AssetItemEntity?>(null)
    val pendingDeleteItem: StateFlow<AssetItemEntity?> = _pendingDeleteItem.asStateFlow()

    val brandSuggestions: StateFlow<List<String>> = combine(items, _formState.map { it.brand }) { all, input ->
        suggestionsFor(all.map { it.brand }, input)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dealerSuggestions: StateFlow<List<String>> = combine(items, _formState.map { it.dealer }) { all, input ->
        suggestionsFor(all.map { it.dealer }, input)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun load() {
        viewModelScope.launch {
            repository.refreshFromBackend()
            loaded.value = true
        }
    }

    fun setCategoryFilter(value: AssetCategory?) {
        _categoryFilter.value = value
    }

    fun setStatusFilter(value: String?) {
        _statusFilter.value = value
    }

    /** Opens the form for a new item, optionally in [setId] or copied from the item [fromItemId]. */
    fun openNew(setId: String?, fromItemId: Long?) {
        viewModelScope.launch {
            val template = fromItemId?.let { repository.getItem(it) }
            _formState.value = if (template != null) {
                template.toForm().copy(editingItemId = null, status = AssetItemEntity.STATUS_ACTIVE)
            } else {
                AssetItemFormState(setChoice = setId?.let { SetChoice.Existing(it) } ?: SetChoice.None)
            }
            editingPublicId.value = null
            _formReady.value = true
        }
    }

    fun openEdit(itemId: Long) {
        viewModelScope.launch {
            val item = repository.getItem(itemId) ?: run {
                _formDone.value = true
                return@launch
            }
            _formState.value = item.toForm()
            editingPublicId.value = item.publicId
            _formReady.value = true
        }
    }

    private fun AssetItemEntity.toForm() = AssetItemFormState(
        editingItemId = id,
        setChoice = setId?.let { SetChoice.Existing(it) } ?: SetChoice.None,
        brand = brand, model = model, description = description, price = price.orEmpty(),
        purchaseDate = purchaseDate.orEmpty(), dealer = dealer, category = category, location = location,
        status = status, tags = tags,
    )

    fun setSetChoice(value: SetChoice) = _formState.update { it.copy(setChoice = value) }
    fun setNewSetName(value: String) = _formState.update { it.copy(newSetName = value) }
    fun setBrand(value: String) = _formState.update { it.copy(brand = value) }
    fun setModel(value: String) = _formState.update { it.copy(model = value) }
    fun setDescription(value: String) = _formState.update { it.copy(description = value) }
    fun setPrice(value: String) = _formState.update { it.copy(price = value) }
    fun setPurchaseDate(value: String) = _formState.update { it.copy(purchaseDate = value) }
    fun setDealer(value: String) = _formState.update { it.copy(dealer = value) }
    fun setCategory(value: AssetCategory) = _formState.update { it.copy(category = value) }
    fun setLocation(value: String) = _formState.update { it.copy(location = value) }
    fun setStatus(value: String) = _formState.update { it.copy(status = value) }

    fun setTagInput(value: String) = _formState.update { it.copy(tagInput = value) }
    fun addTag(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        _formState.update { if (trimmed in it.tags) it.copy(tagInput = "") else it.copy(tags = it.tags + trimmed, tagInput = "") }
    }
    fun removeTag(name: String) = _formState.update { it.copy(tags = it.tags - name) }

    fun submit() {
        val form = _formState.value
        val category = form.category ?: return
        if (!form.isValid || form.submitting) return
        viewModelScope.launch {
            _formState.update { it.copy(submitting = true, submitFailed = false) }
            try {
                val setId = when (val choice = form.setChoice) {
                    SetChoice.None -> null
                    is SetChoice.Existing -> choice.setId
                    SetChoice.New -> repository.createSet(form.newSetName.trim(), "")
                }
                // A tag typed but not yet confirmed is kept too.
                val pendingTag = form.tagInput.trim()
                val tags = if (pendingTag.isNotEmpty() && pendingTag !in form.tags) form.tags + pendingTag else form.tags
                val fields = AssetItemFields(
                    setId = setId, brand = form.brand.trim(), model = form.model.trim(), description = form.description.trim(),
                    price = form.price.trim().replace(',', '.'), purchaseDate = form.purchaseDate, dealer = form.dealer.trim(),
                    category = category, location = form.location.trim(), status = form.status, tags = tags,
                )
                val editingId = form.editingItemId
                if (editingId != null) repository.updateItem(editingId, fields) else repository.createItem(fields)
                _formDone.value = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _formState.update { it.copy(submitting = false, submitFailed = true) }
            }
        }
    }

    fun setNewCommentText(value: String) = _newComment.update { it.copy(text = value) }
    fun setNewCommentDate(value: String) = _newComment.update { it.copy(date = value) }

    fun addComment() {
        val parentId = editingPublicId.value ?: return
        val input = _newComment.value
        if (!input.isValid) return
        viewModelScope.launch {
            repository.addComment(AssetCommentEntity.KIND_ITEM, parentId, input.text.trim(), input.date)
            _newComment.value = NewCommentInput()
        }
    }

    fun deleteComment(comment: AssetCommentEntity) {
        viewModelScope.launch { repository.deleteComment(comment.id) }
    }

    fun openActionSheet(item: AssetItemEntity) {
        _actionSheetItem.value = item
    }

    fun closeActionSheet() {
        _actionSheetItem.value = null
    }

    fun requestDelete() {
        val item = _actionSheetItem.value ?: return
        _actionSheetItem.value = null
        _pendingDeleteItem.value = item
    }

    fun cancelDelete() {
        _pendingDeleteItem.value = null
    }

    fun confirmDelete() {
        val item = _pendingDeleteItem.value ?: return
        _pendingDeleteItem.value = null
        viewModelScope.launch { repository.deleteItem(item.id) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                AssetsViewModel(app.container.assetRepository)
            }
        }
    }
}

/**
 * Groups the items by set; sets and items without a set are sorted together by
 * title. Filters act on items; a set without visible items is shown only while
 * no filter is active. A set's status is computed from all its items.
 */
internal fun buildListState(
    items: List<AssetItemEntity>,
    sets: List<AssetSetEntity>,
    category: AssetCategory?,
    status: String?,
): AssetsListState {
    val filtering = category != null || status != null
    val visible = items.filter { (category == null || it.category == category) && (status == null || it.status == status) }
    val setIds = sets.map { it.publicId }.toSet()
    val bySet = visible.filter { it.setId in setIds }.groupBy { it.setId }
    val allBySet = items.groupBy { it.setId }
    val entries = buildList {
        sets.forEach { set ->
            val setItems = bySet[set.publicId].orEmpty().sortedWith(compareBy(titleOrder) { it.title })
            if (setItems.isNotEmpty() || !filtering) {
                add(AssetListEntry.SetGroup(set, setItems, assetSetStatus(allBySet[set.publicId].orEmpty())))
            }
        }
        visible.filter { it.setId == null || it.setId !in setIds }.forEach { add(AssetListEntry.Loose(it)) }
    }.sortedWith(compareBy(titleOrder) { it.sortKey })
    return AssetsListState(
        loading = false,
        entries = entries,
        visibleCount = visible.size,
        total = visible.sumOf { it.priceValue },
        withoutPrice = visible.count { it.price == null },
        filtering = filtering,
    )
}
