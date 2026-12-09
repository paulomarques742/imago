package eu.studio742.imago.feature.composer

import eu.studio742.imago.core.composition.PlacementCrop
import eu.studio742.imago.core.composition.STICKER_BLUR_REACH
import eu.studio742.imago.core.composition.StickerEffects
import eu.studio742.imago.core.composition.placementImageRect
import eu.studio742.imago.core.render.PixelBuffer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The long side a photo's transparency is read at for the effects. The stage loads its photos at this size,
 * and an export reduces to it too, so both work out the same silhouette.
 */
const val STICKER_ALPHA_EDGE = 1024

/**
 * The long side of the effects' raster. The outline's edge does not depend on it — it is drawn from a smooth
 * field with a threshold, so it stays sharp when enlarged — but how finely it follows the silhouette does.
 */
const val STICKER_FIELD_EDGE = 640

/** A photo's transparency, from 0 to 1, reduced to at most [STICKER_ALPHA_EDGE] on its long side. */
class StickerAlpha(val width: Int, val height: Int, val alpha: FloatArray)

/**
 * The transparency of [pixels], area-averaged down to [maxEdge]; null when the photo has none, as then it has
 * no silhouette other than its box and the frame's border and shadow are the tools for that.
 */
fun stickerAlphaOf(pixels: PixelBuffer, maxEdge: Int = STICKER_ALPHA_EDGE): StickerAlpha? {
    if (pixels.pixels.all { it ushr 24 == 255 }) return null
    val scale = min(1f, maxEdge.toFloat() / max(pixels.width, pixels.height))
    val width = max(1, (pixels.width * scale).roundToInt())
    val height = max(1, (pixels.height * scale).roundToInt())
    val sx = pixels.width.toDouble() / width
    val sy = pixels.height.toDouble() / height
    val out = FloatArray(width * height)
    for (y in 0 until height) {
        val top = floor(y * sy).toInt()
        val bottom = min(pixels.height, max(top + 1, floor((y + 1) * sy).toInt()))
        for (x in 0 until width) {
            val left = floor(x * sx).toInt()
            val right = min(pixels.width, max(left + 1, floor((x + 1) * sx).toInt()))
            var sum = 0
            for (py in top until bottom) for (px in left until right) sum += pixels.pixels[py * pixels.width + px] ushr 24
            out[y * width + x] = sum / (255f * (bottom - top) * (right - left))
        }
    }
    return StickerAlpha(width, height, out)
}

/**
 * The effects of one photo, ready to draw: an opaque raster that keeps the outline's field in red, the shadow
 * in green and the glow in blue, each tinted with its colour when drawn.
 *
 * Where it goes is kept as fractions of the element's box, so a layer worked out for one size can still be
 * drawn, a little soft, while the one for the next size is on its way.
 */
class StickerLayer(
    val pixels: PixelBuffer,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    /**
     * How many of its own pixels the outline's field takes to go from empty to full at its edge. Drawing cuts
     * it steeply enough for that edge to be one pixel wide on screen, however much the raster is enlarged.
     */
    val outlineEdge: Float,
)

/**
 * Works out [effects] for a photo with transparency [alpha], drawn in a [boxWidth] × [boxHeight] box with
 * [crop], on a page where a [unit] is one pixel of a page 1080 wide. Null when there is nothing to draw.
 *
 * The outline does not copy the silhouette: it is the silhouette widened by its thickness, so its line is round
 * and continuous, and then closed, so the narrow recesses fill up — between an arm and the body, between
 * fingers. [StickerEffects.smoothness] is how wide a recess fills. A blur and a cut at half did the same in
 * corners, but wore away the tips of thin parts, which were left without an outline. The shadow and the glow are the
 * silhouette with its outline, blurred.
 */
