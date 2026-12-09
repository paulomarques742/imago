package eu.studio742.imago.feature.composer

import eu.studio742.imago.core.composition.ElementTransform
import eu.studio742.imago.core.composition.NormalizedRect
import eu.studio742.imago.core.composition.PlacementCrop
import eu.studio742.imago.core.composition.placementImageRect
import eu.studio742.imago.core.render.PixelBuffer
import eu.studio742.imago.core.render.refineAlpha
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The long side of a sticker, at most. The guided filter that lays the cut on the photo's edges keeps a
 * colour per pixel, and this is the size the editor's generated masks already run it at on a phone; twice
 * as much would be four times the memory, past 200 MB for the colours alone.
 */
const val STICKER_MAX_EDGE = 2048

/** Below this the cut counts as empty when its bounds are worked out. */
private const val ALPHA_FLOOR = 0.02f

/** The margin kept around the cut, as a fraction of its size: the refined edge may reach a little further. */
private const val MARGIN = 0.02f

/** A sticker's pixels, and the part of the photo they came from as fractions of it. */
class StickerCut(val pixels: PixelBuffer, val bounds: CutoutBox)

/** Where the cut has something, as fractions of the photo, with a margin; null when it has nothing. */
fun cutBounds(alpha: FloatArray, width: Int, height: Int): CutoutBox? {
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) for (x in 0 until width) {
        if (alpha[y * width + x] <= ALPHA_FLOOR) continue
        left = min(left, x)
        right = max(right, x)
        top = min(top, y)
        bottom = max(bottom, y)
    }
    if (right < 0) return null
    val padX = max(2f, (right - left + 1) * MARGIN)
    val padY = max(2f, (bottom - top + 1) * MARGIN)
    return CutoutBox(
        ((left - padX) / width).coerceIn(0f, 1f),
        ((top - padY) / height).coerceIn(0f, 1f),
        ((right + 1 + padX) / width).coerceIn(0f, 1f),
        ((bottom + 1 + padY) / height).coerceIn(0f, 1f),
    )
}

/**
 * The shortest long side to decode a [photoWidth] × [photoHeight]-shaped photo at so that [bounds] comes out
 * at [STICKER_MAX_EDGE] — decoding the whole of a 50-megapixel photo for a sticker a tenth of it would be
 * memory spent for nothing.
 */
fun stickerDecodeSide(bounds: CutoutBox, photoWidth: Int, photoHeight: Int): Int {
    val longSide = max(photoWidth, photoHeight).toFloat()
    val cutLong = max(bounds.width * photoWidth, bounds.height * photoHeight) / longSide
    return ceil(STICKER_MAX_EDGE / cutLong.coerceAtLeast(1e-3f)).toInt().coerceAtMost(MAX_DECODE_SIDE)
}

private const val MAX_DECODE_SIDE = 16384

/**
 * Cuts the sticker out of [full] — the photo with its recipe, at any resolution — with [alpha], the cut
 * worked out on the screen's copy of it ([alphaWidth] × [alphaHeight], already cleaned: see [cutoutAlpha]).
 * The edge is laid on the full photo's own edges; null when the cut has nothing.
 */
fun cutSticker(full: PixelBuffer, alpha: FloatArray, alphaWidth: Int, alphaHeight: Int): StickerCut? {
    val clean = alpha
    val bounds = cutBounds(clean, alphaWidth, alphaHeight) ?: return null
    val (fx0, fy0, fx1, fy1) = bounds.pixels(full.width, full.height).toList()
    var photo = crop(full, fx0, fy0, fx1, fy1)
    val scale = STICKER_MAX_EDGE.toFloat() / max(photo.width, photo.height)
    if (scale < 1f) photo = scaleDown(photo, max(1, (photo.width * scale).roundToInt()), max(1, (photo.height * scale).roundToInt()))
    // The same part of the screen's alpha, as the prior the filter starts from.
    val (ax0, ay0, ax1, ay1) = bounds.pixels(alphaWidth, alphaHeight).toList()
    val priorWidth = ax1 - ax0
    val priorHeight = ay1 - ay0
    val prior = FloatArray(priorWidth * priorHeight) { i -> clean[(ay0 + i / priorWidth) * alphaWidth + ax0 + i % priorWidth] }
    val refined = refineAlpha(prior, priorWidth, priorHeight, photo)
    for (i in photo.pixels.indices) {
        val a = (refined[i] * 255f).roundToInt().coerceIn(0, 255)
        photo.pixels[i] = if (a == 0) 0 else (a shl 24) or (photo.pixels[i] and 0xffffff)
    }
    return StickerCut(photo, bounds)
}

