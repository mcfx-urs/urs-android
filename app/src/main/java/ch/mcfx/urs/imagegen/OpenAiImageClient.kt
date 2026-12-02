package ch.mcfx.urs.imagegen

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

private const val API_BASE = "https://api.openai.com/v1"
private val JSON_MEDIA_TYPE = "application/json".toMediaType()
private val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()

/** One generation request. With [references] it is sent as an edit of those images. */
data class ImageRequestSpec(
    val model: String,
    val prompt: String,
    val size: String,
    val quality: String,
    val background: String,
    val references: List<ByteArray> = emptyList(),
)

/** A generated PNG plus its cost in US dollars, null when the model has no known price. */
class GeneratedImage(val png: ByteArray, val costUsd: Double?)

/** A failed API call; [message] is the API's own error text when it sent one. */
class ImageApiException(val statusCode: Int, message: String?) : Exception(message)

/**
 * Calls the OpenAI images API directly with the user's own API key. Uses its
 * own client without the app's logging interceptor: requests carry the key
 * and multi-megabyte base64 bodies.
 */
class OpenAiImageClient {

    private val json = Json { ignoreUnknownKeys = true }

    // Generation at high quality can take well over a minute.
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .build()

    /** The ids of all image models the key can use, sorted. */
    suspend fun listImageModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$API_BASE/models")
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()
        val body = execute(request)
        body["data"]?.jsonArray.orEmpty()
            .mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
            .filter { it.startsWith("gpt-image") }
            .sorted()
    }

    suspend fun generate(apiKey: String, spec: ImageRequestSpec): GeneratedImage = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .header("Authorization", "Bearer $apiKey")
            .apply {
                if (spec.references.isEmpty()) {
                    url("$API_BASE/images/generations")
                    post(generationBody(spec).toString().toRequestBody(JSON_MEDIA_TYPE))
                } else {
                    url("$API_BASE/images/edits")
                    post(editBody(spec))
                }
            }
            .build()
        val body = execute(request)

        val b64 = body["data"]?.jsonArray?.firstOrNull()?.jsonObject?.get("b64_json")?.jsonPrimitive?.contentOrNull
            ?: throw ImageApiException(200, null)
        val png = Base64.decode(b64, Base64.DEFAULT)
        val cost = (body["usage"] as? JsonObject)?.let(::parseUsage)?.let { imageCostUsd(spec.model, it) }
        GeneratedImage(png, cost)
    }

    private fun generationBody(spec: ImageRequestSpec) = buildJsonObject {
        put("model", spec.model)
        put("prompt", spec.prompt)
        put("size", spec.size)
        put("quality", spec.quality)
        put("background", spec.background)
        put("output_format", "png")
        put("n", 1)
    }

    private fun editBody(spec: ImageRequestSpec) = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("model", spec.model)
        .addFormDataPart("prompt", spec.prompt)
        .addFormDataPart("size", spec.size)
        .addFormDataPart("quality", spec.quality)
        .addFormDataPart("background", spec.background)
        .addFormDataPart("output_format", "png")
        .addFormDataPart("n", "1")
        .apply {
            spec.references.forEachIndexed { index, jpeg ->
                addFormDataPart("image[]", "reference-$index.jpg", jpeg.toRequestBody(JPEG_MEDIA_TYPE))
            }
        }
        .build()

    private fun execute(request: Request): JsonObject = client.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        val apiError = (parsed?.get("error") as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
        if (!response.isSuccessful || parsed == null || apiError != null) {
            throw ImageApiException(response.code, apiError)
        }
        parsed
    }

    private fun parseUsage(usage: JsonObject): ImageUsage {
        val details = usage["input_tokens_details"] as? JsonObject
        return ImageUsage(
            textInputTokens = details?.get("text_tokens")?.jsonPrimitive?.intOrNull ?: 0,
            imageInputTokens = details?.get("image_tokens")?.jsonPrimitive?.intOrNull ?: 0,
            outputTokens = usage["output_tokens"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }
}
