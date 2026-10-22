package ch.mcfx.urs.body

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.File

/** Decodes a photo of the scale display for [ScaleDisplayReader]: upright, [ScaleDisplayReader.INPUT_WIDTH] wide, luminance only. */
object ScalePhotoLoader {

    fun loadGray(file: File): GrayImage? {
        val upright = decodeUpright(file, ScaleDisplayReader.INPUT_WIDTH) ?: return null
        val height = (upright.height.toLong() * ScaleDisplayReader.INPUT_WIDTH / upright.width).toInt()
        val scaled = Bitmap.createScaledBitmap(upright, ScaleDisplayReader.INPUT_WIDTH, height, true)
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        for (i in pixels.indices) {
            val p = pixels[i]
            pixels[i] = (0.299 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.114 * (p and 0xFF)).toInt()
        }
        return GrayImage(scaled.width, scaled.height, pixels)
    }

    /** A preview-sized copy for showing next to the read values. */
    fun loadPreview(file: File, width: Int = 900): Bitmap? = decodeUpright(file, width)

    private fun decodeUpright(file: File, minWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val degrees = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val sourceWidth = if (degrees == 90f || degrees == 270f) bounds.outHeight else bounds.outWidth

        var sample = 1
        while (sourceWidth / (sample * 2) >= minWidth) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        if (degrees == 0f) return decoded
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true)
    }
}
