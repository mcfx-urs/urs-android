package ch.mcfx.urs.imagegen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Settings → Image generator: the personal OpenAI API key and the generator defaults. */
class ImageGenSettingsViewModel(
    private val settings: ImageGenSettingsStore,
    private val client: OpenAiImageClient,
) : ViewModel() {

    val hasApiKey: StateFlow<Boolean> = settings.hasApiKey
    val defaults: StateFlow<ImageGenDefaults> = settings.defaults

    private val _keyInput = MutableStateFlow("")
    val keyInput: StateFlow<String> = _keyInput.asStateFlow()

    private val _models = MutableStateFlow<List<String>>(emptyList())
    val models: StateFlow<List<String>> = _models.asStateFlow()

    private val _modelsFailed = MutableStateFlow(false)
    val modelsFailed: StateFlow<Boolean> = _modelsFailed.asStateFlow()

    init {
        loadModels()
    }

    fun setKeyInput(value: String) {
        _keyInput.value = value
    }

    fun saveKey() {
        val key = _keyInput.value.trim()
        if (key.isEmpty()) return
        settings.setApiKey(key)
        _keyInput.value = ""
        loadModels()
    }

    fun removeKey() {
        settings.clearApiKey()
        _models.value = emptyList()
        _modelsFailed.value = false
    }

    fun setModel(value: String) = settings.setDefaults(defaults.value.copy(model = value))

    fun setSize(value: String) = settings.setDefaults(defaults.value.copy(size = value))

    fun setQuality(value: String) = settings.setDefaults(defaults.value.copy(quality = value))

    fun setBackground(value: String) = settings.setDefaults(defaults.value.copy(background = value))

    private fun loadModels() {
        val key = settings.apiKey() ?: return
        viewModelScope.launch {
            _modelsFailed.value = false
            try {
                _models.value = client.listImageModels(key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _modelsFailed.value = true
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                ImageGenSettingsViewModel(app.container.imageGenSettingsStore, app.container.openAiImageClient)
            }
        }
    }
}
