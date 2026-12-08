package ch.mcfx.urs.assets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.AssetRepository
import ch.mcfx.urs.data.local.AssetCommentEntity
import ch.mcfx.urs.data.local.AssetItemEntity
import ch.mcfx.urs.data.local.AssetSetEntity
import ch.mcfx.urs.data.local.assetSetStatus
import ch.mcfx.urs.data.local.publicId
import ch.mcfx.urs.data.local.title
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssetSetFormState(
    val setId: Long? = null,
    val name: String = "",
    val description: String = "",
    val submitting: Boolean = false,
    val submitFailed: Boolean = false,
) {
    val isValid: Boolean get() = name.isNotBlank()
}

/** The set screen: name and description, its items, its comments, deleting it. */
@OptIn(ExperimentalCoroutinesApi::class)
class AssetSetViewModel(private val repository: AssetRepository) : ViewModel() {

    private val _form = MutableStateFlow(AssetSetFormState())
    val form: StateFlow<AssetSetFormState> = _form.asStateFlow()

    private val publicId = MutableStateFlow<String?>(null)

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done.asStateFlow()

    val items: StateFlow<List<AssetItemEntity>> = combine(repository.observeItems(), publicId) { all, id ->
        all.filter { id != null && it.setId == id }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val status: StateFlow<String> = combine(items, publicId) { list, _ -> assetSetStatus(list) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AssetSetEntity.STATUS_EMPTY)

    val comments: StateFlow<List<AssetCommentEntity>> = publicId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeComments(AssetCommentEntity.KIND_SET, id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _newComment = MutableStateFlow(NewCommentInput())
    val newComment: StateFlow<NewCommentInput> = _newComment.asStateFlow()

    private val _confirmDelete = MutableStateFlow(false)
    val confirmDelete: StateFlow<Boolean> = _confirmDelete.asStateFlow()

    fun open(setId: Long) {
        viewModelScope.launch {
            val set = repository.getSet(setId) ?: run {
                _done.value = true
                return@launch
            }
            _form.value = AssetSetFormState(setId = set.id, name = set.name, description = set.description)
            publicId.value = set.publicId
            _ready.value = true
        }
    }

    /** The set's publicId, for "+ item". */
    fun currentPublicId(): String? = publicId.value

    fun setName(value: String) = _form.update { it.copy(name = value) }
    fun setDescription(value: String) = _form.update { it.copy(description = value) }

    fun submit() {
        val form = _form.value
        val id = form.setId ?: return
        if (!form.isValid || form.submitting) return
        viewModelScope.launch {
            _form.update { it.copy(submitting = true, submitFailed = false) }
            try {
                repository.updateSet(id, form.name.trim(), form.description.trim())
                _done.value = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _form.update { it.copy(submitting = false, submitFailed = true) }
            }
        }
    }

    fun requestDelete() {
        _confirmDelete.value = true
    }

    fun cancelDelete() {
        _confirmDelete.value = false
    }

    fun delete(deleteItems: Boolean) {
        val id = _form.value.setId ?: return
        _confirmDelete.value = false
        viewModelScope.launch {
            repository.deleteSet(id, deleteItems)
            _done.value = true
        }
    }

    fun setNewCommentText(value: String) = _newComment.update { it.copy(text = value) }
    fun setNewCommentDate(value: String) = _newComment.update { it.copy(date = value) }

    fun addComment() {
        val parentId = publicId.value ?: return
        val input = _newComment.value
        if (!input.isValid) return
        viewModelScope.launch {
            repository.addComment(AssetCommentEntity.KIND_SET, parentId, input.text.trim(), input.date)
            _newComment.value = NewCommentInput()
        }
    }

    fun deleteComment(comment: AssetCommentEntity) {
        viewModelScope.launch { repository.deleteComment(comment.id) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                AssetSetViewModel(app.container.assetRepository)
            }
        }
    }
}