fun stickerLayer(
    alpha: StickerAlpha,
    boxWidth: Float,
    boxHeight: Float,
    crop: PlacementCrop,
    effects: StickerEffects,
    unit: Float,
    maxEdge: Int = STICKER_FIELD_EDGE,
): StickerLayer? {
    if (effects.isEmpty || boxWidth <= 0f || boxHeight <= 0f) return null
    val image = placementImageRect(alpha.width.toFloat(), alpha.height.toFloat(), boxWidth, boxHeight, crop)
    // The part of the photo the box shows: what the box hides has no outline either.
    val visibleLeft = max(0f, image.left)
    val visibleTop = max(0f, image.top)
    val visibleRight = min(boxWidth, image.left + image.width)
    val visibleBottom = min(boxHeight, image.top + image.height)
    if (visibleRight <= visibleLeft || visibleBottom <= visibleTop) return null
    val outline = effects.outlineWidth.coerceAtLeast(0f) * unit
    val closing = effects.smoothness.coerceIn(0f, 1f) * outline * STICKER_CLOSING
    val shadowSigma = effects.shadowRadius.coerceAtLeast(0f) * unit / 2f
    val glowSigma = effects.glowRadius.coerceAtLeast(0f) * unit / 2f
    // The closing widens past the outline before shrinking back, and needs the room to.
    val margin = outline + max(closing, STICKER_BLUR_REACH * max(shadowSigma, glowSigma)) + 2f
    val left = visibleLeft - margin
    val top = visibleTop - margin
    val regionWidth = visibleRight - visibleLeft + margin * 2f
    val regionHeight = visibleBottom - visibleTop + margin * 2f
    // Field pixels per box pixel.
    val f = min(1f, maxEdge / max(regionWidth, regionHeight))
    val width = max(1, ceil(regionWidth * f).toInt())
    val height = max(1, ceil(regionHeight * f).toInt())

    val silhouette = FloatArray(width * height)
    for (y in 0 until height) {
        val by = top + (y + .5f) / f
        if (by < visibleTop || by >= visibleBottom) continue
        val v = (by - image.top) / image.height * alpha.height - .5f
        for (x in 0 until width) {
            val bx = left + (x + .5f) / f
            if (bx < visibleLeft || bx >= visibleRight) continue
            silhouette[y * width + x] = alpha.sample((bx - image.left) / image.width * alpha.width - .5f, v)
        }
    }

    // The outline's field: one where the outline is, zero where it is not, with a pixel's edge between.
    var outlineField: FloatArray? = null
    if (outline > 0f) {
        val reach = outline * f
        val distance = distanceToInside(silhouette, width, height)
        val close = closing * f
        outlineField = if (close < .5f) {
            FloatArray(silhouette.size) { (reach - distance[it] + .5f).coerceIn(0f, 1f) }
        } else {
            // A closing: widen past the outline by the closing's radius, then shrink back by it. Where a disc
            // of that radius fits, the outline is the silhouette widened by its thickness, exactly; where it
            // does not — a recess, a gap between fingers — what was filled stays filled.
            val outside = FloatArray(silhouette.size) { if (distance[it] <= reach + close) 0f else 1f }
            val depth = distanceToInside(outside, width, height)
            FloatArray(silhouette.size) { (depth[it] - close + .5f).coerceIn(0f, 1f) }
        }
    }
    // Both ways the field goes from empty to full in one of its pixels.
    val edge = 1f
    val body = outlineField?.let { field ->
        FloatArray(silhouette.size) { max(silhouette[it], (edge * (field[it] - .5f) + .5f).coerceIn(0f, 1f)) }
    } ?: silhouette
    val shadow = if (effects.shadowRadius > 0f || effects.shadowDistance > 0f) gaussianBlur(body, width, height, shadowSigma * f) else null
    val glow = if (effects.glowRadius > 0f) gaussianBlur(body, width, height, glowSigma * f) else null

    val pixels = PixelBuffer(width, height)
    for (i in pixels.pixels.indices) {
        pixels.pixels[i] = (0xFF shl 24) or (outlineField.channel(i) shl 16) or (shadow.channel(i) shl 8) or glow.channel(i)
    }
    return StickerLayer(
        pixels,
        left = left / boxWidth,
        top = top / boxHeight,
        width = width / f / boxWidth,
        height = height / f / boxHeight,
        outlineEdge = edge,
    )
}

/**
 * The closing's radius at full smoothness, in outline widths. The outline's two sides already fill a recess up
 * to twice its width; the closing adds twice its radius, so at full smoothness a recess up to five widths fills.
 */
private const val STICKER_CLOSING = 1.5f

private fun FloatArray?.channel(index: Int): Int = if (this == null) 0 else (this[index] * 255f).roundToInt().coerceIn(0, 255)

