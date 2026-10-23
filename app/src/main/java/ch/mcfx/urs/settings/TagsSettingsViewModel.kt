package ch.mcfx.urs.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import ch.mcfx.urs.data.TagDomain
import ch.mcfx.urs.data.TagRepository
import ch.mcfx.urs.data.alphabeticSortKey
import ch.mcfx.urs.data.remote.TagDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

/** The tag being edited in Settings → Tags; [name] and [color] are the unsaved inputs. */
data class TagEditorState(
    val tag: TagDto,
    val name: String,
    val color: String,
    val colorPickerOpen: Boolean = false,
    val confirmingDelete: Boolean = false,
    val saving: Boolean = false,
    val error: TagEditorError? = null,
)

enum class TagEditorError { NAME_TAKEN, FAILED }

/**
 * Settings → Tags screen (mcfx-urs/urs-android#103, #135) — lists the
 * caller's tags of one feature pool at a time (mcfx-urs/urs-backend#26) and
 * lets any one be recolored, renamed or deleted.
 */
class TagsSettingsViewModel(private val tagRepository: TagRepository) : ViewModel() {

    init {
        // Same "warm the cache on screen entry" trigger already used by
        // ProductManagementViewModel — without it, this screen would only
        // ever show whatever another screen happened to have cached already.
        viewModelScope.launch { tagRepository.refreshFromBackend() }
    }

    private val _selectedDomain = MutableStateFlow(TagDomain.NOTE)
    val selectedDomain: StateFlow<TagDomain> = _selectedDomain.asStateFlow()

    fun selectDomain(domain: TagDomain) {
        _selectedDomain.value = domain
    }

    val tags: StateFlow<List<TagDto>> = combine(tagRepository.tags, _selectedDomain) { tags, domain ->
        tags.filter { it.domain == domain.wire }.sortedBy { it.name.alphabeticSortKey() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _editor = MutableStateFlow<TagEditorState?>(null)
    val editor: StateFlow<TagEditorState?> = _editor.asStateFlow()

    fun openEditor(tag: TagDto) {
        _editor.value = TagEditorState(tag = tag, name = tag.name, color = tag.color)
    }

    fun closeEditor() {
        _editor.value = null
    }

    fun setName(value: String) = _editor.update { it?.copy(name = value, error = null) }

    fun openColorPicker() = _editor.update { it?.copy(colorPickerOpen = true) }

    fun closeColorPicker() = _editor.update { it?.copy(colorPickerOpen = false) }

    fun setColor(color: String) = _editor.update { it?.copy(color = color, colorPickerOpen = false) }

    fun requestDelete() = _editor.update { it?.copy(confirmingDelete = true) }

    fun cancelDelete() = _editor.update { it?.copy(confirmingDelete = false) }

    fun save() {
        val editor = _editor.value ?: return
        val newName = editor.name.trim()
        if (newName.isEmpty() || editor.saving) return
        _editor.update { it?.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                tagRepository.updateTag(
                    domain = _selectedDomain.value,
                    name = editor.tag.name,
                    newName = newName.takeIf { it != editor.tag.name },
                    color = editor.color.takeIf { it != editor.tag.color },
                )
                _editor.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = if (e is HttpException && e.code() == 409) TagEditorError.NAME_TAKEN else TagEditorError.FAILED
                _editor.update { it?.copy(saving = false, error = error) }
            }
        }
    }

    fun confirmDelete() {
        val editor = _editor.value ?: return
        if (editor.saving) return
        _editor.update { it?.copy(saving = true, error = null) }
        viewModelScope.launch {
            try {
                tagRepository.deleteTag(_selectedDomain.value, editor.tag.name)
                _editor.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _editor.update { it?.copy(saving = false, confirmingDelete = false, error = TagEditorError.FAILED) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                TagsSettingsViewModel(app.container.tagRepository)
            }
        }
    }
}
