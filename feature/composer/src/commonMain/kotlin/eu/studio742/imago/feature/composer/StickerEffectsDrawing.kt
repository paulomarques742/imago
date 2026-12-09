package eu.studio742.imago.feature.composer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import eu.studio742.imago.core.composition.StickerEffects
import eu.studio742.imago.core.render.toImageBitmap
import kotlin.math.cos
import kotlin.math.sin

/**
 * A [StickerLayer] with the bitmap it is drawn from. The bitmap is made once, on first use, so a layer kept
 * in a cache is uploaded once however many frames draw it.
 */
class StickerLayerImage(val layer: StickerLayer) {
    val image: ImageBitmap by lazy { layer.pixels.toImageBitmap() }
}

/**
 * Draws [effects] behind a photo, in the element's own box — the scope's size — already turned and mirrored
 * as the element is. The shadow falls the same way on the page whatever the element's [rotationDegrees] and
 * mirroring, as the light does not turn with it.
 *
 * Every platform draws through here, the stage, the miniatures and both exports, so they all agree.
 */
internal fun DrawScope.drawStickerEffects(
    layer: StickerLayerImage,
    effects: StickerEffects,
    unit: Float,
    rotationDegrees: Float = 0f,
    mirrorHorizontal: Boolean = false,
    mirrorVertical: Boolean = false,
) {
    val raster = layer.layer
    if (effects.shadowRadius > 0f || effects.shadowDistance > 0f) {
        val distance = effects.shadowDistance.coerceAtLeast(0f) * unit
        val angle = Math.toRadians(effects.shadowAngleDegrees.toDouble())
        val pageX = distance * cos(angle).toFloat()
        val pageY = distance * sin(angle).toFloat()
        // Back from the page into the element: undo the turn, then the mirroring.
        val back = Math.toRadians(-rotationDegrees.toDouble())
        var x = (pageX * cos(back) - pageY * sin(back)).toFloat()
        var y = (pageX * sin(back) + pageY * cos(back)).toFloat()
        if (mirrorHorizontal) x = -x
        if (mirrorVertical) y = -y
        drawChannel(layer, CHANNEL_SHADOW, effects.shadowArgb, 1f, 0f, Offset(x, y))
    }
    if (effects.glowRadius > 0f) drawChannel(layer, CHANNEL_GLOW, effects.glowArgb, effects.glowStrength.coerceAtLeast(0f), 0f)
    if (effects.outlineWidth > 0f) {
        // The field is soft across its edge; the cut at half makes that edge one pixel of the box wide.
        val sharpness = (raster.outlineEdge * raster.width * size.width / raster.pixels.width).coerceAtLeast(1f)
        drawChannel(layer, CHANNEL_OUTLINE, effects.outlineArgb, sharpness, .5f - .5f * sharpness)
    }
}

private const val CHANNEL_OUTLINE = 0
private const val CHANNEL_SHADOW = 1
private const val CHANNEL_GLOW = 2

/**
 * Draws one channel of the layer as the alpha of [argb]: alpha = channel × [slope] + [offset], clamped. The
 * raster is opaque, so its channels come through filtering and scaling untouched by premultiplication.
 */
private fun DrawScope.drawChannel(layer: StickerLayerImage, channel: Int, argb: Long, slope: Float, offset: Float, shift: Offset = Offset.Zero) {
    val raster = layer.layer
    val red = (argb shr 16 and 255).toFloat()
    val green = (argb shr 8 and 255).toFloat()
    val blue = (argb and 255).toFloat()
    val opacity = (argb ushr 24 and 255) / 255f
    val matrix = FloatArray(20)
    matrix[4] = red
    matrix[9] = green
    matrix[14] = blue
    matrix[15 + channel] = slope
    matrix[19] = offset * 255f
    val boxWidth = size.width
    val boxHeight = size.height
    translate(raster.left * boxWidth + shift.x, raster.top * boxHeight + shift.y) {
        scale(raster.width * boxWidth / raster.pixels.width, raster.height * boxHeight / raster.pixels.height, pivot = Offset.Zero) {
            drawImage(layer.image, alpha = opacity, colorFilter = ColorFilter.colorMatrix(ColorMatrix(matrix)))
        }
    }
}