/** Bilinear, zero outside the photo. */
private fun StickerAlpha.sample(x: Float, y: Float): Float {
    val x0 = floor(x).toInt()
    val y0 = floor(y).toInt()
    val fx = x - x0
    val fy = y - y0
    fun at(px: Int, py: Int) = if (px < 0 || py < 0 || px >= width || py >= height) 0f else alpha[py * width + px]
    val top = at(x0, y0) * (1 - fx) + at(x0 + 1, y0) * fx
    val bottom = at(x0, y0 + 1) * (1 - fx) + at(x0 + 1, y0 + 1) * fx
    return top * (1 - fy) + bottom * fy
}

/**
 * The distance from each pixel to the nearest one at least half opaque, in pixels: the exact Euclidean
 * transform of Felzenszwalb and Huttenlocher, a column pass and a row pass of lower envelopes of parabolas.
 */
internal fun distanceToInside(alpha: FloatArray, width: Int, height: Int): FloatArray {
    val far = 1e20
    val squared = DoubleArray(alpha.size) { if (alpha[it] >= .5f) 0.0 else far }
    val size = max(width, height)
    val line = DoubleArray(size)
    val out = DoubleArray(size)
    val hull = IntArray(size)
    val bounds = DoubleArray(size + 1)
    for (x in 0 until width) {
        for (y in 0 until height) line[y] = squared[y * width + x]
        lowerEnvelope(line, height, out, hull, bounds)
        for (y in 0 until height) squared[y * width + x] = out[y]
    }
    for (y in 0 until height) {
        for (x in 0 until width) line[x] = squared[y * width + x]
        lowerEnvelope(line, width, out, hull, bounds)
        for (x in 0 until width) squared[y * width + x] = out[x]
    }
    return FloatArray(alpha.size) { sqrt(squared[it]).toFloat() }
}

private fun lowerEnvelope(f: DoubleArray, n: Int, out: DoubleArray, v: IntArray, z: DoubleArray) {
    fun intersection(q: Int, p: Int) = ((f[q] + q.toDouble() * q) - (f[p] + p.toDouble() * p)) / (2.0 * q - 2.0 * p)
    var k = 0
    v[0] = 0
    z[0] = Double.NEGATIVE_INFINITY
    z[1] = Double.POSITIVE_INFINITY
    for (q in 1 until n) {
        var s = intersection(q, v[k])
        while (s <= z[k]) {
            k--
            s = intersection(q, v[k])
        }
        k++
        v[k] = q
        z[k] = s
        z[k + 1] = Double.POSITIVE_INFINITY
    }
    k = 0
    for (q in 0 until n) {
        while (z[k + 1] < q) k++
        val d = (q - v[k]).toDouble()
        out[q] = d * d + f[v[k]]
    }
}

/**
 * A Gaussian blur of standard deviation [sigma], approximated by three box blurs (Kovesi's widths). Outside
 * the raster counts as empty. Below a third of a pixel it is a copy.
 */
internal fun gaussianBlur(values: FloatArray, width: Int, height: Int, sigma: Float): FloatArray {
    if (sigma < 1f / 3f) return values.copyOf()
    var current = values.copyOf()
    var scratch = FloatArray(values.size)
    for (radius in boxRadii(sigma)) {
        if (radius == 0) continue
        boxPass(current, scratch, width, height, radius, horizontal = true)
        boxPass(scratch, current, width, height, radius, horizontal = false)
    }
    return current
}

private fun boxRadii(sigma: Float): IntArray {
    val ideal = sqrt(12.0 * sigma * sigma / 3 + 1)
    var lower = floor(ideal).toInt()
    if (lower % 2 == 0) lower--
    val upper = lower + 2
    val m = ((12.0 * sigma * sigma - 3.0 * lower * lower - 12.0 * lower - 9.0) / (-4.0 * lower - 4.0)).roundToInt()
    return IntArray(3) { ((if (it < m) lower else upper) - 1) / 2 }
}

private fun boxPass(source: FloatArray, target: FloatArray, width: Int, height: Int, radius: Int, horizontal: Boolean) {
    val lines = if (horizontal) height else width
    val length = if (horizontal) width else height
    val step = if (horizontal) 1 else width
    val scale = 1f / (2 * radius + 1)
    for (line in 0 until lines) {
        val start = if (horizontal) line * width else line
        fun at(i: Int) = if (i < 0 || i >= length) 0f else source[start + i * step]
        var sum = 0f
        for (i in -radius..radius) sum += at(i)
        for (i in 0 until length) {
            target[start + i * step] = sum * scale
            sum += at(i + radius + 1) - at(i - radius)
        }
    }
}
