package ch.mcfx.urs.body

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Luminance image, one 0-255 value per pixel, row-major. */
class GrayImage(val width: Int, val height: Int, val pixels: IntArray)

/** What was read off the display; every value is null when it could not be read reliably. */
data class ScaleReading(
    val weightKg: Double?,
    val fatPercent: Double?,
    val bmi: Double?,
    val musclePercent: Double?,
    val pulseBpm: Int?,
    val waterPercent: Double?,
    val boneKg: Double?,
    /** Correlation of the located display layout with the photo, 0..1. */
    val confidence: Double,
)

/**
 * Reads the seven-segment display of a body composition scale from a photo
 * (mcfx-urs/urs-android#128), entirely on the device and without an imaging
 * library.
 *
 * The display layout (big weight row, two columns of three rows each, six
 * framed icons) is fixed, so the photo is registered onto a reference layout in
 * three steps: the six icon frames give a first scale/rotation/position, a
 * correlation search against a drawn reference mask refines it, and each digit
 * cell is then decoded by checking which of its seven segment windows are lit.
 * A photo whose layout cannot be located with enough correlation yields null,
 * never guessed values.
 *
 * All layout numbers are in reference pixels of a 3072 x 4080 photo of the display.
 */
object ScaleDisplayReader {

    private const val REF_WIDTH = 3072
    private const val REF_HEIGHT = 4080

    /** Photos are expected at this width; the registration runs at half of it. */
    const val INPUT_WIDTH = 1536

    private const val MIN_CONFIDENCE = 0.40

    private class Segments(val x0: Double, val x1: Double, val y0: Double, val y1: Double)

    private val segmentWindows = mapOf(
        'a' to Segments(.2, .8, .0, .12),
        'b' to Segments(.8, 1.0, .12, .46),
        'c' to Segments(.8, 1.0, .54, .88),
        'd' to Segments(.2, .8, .88, 1.0),
        'e' to Segments(.0, .2, .54, .88),
        'f' to Segments(.0, .2, .12, .46),
        'g' to Segments(.2, .8, .44, .56),
    )

    private val digitSegments = mapOf(
        "abcdef" to '0', "bc" to '1', "abdeg" to '2', "abcdg" to '3', "bcfg" to '4',
        "acdfg" to '5', "acdefg" to '6', "abc" to '7', "abcdefg" to '8', "abcdfg" to '9',
    )

    // Probability that a segment is lit for a uniformly random digit; weights the drawn reference mask.
    private val segmentLitProbability = mapOf('a' to .8f, 'b' to .8f, 'c' to .9f, 'd' to .7f, 'e' to .4f, 'f' to .6f, 'g' to .7f)

    /** One display field: first digit cell, cell pitch, cell size, digits, and the cell after which the decimal point sits. */
    private class Field(val x0: Double, val pitch: Double, val w: Double, val y: Double, val h: Double, val digits: Int, val pointAfter: Int?)

    private val weightField = Field(502.0, 413.0, 324.0, 1147.0, 686.0, 4, 1)
    private val fatField = Field(616.0, 160.5, 137.0, 2468.0, 350.0, 3, 1)
    private val bmiField = Field(1229.0, 161.0, 137.0, 2468.0, 350.0, 3, 1)
    private val muscleField = Field(616.0, 160.5, 137.0, 2871.0, 350.0, 3, 1)
    private val pulseField = Field(1390.0, 161.0, 137.0, 2871.0, 350.0, 2, null)
    private val waterField = Field(616.0, 160.5, 137.0, 3275.0, 350.0, 3, 1)
    private val boneField = Field(1390.0, 161.0, 137.0, 3275.0, 350.0, 2, 0)
    private val allFields = listOf(weightField, fatField, bmiField, muscleField, pulseField, waterField, boneField)

    // Top-left corners of the six icon frames (left column, then right column), 310 reference pixels square.
    private val iconCorners = listOf(
        269.0 to 2489.0, 269.0 to 2894.0, 269.0 to 3295.0,
        1832.0 to 2489.0, 1832.0 to 2894.0, 1832.0 to 3295.0,
    )
    private const val ICON_SIZE = 310.0
    private const val ICON_LINE = 14.0

    // Working scale of the registration: reference pixels / 4.
    private const val K = 4
    private const val REG_WIDTH = REF_WIDTH / K
    private const val REG_HEIGHT = REF_HEIGHT / K

    // Area of the reference used for the correlation: the display, with a margin.
    private const val ROI_X0 = 268 / K - 10
    private const val ROI_X1 = 2142 / K + 10
    private const val ROI_Y0 = 1147 / K - 10
    private const val ROI_Y1 = 3600 / K + 10