private fun crop(source: PixelBuffer, x0: Int, y0: Int, x1: Int, y1: Int): PixelBuffer {
    val out = PixelBuffer(x1 - x0, y1 - y0)
    source.getPixels(out.pixels, 0, out.width, x0, y0, out.width, out.height)
    return out
}

/** An area average, each output pixel the mean of the source pixels it covers. */
private fun scaleDown(source: PixelBuffer, width: Int, height: Int): PixelBuffer {
    val out = PixelBuffer(width, height)
    val sx = source.width.toDouble() / width
    val sy = source.height.toDouble() / height
    for (y in 0 until height) {
        val top = floor(y * sy).toInt()
        val bottom = min(source.height, max(top + 1, floor((y + 1) * sy).toInt()))
        for (x in 0 until width) {
            val left = floor(x * sx).toInt()
            val right = min(source.width, max(left + 1, floor((x + 1) * sx).toInt()))
            var a = 0L
            var r = 0L
            var g = 0L
            var b = 0L
            for (py in top until bottom) for (px in left until right) {
                val p = source.pixels[py * source.width + px]
                a += p ushr 24
                r += (p shr 16) and 0xff
                g += (p shr 8) and 0xff
                b += p and 0xff
            }
            val n = (bottom - top) * (right - left)
            out.pixels[y * width + x] = ((a / n).toInt() shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        }
    }
    return out
}

/**
 * Where the sticker goes on the page: over the part of the photo it was cut from, as the element showed it.
 *
 * [element] is the photo element's transform and [crop] its framing; [photoAspect] the photo's, with its
 * recipe; [pageAspect] the page's. The sticker keeps the element's rotation and mirroring, and its box is
 * the cut's, so it shows whole whatever part the element's framing had hidden.
 */
fun stickerTransform(element: ElementTransform, crop: PlacementCrop, photoAspect: Float, pageAspect: Float, cut: CutoutBox): ElementTransform {
    val bounds = element.bounds
    // In page-height units: the page is pageAspect wide and 1 tall.
    val boxWidth = bounds.width * pageAspect
    val boxHeight = bounds.height
    val image = placementImageRect(photoAspect, 1f, boxWidth, boxHeight, crop)
    val left = image.left + cut.left * image.width
    val top = image.top + cut.top * image.height
    val width = cut.width * image.width
    val height = cut.height * image.height
    // The cut's centre from the box's, mirrored and turned as the element is.
    var dx = left + width / 2f - boxWidth / 2f
    var dy = top + height / 2f - boxHeight / 2f
    if (element.mirrorHorizontal) dx = -dx
    if (element.mirrorVertical) dy = -dy
    val angle = Math.toRadians(element.rotationDegrees.toDouble())
    val turnedX = (dx * cos(angle) - dy * sin(angle)).toFloat()
    val turnedY = (dx * sin(angle) + dy * cos(angle)).toFloat()
    val centreX = bounds.x + (boxWidth / 2f + turnedX) / pageAspect
    val centreY = bounds.y + boxHeight / 2f + turnedY
    val pageWidth = width / pageAspect
    return element.copy(bounds = NormalizedRect(centreX - pageWidth / 2f, centreY - height / 2f, pageWidth, height))
}
