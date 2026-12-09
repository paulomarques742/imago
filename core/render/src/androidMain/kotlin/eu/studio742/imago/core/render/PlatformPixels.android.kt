package eu.studio742.imago.core.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil3.request.ImageRequest
import coil3.request.allowHardware
import java.io.File

actual val coil3.Bitmap.pixelWidth: Int get() = width

actual fun coil3.Bitmap.asComposeImage(): ImageBitmap = asImageBitmap()
actual val coil3.Bitmap.pixelHeight: Int get() = height

actual fun coil3.Bitmap.toPixelBuffer(): PixelBuffer {
    val readable = if (config == Bitmap.Config.ARGB_8888) this else copy(Bitmap.Config.ARGB_8888, false)
    val buffer = PixelBuffer(readable.width, readable.height)
    readable.getPixels(buffer.pixels, 0, readable.width, 0, 0, readable.width, readable.height)
    return buffer
}

actual fun PixelBuffer.toImageBitmap(): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

actual fun PixelBuffer.toPlatformBitmap(): coil3.Bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
actual fun createPhotoTempFile(context: coil3.PlatformContext): File = File.createTempFile("imago-original-", ".asset", context.cacheDir)

actual fun PixelBuffer.encodePng(): ByteArray {
    val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    try {
        val out = java.io.ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Could not encode the PNG." }
        return out.toByteArray()
    } finally {
        bitmap.recycle()
    }
}

actual fun decodePixels(bytes: ByteArray): PixelBuffer? = runCatching {
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
        ?.toPixelBuffer()
}.getOrNull()

actual fun decodePixelsReduced(bytes: ByteArray, minSide: Int): PixelBuffer? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= minSide) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inSampleSize = sample
    })?.toPixelBuffer()
}.getOrNull()

actual fun ImageRequest.Builder.softwareBitmap(): ImageRequest.Builder = allowHardware(false)