    private val referenceBlurred: FloatArray by lazy { gaussianBlur(drawReference(), REG_WIDTH, REG_HEIGHT, 2.0) }

    /** [photo] must be [INPUT_WIDTH] wide and upright; returns null when the display is not found. */
    fun read(photo: GrayImage): ScaleReading? {
        if (photo.width != INPUT_WIDTH) return null

        val half = downscaleByTwo(photo) // REG_WIDTH wide
        val regMask = litMask(half)
        val registration = register(regMask, half.width, half.height) ?: return null
        if (registration.score < MIN_CONFIDENCE) return null

        val fullMask = litMask(photo)
        val sampler = Sampler(fullMask, photo.width, photo.height, registration)
        val texts = allFields.map { readField(sampler, it) }
        return ScaleReading(
            weightKg = parseDecimal(texts[0], 2, 20.0, 400.0),
            fatPercent = parseDecimal(texts[1], 1, 1.0, 80.0),
            bmi = parseDecimal(texts[2], 1, 8.0, 80.0),
            musclePercent = parseDecimal(texts[3], 1, 10.0, 99.0),
            pulseBpm = texts[4].takeIf { it.length == 2 && it.all(Char::isDigit) }?.toInt()?.takeIf { it in 30..220 },
            waterPercent = parseDecimal(texts[5], 1, 20.0, 90.0),
            boneKg = parseDecimal(texts[6], 1, 0.5, 9.9),
            confidence = registration.score,
        )
    }

    // A field counts as read only with the decimal point where the display puts it and every digit decoded.
    private fun parseDecimal(text: String, decimals: Int, min: Double, max: Double): Double? {
        val point = text.indexOf('.')
        if (point < 0 || text.length - point - 1 != decimals || text.any { it != '.' && !it.isDigit() }) return null
        return text.toDoubleOrNull()?.takeIf { it in min..max }
    }

    // --- binarisation -------------------------------------------------------

