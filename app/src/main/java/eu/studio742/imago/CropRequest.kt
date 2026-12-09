package eu.studio742.imago

import eu.studio742.imago.core.model.CropRect
import kotlin.math.max
import kotlin.math.roundToInt

/** The format the app wants its crop in. */
internal enum class CropFormat { JPEG, PNG, WEBP }

/**
 * What an app asks for in `com.android.camera.action.CROP`. The action was never part of the Android
 * API: these extras are the stock Gallery's, kept by every app that still sends it — contacts, SMS,
 * launchers. Apps disagree on the types (an `Int`, a `String`, a `Boolean` or `"true"`), so each one is
 * read loosely.
 */
internal data class CropRequest(
    /** Width over height of the crop, when the app holds it to one. */
    val ratio: Float?,
    val outputWidth: Int?,
    val outputHeight: Int?,
    /** A small bitmap in the result's `data` extra, for apps that give no place to write to. */
    val returnData: Boolean,
    val format: CropFormat,
) {
    companion object {
        fun read(extra: (String) -> Any?): CropRequest {
            val aspectX = positive(extra("aspectX"))
            val aspectY = positive(extra("aspectY"))
            val outputX = positive(extra("outputX"))
            val outputY = positive(extra("outputY"))
            // An app that gives only an output size still wants that shape: without holding the frame to
            // it, the photo would come back stretched.
            val ratio = when {
                aspectX != null && aspectY != null -> aspectX.toFloat() / aspectY
                outputX != null && outputY != null -> outputX.toFloat() / outputY
                else -> null
            }
            val format = when (extra("outputFormat")?.toString()?.uppercase()) {
                "PNG" -> CropFormat.PNG
                "WEBP" -> CropFormat.WEBP
                else -> CropFormat.JPEG
            }
            return CropRequest(ratio, outputX, outputY, flag(extra("return-data")), format)
        }

        private fun positive(value: Any?): Int? = when (value) {
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull()
            else -> null
        }?.takeIf { it > 0 }

        private fun flag(value: Any?): Boolean = when (value) {
            is Boolean -> value
            is String -> value.trim().equals("true", ignoreCase = true)
            else -> false
        }
    }
}

/** The most pixels decoded at once for the crop: a 50 MP photo would otherwise need 200 MB. */
internal const val MAX_CROP_DECODE_PIXELS = 24_000_000L

/** The longest side of a bitmap returned in the result itself, which travels through a 1 MB Binder buffer. */
internal const val MAX_RETURN_DATA_SIDE = 256

/**
 * How much the photo can be scaled down when decoded and still give the crop the pixels it needs:
 * the output size when the app set one, the crop's own pixels when not. Never less than what keeps
 * the decode within [MAX_CROP_DECODE_PIXELS]. A power of two, as the decoder wants.
 */
internal fun cropSampleSize(imageWidth: Int, imageHeight: Int, crop: CropRect, request: CropRequest): Int {
    val cropWidth = crop.w * imageWidth
    val cropHeight = crop.h * imageHeight
    var sample = 1
    val wanted = request.outputWidth != null || request.outputHeight != null
    if (wanted) {
        val needWidth = (request.outputWidth ?: 1).toFloat()
        val needHeight = (request.outputHeight ?: 1).toFloat()
        while (cropWidth / (sample * 2) >= needWidth && cropHeight / (sample * 2) >= needHeight) sample *= 2
    }
    while ((imageWidth.toLong() / sample) * (imageHeight.toLong() / sample) > MAX_CROP_DECODE_PIXELS) sample *= 2
    return sample
}

/** The crop in pixels of a decoded photo, kept inside it and never empty. */
internal fun cropPixels(bitmapWidth: Int, bitmapHeight: Int, crop: CropRect): IntArray {
    val left = (crop.x * bitmapWidth).roundToInt().coerceIn(0, bitmapWidth - 1)
    val top = (crop.y * bitmapHeight).roundToInt().coerceIn(0, bitmapHeight - 1)
    val width = (crop.w * bitmapWidth).roundToInt().coerceIn(1, bitmapWidth - left)
    val height = (crop.h * bitmapHeight).roundToInt().coerceIn(1, bitmapHeight - top)
    return intArrayOf(left, top, width, height)
}

/**
 * The size the crop is handed back at: the app's, when it set one (one side alone keeps the crop's
 * shape); the crop's own otherwise. A bitmap returned in the result is kept small enough to cross.
 */
internal fun cropOutputSize(cropWidth: Int, cropHeight: Int, request: CropRequest, inResult: Boolean): Pair<Int, Int> {
    val shape = cropWidth.coerceAtLeast(1).toFloat() / cropHeight.coerceAtLeast(1)
    var (width, height) = when {
        request.outputWidth != null && request.outputHeight != null -> request.outputWidth to request.outputHeight
        request.outputWidth != null -> request.outputWidth to (request.outputWidth / shape).roundToInt()
        request.outputHeight != null -> (request.outputHeight * shape).roundToInt() to request.outputHeight
        else -> cropWidth to cropHeight
    }
    if (inResult && max(width, height) > MAX_RETURN_DATA_SIDE) {
        val scale = MAX_RETURN_DATA_SIDE.toFloat() / max(width, height)
        width = (width * scale).roundToInt()
        height = (height * scale).roundToInt()
    }
    return width.coerceAtLeast(1) to height.coerceAtLeast(1)
}
