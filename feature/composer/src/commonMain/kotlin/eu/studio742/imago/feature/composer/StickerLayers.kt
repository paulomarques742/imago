package eu.studio742.imago.feature.composer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.drawscope.DrawScope
import coil3.Image
import coil3.toBitmap
import eu.studio742.imago.core.composition.CompositionElement
import eu.studio742.imago.core.composition.PlacementCrop
import eu.studio742.imago.core.composition.StickerEffects
import eu.studio742.imago.core.render.PixelBuffer
import eu.studio742.imago.core.render.toPixelBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The silhouettes and effect layers already worked out, shared by the stage, the miniatures and the exports.
 *
 * The silhouette is read once per image; the layer once per size, crop and effects, so a page full of the same
 * sticker, or every frame of a video, costs one of each.
 */
internal object StickerLayerCache {
    private class Read(val alpha: StickerAlpha?)

    private data class LayerKey(
        val alpha: StickerAlpha,
        val boxWidth: Int,
        val boxHeight: Int,
        val crop: PlacementCrop,
        val effects: StickerEffects,
        val unit: Float,
    )

    private val alphas = object : LinkedHashMap<Any, Read>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, Read>?) = size > MAX_ALPHAS
    }
    private val layers = object : LinkedHashMap<LayerKey, StickerLayerImage?>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LayerKey, StickerLayerImage?>?) = size > MAX_LAYERS
    }

    /** The silhouette of the image known by [source], a key that changes when the image does. */
    fun alpha(source: Any, pixels: () -> PixelBuffer?): StickerAlpha? {
        synchronized(alphas) { alphas[source] }?.let { return it.alpha }
        val read = Read(pixels()?.let(::stickerAlphaOf))
        synchronized(alphas) { alphas[source] = read }
        return read.alpha
    }

    fun layer(alpha: StickerAlpha, boxWidth: Float, boxHeight: Float, crop: PlacementCrop, effects: StickerEffects, unit: Float): StickerLayerImage? {
        val key = LayerKey(alpha, boxWidth.roundToInt(), boxHeight.roundToInt(), crop, effects, unit)
        synchronized(layers) { if (layers.containsKey(key)) return layers[key] }
        val layer = stickerLayer(alpha, key.boxWidth.toFloat(), key.boxHeight.toFloat(), crop, effects, unit)?.let(::StickerLayerImage)
        synchronized(layers) { layers[key] = layer }
        return layer
    }

    private const val MAX_ALPHAS = 16
    private const val MAX_LAYERS = 32
}

/**
 * The effects layer of a photo [element] shown from [image] in a [boxWidth] × [boxHeight] box, worked out away
 * from the main thread. While a new size is worked out the previous layer stays — its place is in fractions
 * of the box, so it follows a resize, only a little soft.
 */
@Composable
internal fun rememberStickerLayer(image: Image?, element: CompositionElement.Photo, boxWidth: Float, boxHeight: Float, unit: Float): StickerLayerImage? {
    val effects = element.sticker
    val alpha by produceState<StickerAlpha?>(null, image, effects.isEmpty) {
        if (image == null || effects.isEmpty) return@produceState
        value = withContext(Dispatchers.Default) {
            // A string, and not the image: the cache must not keep bitmaps alive.
            val key = "${element.media.assetId}|${element.recipe.recipe.updatedAt}|${image.width}x${image.height}"
            StickerLayerCache.alpha(key) { runCatching { image.toBitmap().toPixelBuffer() }.getOrNull() }
        }
    }
    val layer by produceState<StickerLayerImage?>(null, alpha, boxWidth.roundToInt(), boxHeight.roundToInt(), element.crop, effects, unit) {
        val silhouette = alpha
        if (silhouette == null || effects.isEmpty) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) { StickerLayerCache.layer(silhouette, boxWidth, boxHeight, element.crop, effects, unit) }
    }
    return layer
}

/** What [compositionFrameDecoration] draws a photo's effects with, or null when it has none to draw. */
internal fun CompositionElement.Photo.stickerDrawing(layer: StickerLayerImage?, unit: Float): (DrawScope.() -> Unit)? {
    if (layer == null || sticker.isEmpty) return null
    return {
        drawStickerEffects(layer, sticker, unit, transform.rotationDegrees, transform.mirrorHorizontal, transform.mirrorVertical)
    }
}