    private fun downscaleByTwo(src: GrayImage): GrayImage {
        val w = src.width / 2
        val h = src.height / 2
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = (2 * y) * src.width + 2 * x
            out[y * w + x] = (src.pixels[i] + src.pixels[i + 1] + src.pixels[i + src.width] + src.pixels[i + src.width + 1] + 2) / 4
        }
        return GrayImage(w, h, out)
    }

    /** Box-blurred luminance thresholded at an Otsu level taken from the display area, clamped to 50..170. */
    private fun litMask(img: GrayImage): ByteArray {
        val w = img.width
        val h = img.height
        val blurred = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0
            for (dy in -1..1) for (dx in -1..1) {
                sum += img.pixels[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
            }
            blurred[y * w + x] = sum / 9
        }
        val hist = IntArray(256)
        for (y in h * 1100 / REF_HEIGHT until h * 3700 / REF_HEIGHT) for (x in w * 300 / REF_WIDTH until w * 2200 / REF_WIDTH) {
            hist[blurred[y * w + x]]++
        }
        val threshold = otsu(hist).coerceIn(50, 170)
        return ByteArray(w * h) { if (blurred[it] > threshold) 1 else 0 }
    }

    private fun otsu(hist: IntArray): Int {
        val total = hist.sum().toDouble()
        if (total == 0.0) return 128
        var sumAll = 0.0
        for (i in 0..255) sumAll += i * hist[i]
        var sumB = 0.0
        var weightB = 0.0
        var best = 0.0
        var bestT = 0
        for (t in 0..255) {
            weightB += hist[t]
            if (weightB == 0.0) continue
            val weightF = total - weightB
            if (weightF == 0.0) break
            sumB += t * hist[t]
            val mB = sumB / weightB
            val mF = (sumAll - sumB) / weightF
            val between = weightB * weightF * (mB - mF) * (mB - mF)
            if (between > best) {
                best = between
                bestT = t
            }
        }
        return bestT
    }

    // --- registration ---------------------------------------------------------

    /**
     * Maps reference pixels to photo pixels: the photo is rotated by [angle] degrees (counter-clockwise
     * about its centre) and a reference point p then sits at [scale] * p + (tx, ty) in the rotated photo.
     * Units are registration pixels (reference / [K]).
     */
    private class Registration(val angle: Double, val scale: Double, val tx: Double, val ty: Double, val score: Double)

    private fun register(mask: ByteArray, w: Int, h: Int): Registration? {
        val start = initFromIcons(mask, w, h) ?: return null
        val target = gaussianBlur(FloatArray(w * h) { mask[it].toFloat() }, w, h, 2.0)
        return refine(target, w, h, start)
    }

    private class Component(val x: Int, val y: Int, val w: Int, val h: Int, val area: Int, val cx: Double, val cy: Double)

    private fun components(mask: ByteArray, w: Int, h: Int): List<Component> {
        val parent = IntArray(w * h) { it }
        fun find(a: Int): Int {
            var r = a
            while (parent[r] != r) r = parent[r]
            var c = a
            while (parent[c] != r) { val n = parent[c]; parent[c] = r; c = n }
            return r
        }
        fun union(a: Int, b: Int) { val ra = find(a); val rb = find(b); if (ra != rb) parent[max(ra, rb)] = min(ra, rb) }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (mask[i].toInt() == 0) continue
            if (x > 0 && mask[i - 1].toInt() != 0) union(i, i - 1)
            if (y > 0) {
                if (mask[i - w].toInt() != 0) union(i, i - w)
                if (x > 0 && mask[i - w - 1].toInt() != 0) union(i, i - w - 1)
                if (x < w - 1 && mask[i - w + 1].toInt() != 0) union(i, i - w + 1)
            }
        }
        class Acc(var minX: Int, var minY: Int, var maxX: Int, var maxY: Int, var area: Int, var sx: Double, var sy: Double)
        val accs = HashMap<Int, Acc>()
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (mask[i].toInt() == 0) continue
            val acc = accs.getOrPut(find(i)) { Acc(x, y, x, y, 0, 0.0, 0.0) }
            acc.minX = min(acc.minX, x); acc.maxX = max(acc.maxX, x)
            acc.minY = min(acc.minY, y); acc.maxY = max(acc.maxY, y)
            acc.area++; acc.sx += x; acc.sy += y
        }
        return accs.values.map {
            Component(it.minX, it.minY, it.maxX - it.minX + 1, it.maxY - it.minY + 1, it.area, it.sx / it.area, it.sy / it.area)
        }
    }

    // Icon frame centres in registration pixels, left column top to bottom, then right column.
    private val iconCentres = iconCorners.map { (x, y) -> (x + ICON_SIZE / 2) / K to (y + ICON_SIZE / 2) / K }

    /** First guess from the six framed icons: they are always lit and never change with the reading. */
    private fun initFromIcons(mask: ByteArray, w: Int, h: Int): Registration? {
        val candidates = components(mask, w, h).filter {
            val ratio = it.w.toDouble() / it.h
            val fill = it.area.toDouble() / (it.w * it.h)
            it.w > 0.05 * w && it.w < 0.14 * w && ratio in 0.85..1.18 && fill in 0.12..0.6
        }.sortedByDescending { it.w * it.h }.take(9)
        if (candidates.size < 6) return null

        var best: DoubleArray? = null // residual, phi, scale, tauX, tauY
        forEachSubset(candidates.size, 6) { picked ->
            val sub = picked.map { candidates[it] }
            val meanX = sub.sumOf { it.cx } / 6
            val left = sub.filter { it.cx < meanX }.sortedBy { it.cy }
            val right = sub.filter { it.cx >= meanX }.sortedBy { it.cy }
            if (left.size != 3 || right.size != 3) return@forEachSubset
            val points = left + right
            val fit = similarityFit(iconCentres, points.map { it.cx to it.cy }) ?: return@forEachSubset
            if (best == null || fit[0] < best!![0]) best = fit
        }
        val fit = best ?: return null
        if (fit[0] > 3.0) return null

        val phi = fit[1]
        val scale = fit[2]
        val rad = Math.toRadians(-phi)
        val dx = fit[3] - w / 2.0
        val dy = fit[4] - h / 2.0
        val tx = cos(rad) * dx - sin(rad) * dy + w / 2.0
        val ty = sin(rad) * dx + cos(rad) * dy + h / 2.0
        return Registration(phi, scale, tx, ty, 0.0)
    }

    private fun forEachSubset(n: Int, k: Int, action: (IntArray) -> Unit) {
        val picked = IntArray(k)
        fun rec(start: Int, depth: Int) {
            if (depth == k) { action(picked); return }
            for (i in start..n - (k - depth)) { picked[depth] = i; rec(i + 1, depth + 1) }
        }
        rec(0, 0)
    }

    /**
     * Least-squares similarity (rotation, uniform scale, shift) taking [from] to [to]; returns
     * [residual in source units, rotation in degrees, scale, shiftX, shiftY].
     */
    private fun similarityFit(from: List<Pair<Double, Double>>, to: List<Pair<Double, Double>>): DoubleArray? {
        val n = from.size
        val fx = from.sumOf { it.first } / n
        val fy = from.sumOf { it.second } / n
        val tx = to.sumOf { it.first } / n
        val ty = to.sumOf { it.second } / n
        var numRe = 0.0
        var numIm = 0.0
        var den = 0.0
        for (i in 0 until n) {
            val qx = from[i].first - fx
            val qy = from[i].second - fy
            val px = to[i].first - tx
            val py = to[i].second - ty
            numRe += qx * px + qy * py
            numIm += qx * py - qy * px
            den += qx * qx + qy * qy
        }
        if (den == 0.0) return null
        val zRe = numRe / den
        val zIm = numIm / den
        val scale = sqrt(zRe * zRe + zIm * zIm)
        if (scale == 0.0) return null
        val shiftX = tx - (zRe * fx - zIm * fy)
        val shiftY = ty - (zIm * fx + zRe * fy)
        var worst = 0.0
        for (i in 0 until n) {
            val ex = to[i].first - (zRe * from[i].first - zIm * from[i].second + shiftX)
            val ey = to[i].second - (zIm * from[i].first + zRe * from[i].second + shiftY)
            worst = max(worst, sqrt(ex * ex + ey * ey))
        }
        return doubleArrayOf(worst / scale, Math.toDegrees(kotlin.math.atan2(zIm, zRe)), scale, shiftX, shiftY)
    }

    /** Coordinate descent on rotation, scale and shift maximising the correlation with the drawn reference. */
    private fun refine(target: FloatArray, w: Int, h: Int, start: Registration): Registration {
        val params = doubleArrayOf(start.angle, start.scale, start.tx, start.ty)
        val steps = doubleArrayOf(2.0, 0.02, 8.0, 8.0)
        var best = correlation(target, w, h, params)
        repeat(6) {
            var improved = true
            while (improved) {
                improved = false
                for (i in 0..3) for (sign in intArrayOf(1, -1)) {
                    val trial = params.copyOf()
                    trial[i] += sign * steps[i]
                    val value = correlation(target, w, h, trial)
                    if (value > best + 1e-6) {
                        best = value
                        trial.copyInto(params)
                        improved = true
                    }
                }
            }
            for (i in 0..3) steps[i] /= 2
        }
        return Registration(params[0], params[1], params[2], params[3], best)
    }

    private fun correlation(target: FloatArray, w: Int, h: Int, p: DoubleArray): Double {
        val rad = Math.toRadians(p[0])
        val c = cos(rad)
        val s = sin(rad)
        val cx = w / 2.0
        val cy = h / 2.0
        var n = 0
        var sumA = 0.0
        var sumB = 0.0
        var sumAA = 0.0
        var sumBB = 0.0
        var sumAB = 0.0
        var y = ROI_Y0
        while (y < ROI_Y1) {
            var x = ROI_X0
            while (x < ROI_X1) {
                val rx = p[1] * x + p[2] - cx
                val ry = p[1] * y + p[3] - cy
                val a = bilinear(target, w, h, cx + c * rx - s * ry, cy + s * rx + c * ry).toDouble()
                val b = referenceBlurred[y * REG_WIDTH + x].toDouble()
                n++; sumA += a; sumB += b; sumAA += a * a; sumBB += b * b; sumAB += a * b
                x += 2
            }
            y += 2
        }
        val cov = sumAB - sumA * sumB / n
        val varA = sumAA - sumA * sumA / n
        val varB = sumBB - sumB * sumB / n
        val den = sqrt(varA * varB)
        return if (den > 1e-9) cov / den else -1.0
    }

    private fun bilinear(img: FloatArray, w: Int, h: Int, x: Double, y: Double): Float {
        if (x < 0 || y < 0 || x >= w - 1 || y >= h - 1) return 0f
        val x0 = x.toInt()
        val y0 = y.toInt()
        val fx = (x - x0).toFloat()
        val fy = (y - y0).toFloat()
        val i = y0 * w + x0
        return img[i] * (1 - fx) * (1 - fy) + img[i + 1] * fx * (1 - fy) + img[i + w] * (1 - fx) * fy + img[i + w + 1] * fx * fy
    }

    private fun gaussianBlur(src: FloatArray, w: Int, h: Int, sigma: Double): FloatArray {
        val radius = ceil(3 * sigma).toInt()
        val kernel = FloatArray(2 * radius + 1) { Math.exp(-((it - radius) * (it - radius)) / (2 * sigma * sigma)).toFloat() }
        val norm = kernel.sum()
        for (i in kernel.indices) kernel[i] /= norm
        val tmp = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var acc = 0f
            for (k in -radius..radius) acc += src[y * w + (x + k).coerceIn(0, w - 1)] * kernel[k + radius]
            tmp[y * w + x] = acc
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var acc = 0f
            for (k in -radius..radius) acc += tmp[(y + k).coerceIn(0, h - 1) * w + x] * kernel[k + radius]
            out[y * w + x] = acc
        }
        return out
    }

    /** The display as a lit-segment probability map: every digit cell with its segments weighted, plus the icon frames. */
    private fun drawReference(): FloatArray {
        val img = FloatArray(REG_WIDTH * REG_HEIGHT)
        fun fill(x0: Double, x1: Double, y0: Double, y1: Double, value: Float) {
            val ax0 = x0 / K
            val ax1 = x1 / K
            val ay0 = y0 / K
            val ay1 = y1 / K
            for (y in max(0, ay0.toInt())..min(REG_HEIGHT - 1, ay1.toInt())) {
                val coverY = min(ay1, y + 1.0) - max(ay0, y.toDouble())
                if (coverY <= 0) continue
                for (x in max(0, ax0.toInt())..min(REG_WIDTH - 1, ax1.toInt())) {
                    val coverX = min(ax1, x + 1.0) - max(ax0, x.toDouble())
                    if (coverX <= 0) continue
                    img[y * REG_WIDTH + x] = max(img[y * REG_WIDTH + x], (value * coverX * coverY).toFloat())
                }
            }
        }
        for (field in allFields) {
            for (k in 0 until field.digits) {
                val x = field.x0 + field.pitch * k
                for ((name, win) in segmentWindows) {
                    fill(x + win.x0 * field.w, x + win.x1 * field.w, field.y + win.y0 * field.h, field.y + win.y1 * field.h, segmentLitProbability.getValue(name))
                }
            }
        }
        for ((x, y) in iconCorners) {
            fill(x, x + ICON_SIZE, y, y + ICON_LINE, 1f)
            fill(x, x + ICON_SIZE, y + ICON_SIZE - ICON_LINE, y + ICON_SIZE, 1f)
            fill(x, x + ICON_LINE, y, y + ICON_SIZE, 1f)
            fill(x + ICON_SIZE - ICON_LINE, x + ICON_SIZE, y, y + ICON_SIZE, 1f)
        }
        return img
    }

    // --- decoding -------------------------------------------------------------

    /** Samples the full-resolution lit mask at reference positions through a [Registration]. */
    private class Sampler(val mask: ByteArray, val w: Int, val h: Int, reg: Registration) {
        private val scale = reg.scale
        private val tx = reg.tx * 2 // registration pixels are half the photo's
        private val ty = reg.ty * 2
        private val c = cos(Math.toRadians(reg.angle))
        private val s = sin(Math.toRadians(reg.angle))

        /** Mean lit fraction of the reference box (reference pixel units). */
        fun fraction(x0: Double, x1: Double, y0: Double, y1: Double): Double {
            val cx = w / 2.0
            val cy = h / 2.0
            var lit = 0
            for (iy in 0 until SAMPLES) {
                val ry = scale * (y0 + (y1 - y0) * iy / (SAMPLES - 1)) / 2 + ty - cy
                for (ix in 0 until SAMPLES) {
                    val rx = scale * (x0 + (x1 - x0) * ix / (SAMPLES - 1)) / 2 + tx - cx
                    val px = (cx + c * rx - s * ry).roundToInt().coerceIn(0, w - 1)
                    val py = (cy + s * rx + c * ry).roundToInt().coerceIn(0, h - 1)
                    lit += mask[py * w + px].toInt()
                }
            }
            return lit.toDouble() / (SAMPLES * SAMPLES)
        }
    }

    private const val SAMPLES = 10
    private const val SEGMENT_LIT = 0.3
    private const val POINT_LIT = 0.08

    private fun readField(sampler: Sampler, field: Field): String {
        val sb = StringBuilder()
        for (k in 0 until field.digits) {
            val x = field.x0 + field.pitch * k
            val lit = segmentWindows.filter { (_, win) ->
                sampler.fraction(x + win.x0 * field.w, x + win.x1 * field.w, field.y + win.y0 * field.h, field.y + win.y1 * field.h) > SEGMENT_LIT
            }.keys.sorted().joinToString("")
            sb.append(digitSegments[lit] ?: '?')
            if (field.pointAfter == k &&
                sampler.fraction(x + field.w, field.x0 + field.pitch * (k + 1), field.y + .85 * field.h, field.y + 1.05 * field.h) > POINT_LIT
            ) {
                sb.append('.')
            }
        }
        return sb.toString()
    }
}
