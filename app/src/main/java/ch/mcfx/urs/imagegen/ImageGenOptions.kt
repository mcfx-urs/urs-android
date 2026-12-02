package ch.mcfx.urs.imagegen

// Every value the gpt-image API accepts for size, quality and background.
val IMAGE_SIZE_OPTIONS = listOf("auto", "1024x1024", "1024x1536", "1536x1024")
val IMAGE_QUALITY_OPTIONS = listOf("low", "medium", "high", "xhigh", "max", "auto")
val IMAGE_BACKGROUND_OPTIONS = listOf("opaque", "transparent", "auto")

// Initial defaults until the user picks others in Settings.
const val DEFAULT_IMAGE_MODEL = "gpt-image-2.5-sunburst"
const val DEFAULT_IMAGE_SIZE = "auto"
const val DEFAULT_IMAGE_QUALITY = "medium"
const val DEFAULT_IMAGE_BACKGROUND = "opaque"

/** The API accepts at most this many reference images per edit request. */
const val MAX_REFERENCE_IMAGES = 16

// Approximate cost in US dollars of one 1024x1024 image per quality level,
// shown next to the dropdown entries as a hint. "auto" has no fixed price.
val IMAGE_QUALITY_ESTIMATED_USD = mapOf(
    "low" to 0.007,
    "medium" to 0.014,
    "high" to 0.054,
    "xhigh" to 0.095,
    "max" to 0.21,
)

/** US dollars per million tokens. */
private data class TokenPrices(val textInput: Double, val imageInput: Double, val imageOutput: Double)

private val MODEL_PRICES = mapOf(
    "gpt-image-2.5-flare" to TokenPrices(5.0, 8.0, 30.0),
    "gpt-image-2.5-sunburst" to TokenPrices(5.0, 8.0, 30.0),
    "gpt-image-2" to TokenPrices(5.0, 8.0, 30.0),
    "gpt-image-1.5" to TokenPrices(5.0, 8.0, 32.0),
    "gpt-image-1" to TokenPrices(5.0, 10.0, 40.0),
    "gpt-image-1-mini" to TokenPrices(2.0, 2.5, 8.0),
)

/** Token usage the images API reports for one request. */
data class ImageUsage(val textInputTokens: Int, val imageInputTokens: Int, val outputTokens: Int)

/** Cost of one request in US dollars, or null for a model without a known price. */
fun imageCostUsd(model: String, usage: ImageUsage): Double? {
    val prices = MODEL_PRICES[model] ?: return null
    return (usage.textInputTokens * prices.textInput +
        usage.imageInputTokens * prices.imageInput +
        usage.outputTokens * prices.imageOutput) / 1_000_000.0
}
