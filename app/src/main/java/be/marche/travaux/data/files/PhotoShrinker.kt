package be.marche.travaux.data.files

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import be.marche.travaux.data.remote.dto.InterventionDocument
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Photos are made smaller before being sent: a camera photo of 4 to 10 MB becomes a JPEG of a few
 * hundred KB, well under the 7 MB of the server, and still sharp enough to see the work to do.
 */
object PhotoShrinker {
    /** Longest side, in pixels. */
    const val MAX_SIDE = 2560
    const val JPEG_QUALITY = 85

    /** Smaller JPEG files are sent as they are. */
    const val SHRINK_ABOVE = 1024L * 1024

    /** The largest image read to be made smaller: beyond, it is refused as too large. */
    const val MAX_READ = 50L * 1024 * 1024

    /** HEIC, the format of many cameras, is refused by the server: it is always turned into JPEG. */
    val CONVERTED_TYPES = setOf("image/heic", "image/heif")

    /** The images this phone can decode and turn into a JPEG. */
    val IMAGE_TYPES = setOf("image/jpeg", "image/png", "image/webp") + CONVERTED_TYPES

    /** Whether an image of [type] and [size] bytes is turned into a smaller JPEG before being sent. */
    fun shouldShrink(type: String?, size: Long): Boolean = when (type) {
        in CONVERTED_TYPES -> true
        "image/jpeg" -> size > SHRINK_ABOVE
        // A PNG or WebP is often a screenshot, kept sharp unless it is too large.
        "image/png", "image/webp" -> size > InterventionDocument.MAX_BYTES
        else -> false
    }

    /** `IMG_1234.HEIC` becomes `IMG_1234.jpg`. */
    fun jpegName(name: String): String = name.substringBeforeLast('.', name).ifEmpty { "photo" } + ".jpg"

    /** The size of the output, the longest side reduced to [MAX_SIDE]. */
    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = MAX_SIDE.toDouble() / maxOf(width, height)
        if (scale >= 1) return width to height
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    /**
     * A JPEG of [bytes], or null if the image cannot be decoded. ImageDecoder turns the photo upright
     * from its EXIF orientation; the other EXIF data, such as the GPS position, is not kept.
     */
    fun shrink(bytes: ByteArray): ByteArray? = runCatching {
        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            val (width, height) = targetSize(info.size.width, info.size.height)
            decoder.setTargetSize(width, height)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        // JPEG has no transparency: what was transparent becomes white, not black.
        val bitmap = if (decoded.hasAlpha()) {
            Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(decoded, 0f, 0f, null)
                }
                decoded.recycle()
            }
        } else {
            decoded
        }
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }.getOrNull()
}
