package ch.mcfx.urs.imagegen

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ch.mcfx.urs.UrsApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val PHOTO_DIR = "image-gen-photos"

data class ImageGeneratorFormState(
    val prompt: String = "",
    val model: String = DEFAULT_IMAGE_MODEL,
    val size: String = DEFAULT_IMAGE_SIZE,
    val quality: String = DEFAULT_IMAGE_QUALITY,
    val background: String = DEFAULT_IMAGE_BACKGROUND,
)

/** A reference image as JPEG bytes; [id] keeps list keys stable across removals. */
class ReferenceImage(val id: Long, val jpeg: ByteArray)

/** Why the last generation failed: a rejected key, the API's own message, or nothing specific. */
sealed interface GenerateError {
    data object KeyRejected : GenerateError
    data class Api(val message: String) : GenerateError
    data object Unknown : GenerateError
}

/**
 * Image generator: a free-text prompt, optional reference images, and the
 * model, size, quality and background preselected from the Settings
 * defaults. Calls the OpenAI API directly with the user's own key; nothing
 * is stored server-side.
 */
class ImageGeneratorViewModel(
    private val settings: ImageGenSettingsStore,
    private val client: OpenAiImageClient,
    private val contentResolver: ContentResolver,
    private val cacheDir: File,
) : ViewModel() {

    val hasApiKey: StateFlow<Boolean> = settings.hasApiKey

    private val _form = MutableStateFlow(formFromDefaults())
    val form: StateFlow<ImageGeneratorFormState> = _form.asStateFlow()

    private val _models = MutableStateFlow<List<String>>(emptyList())
    val models: StateFlow<List<String>> = _models.asStateFlow()

    private val _modelsFailed = MutableStateFlow(false)
    val modelsFailed: StateFlow<Boolean> = _modelsFailed.asStateFlow()

    private val _references = MutableStateFlow<List<ReferenceImage>>(emptyList())
    val references: StateFlow<List<ReferenceImage>> = _references.asStateFlow()

    private val _generating = MutableStateFlow(false)
    val generating: StateFlow<Boolean> = _generating.asStateFlow()

    private val _generateError = MutableStateFlow<GenerateError?>(null)
    val generateError: StateFlow<GenerateError?> = _generateError.asStateFlow()

    // Raw PNG bytes of the current result; null before the first generate
    // and after the result is deleted.
    private val _resultPng = MutableStateFlow<ByteArray?>(null)
    val resultPng: StateFlow<ByteArray?> = _resultPng.asStateFlow()

    // Cost in US dollars of the current result, if the model has a known price.
    private val _resultCostUsd = MutableStateFlow<Double?>(null)
    val resultCostUsd: StateFlow<Double?> = _resultCostUsd.asStateFlow()

    // The MediaStore URI (as a string) once the current result has been
    // saved to the device gallery.
    private val _savedUri = MutableStateFlow<String?>(null)
    val savedUri: StateFlow<String?> = _savedUri.asStateFlow()

    private var nextReferenceId = 0L
    private var photoFile: File? = null

    init {
        loadModels()
    }

    /** Called when the screen comes back into view: picks up a key or defaults changed in Settings. */
    fun onResume() {
        if (_models.value.isEmpty()) loadModels()
    }

    fun loadModels() {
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

    fun setPrompt(value: String) = _form.update { it.copy(prompt = value) }

    fun setModel(value: String) = _form.update { it.copy(model = value) }

    fun setSize(value: String) = _form.update { it.copy(size = value) }

    fun setQuality(value: String) = _form.update { it.copy(quality = value) }

    fun setBackground(value: String) = _form.update { it.copy(background = value) }

    fun addReferences(uris: List<Uri>) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                uris.mapNotNull { ReferenceImageLoader.load(contentResolver, it) }
            }
            _references.update { current ->
                (current + loaded.map { ReferenceImage(nextReferenceId++, it) }).take(MAX_REFERENCE_IMAGES)
            }
        }
    }

    fun removeReference(id: Long) = _references.update { list -> list.filterNot { it.id == id } }

    /** A fresh cache file for the camera app to write the photo into. */
    fun newPhotoFile(): File {
        discardPhoto()
        val dir = File(cacheDir, PHOTO_DIR).apply { mkdirs() }
        return File(dir, "reference-${System.currentTimeMillis()}.jpg").also { photoFile = it }
    }

    fun onPhotoTaken(uri: Uri) {
        val file = photoFile ?: return
        viewModelScope.launch {
            val jpeg = withContext(Dispatchers.IO) { ReferenceImageLoader.load(contentResolver, uri) }
            file.delete()
            photoFile = null
            if (jpeg != null) {
                _references.update { (it + ReferenceImage(nextReferenceId++, jpeg)).take(MAX_REFERENCE_IMAGES) }
            }
        }
    }

    fun discardPhoto() {
        photoFile?.delete()
        photoFile = null
    }

    fun generate() {
        val form = _form.value
        val key = settings.apiKey() ?: return
        if (form.prompt.isBlank() || _generating.value) return

        viewModelScope.launch {
            _generating.value = true
            _generateError.value = null
            _resultPng.value = null
            _resultCostUsd.value = null
            _savedUri.value = null
            try {
                val image = client.generate(
                    key,
                    ImageRequestSpec(
                        model = form.model,
                        prompt = form.prompt.trim(),
                        size = form.size,
                        quality = form.quality,
                        background = form.background,
                        references = _references.value.map { it.jpeg },
                    ),
                )
                _resultPng.value = image.png
                _resultCostUsd.value = image.costUsd
            } catch (e: CancellationException) {
                throw e
            } catch (e: ImageApiException) {
                _generateError.value = when {
                    e.statusCode == 401 -> GenerateError.KeyRejected
                    !e.message.isNullOrBlank() -> GenerateError.Api(e.message.orEmpty())
                    else -> GenerateError.Unknown
                }
            } catch (_: Exception) {
                _generateError.value = GenerateError.Unknown
            } finally {
                _generating.value = false
            }
        }
    }

    fun onImageSaved(uri: String) {
        _savedUri.value = uri
    }

    fun onImageDeleted() {
        _savedUri.value = null
        _resultPng.value = null
        _resultCostUsd.value = null
    }

    override fun onCleared() {
        discardPhoto()
    }

    private fun formFromDefaults(): ImageGeneratorFormState {
        val defaults = settings.defaults.value
        return ImageGeneratorFormState(
            model = defaults.model,
            size = defaults.size,
            quality = defaults.quality,
            background = defaults.background,
        )
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as UrsApplication
                ImageGeneratorViewModel(
                    settings = app.container.imageGenSettingsStore,
                    client = app.container.openAiImageClient,
                    contentResolver = app.contentResolver,
                    cacheDir = app.cacheDir,
                )
            }
        }
    }
}
