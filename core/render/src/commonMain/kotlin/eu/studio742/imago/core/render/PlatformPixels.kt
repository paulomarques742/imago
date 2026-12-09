package eu.studio742.imago.core.render

import androidx.compose.ui.graphics.ImageBitmap
import coil3.request.ImageRequest
import java.io.File

/*
 * The bridges between each platform's images and the engine's PixelBuffer. Coil's Bitmap is
 * Android's on one side and Skia's on the other; the shared code only needs the dimensions, the
 * pixels and to show it.
 */

expect val coil3.Bitmap.pixelWidth: Int
expect val coil3.Bitmap.pixelHeight: Int

/** The bitmap's ARGB pixels, without premultiplication. */
expect fun coil3.Bitmap.toPixelBuffer(): PixelBuffer

expect fun PixelBuffer.toImageBitmap(): ImageBitmap
expect fun PixelBuffer.toPlatformBitmap(): coil3.Bitmap
expect fun createPhotoTempFile(context: coil3.PlatformContext): File

/** The same pixels, for Compose to draw — not a copy. */
expect fun coil3.Bitmap.asComposeImage(): ImageBitmap

/** The pixels as a PNG, alpha included and not premultiplied. */
expect fun PixelBuffer.encodePng(): ByteArray

/** An encoded image (JPEG, PNG, WebP) as pixels, or null if it cannot be read. */
expect fun decodePixels(bytes: ByteArray): PixelBuffer?

/**
 * As [decodePixels], subsampled while decoding so the long side is at least [minSide] and not much
 * more: a camera's full-size preview never becomes a full-size bitmap. The EXIF orientation is not
 * applied.
 */
expect fun decodePixelsReduced(bytes: ByteArray, minSide: Int): PixelBuffer?

/** A bitmap the CPU processor can read: on Android, never a hardware bitmap. */
expect fun ImageRequest.Builder.softwareBitmap(): ImageRequest.Builder
