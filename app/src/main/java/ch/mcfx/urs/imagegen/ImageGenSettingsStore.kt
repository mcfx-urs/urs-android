package ch.mcfx.urs.imagegen

import android.content.Context
import ch.mcfx.urs.security.KeystoreCipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFS_NAME = "image_gen_prefs"
private const val KEY_API_KEY = "api_key"
private const val KEY_MODEL = "default_model"
private const val KEY_SIZE = "default_size"
private const val KEY_QUALITY = "default_quality"
private const val KEY_BACKGROUND = "default_background"
private const val KEYSTORE_ALIAS = "urs_image_gen_api_key"

/** The generator's defaults, preselected each time the generator opens. */
data class ImageGenDefaults(
    val model: String = DEFAULT_IMAGE_MODEL,
    val size: String = DEFAULT_IMAGE_SIZE,
    val quality: String = DEFAULT_IMAGE_QUALITY,
    val background: String = DEFAULT_IMAGE_BACKGROUND,
)

/**
 * The user's personal OpenAI API key and the generator defaults. The key is
 * stored encrypted with its own [KeystoreCipher] key and never leaves the
 * device except in requests to the OpenAI API.
 */
class ImageGenSettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher(KEYSTORE_ALIAS)

    private val _hasApiKey = MutableStateFlow(apiKey() != null)
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _defaults = MutableStateFlow(readDefaults())
    val defaults: StateFlow<ImageGenDefaults> = _defaults.asStateFlow()

    fun apiKey(): String? = prefs.getString(KEY_API_KEY, null)?.let(cipher::decrypt)?.takeIf { it.isNotBlank() }

    fun setApiKey(key: String) {
        prefs.edit().putString(KEY_API_KEY, cipher.encrypt(key.trim())).apply()
        _hasApiKey.value = true
    }

    fun clearApiKey() {
        prefs.edit().remove(KEY_API_KEY).apply()
        _hasApiKey.value = false
    }

    fun setDefaults(defaults: ImageGenDefaults) {
        prefs.edit()
            .putString(KEY_MODEL, defaults.model)
            .putString(KEY_SIZE, defaults.size)
            .putString(KEY_QUALITY, defaults.quality)
            .putString(KEY_BACKGROUND, defaults.background)
            .apply()
        _defaults.value = defaults
    }

    private fun readDefaults(): ImageGenDefaults {
        val fallback = ImageGenDefaults()
        return ImageGenDefaults(
            model = prefs.getString(KEY_MODEL, null) ?: fallback.model,
            size = prefs.getString(KEY_SIZE, null)?.takeIf { it in IMAGE_SIZE_OPTIONS } ?: fallback.size,
            quality = prefs.getString(KEY_QUALITY, null)?.takeIf { it in IMAGE_QUALITY_OPTIONS } ?: fallback.quality,
            background = prefs.getString(KEY_BACKGROUND, null)?.takeIf { it in IMAGE_BACKGROUND_OPTIONS } ?: fallback.background,
        )
    }
}
