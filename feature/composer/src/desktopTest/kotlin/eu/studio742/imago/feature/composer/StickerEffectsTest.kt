package eu.studio742.imago.feature.composer

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import eu.studio742.imago.core.composition.CompositionBackground
import eu.studio742.imago.core.composition.CompositionElement
import eu.studio742.imago.core.composition.CompositionPage
import eu.studio742.imago.core.composition.CompositionProject
import eu.studio742.imago.core.composition.ElementTransform
import eu.studio742.imago.core.composition.MediaReference
import eu.studio742.imago.core.composition.NormalizedRect
import eu.studio742.imago.core.composition.PageFormat
import eu.studio742.imago.core.composition.PhotoRecipeSnapshot
import eu.studio742.imago.core.composition.PlacementCrop
import eu.studio742.imago.core.composition.StickerEffects
import eu.studio742.imago.core.composition.paintedBounds
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.render.PixelBuffer
import eu.studio742.imago.core.render.encodePng
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NOW = "2026-12-08T10:00:00Z"

class StickerEffectsTest {
    /** A [size] × [size] alpha, opaque where [inside] says. */
    private fun alpha(size: Int, inside: (Int, Int) -> Boolean) =
        StickerAlpha(size, size, FloatArray(size * size) { if (inside(it % size, it / size)) 1f else 0f })

    private fun red(layer: StickerLayer, x: Int, y: Int) = layer.pixels.pixels[y * layer.pixels.width + x] shr 16 and 255

    // --- the silhouette ---------------------------------------------------------------------------

    @Test
    fun anOpaquePhotoHasNoSilhouette() {
        assertNull(stickerAlphaOf(PixelBuffer(4, 4, IntArray(16) { 0xFF336699.toInt() })))
        val half = stickerAlphaOf(PixelBuffer(2, 1, intArrayOf(0xFF000000.toInt(), 0x00000000)))
        assertEquals(1f, checkNotNull(half).alpha[0], 0f)
        assertEquals(0f, half.alpha[1], 0f)
    }

    @Test
    fun aLargePhotoIsReadAtTheStagesSize() {
        val read = checkNotNull(stickerAlphaOf(PixelBuffer(4096, 2048, IntArray(4096 * 2048)), maxEdge = 1024))
        assertEquals(1024, read.width)
        assertEquals(512, read.height)
    }

    @Test
    fun theDistanceTransformIsExact() {
        val random = Random(7)
        val width = 23
        val height = 17
        val mask = FloatArray(width * height) { if (random.nextFloat() < .08f) 1f else 0f }
        val distance = distanceToInside(mask, width, height)
        for (y in 0 until height) for (x in 0 until width) {
            var best = Float.MAX_VALUE
            for (q in mask.indices) if (mask[q] >= .5f) {
                val dx = (q % width - x).toFloat()
                val dy = (q / width - y).toFloat()
                best = minOf(best, sqrt(dx * dx + dy * dy))
            }
            assertEquals("at $x,$y", best, distance[y * width + x], 1e-3f)
        }
    }

    @Test
    fun theBlurKeepsWhatItSpreads() {
        val size = 41
        val dot = FloatArray(size * size).also { it[20 * size + 20] = 1f }
        val blurred = gaussianBlur(dot, size, size, 3f)
        assertEquals(1f, blurred.sum(), 1e-3f)
        // The spread is the sigma asked for, within what three boxes can do.
        var variance = 0f
        for (x in 0 until size) variance += blurred[20 * size + x] / blurred.slice(20 * size until 21 * size).sum() * (x - 20f) * (x - 20f)
        assertEquals(3f, sqrt(variance), .3f)
    }

    // --- smoothness ------------------------------------------------------------------------------------

    /** A 60-pixel square from 10 to 50 with a slot [slot] pixels wide cut from its top down to 35. */
    private fun notched(slot: Int) = alpha(60) { x, y ->
        x in 10 until 50 && y in 10 until 50 && !(y < 35 && x >= 30 - slot / 2 && x < 30 - slot / 2 + slot)
    }

    private fun outlineAt(silhouette: StickerAlpha, x: Int, y: Int, effects: StickerEffects): Int {
        val layer = checkNotNull(stickerLayer(silhouette, 60f, 60f, PlacementCrop(), effects, unit = 1f))
        // One field pixel per box pixel here; the field starts where the layer does.
        val left = Math.round(-layer.left * 60f)
        val top = Math.round(-layer.top * 60f)
        return red(layer, x + left, y + top)
    }

    @Test
    fun aRecessNarrowerThanTheOutlineFillsUp() {
        val effects = StickerEffects(outlineWidth = 4f, smoothness = .5f)
        assertTrue(outlineAt(notched(3), 30, 20, effects) > 128)
    }

    @Test
    fun aRecessWiderThanTheOutlineStaysOpen() {
        val effects = StickerEffects(outlineWidth = 4f, smoothness = .5f)
        assertTrue(outlineAt(notched(24), 30, 20, effects) < 128)
    }

    @Test
    fun moreSmoothnessFillsWiderRecesses() {
        // Eleven pixels: wider than the outline's two sides, so only the rounding can close it.
        val slot = notched(11)
        assertTrue(outlineAt(slot, 30, 20, StickerEffects(outlineWidth = 4f, smoothness = 0f)) < 128)
        assertTrue(outlineAt(slot, 30, 20, StickerEffects(outlineWidth = 4f, smoothness = 1f)) > 128)
    }

    @Test
    fun theTipOfAThinPartKeepsItsOutlineHoweverSmooth() {
        // An arm two pixels thick, ending at 40: the outline must still go round its end.
        val arm = alpha(60) { x, y -> x in 10 until 40 && y in 29 until 31 }
        for (smoothness in listOf(0f, .5f, 1f)) {
            val effects = StickerEffects(outlineWidth = 6f, smoothness = smoothness)
            assertTrue("at $smoothness", outlineAt(arm, 44, 30, effects) > 128)
            assertTrue("at $smoothness", outlineAt(arm, 48, 30, effects) < 128)
        }
    }

    @Test
    fun theOutlineGoesAroundAtItsWidth() {
        val square = alpha(60) { x, y -> x in 20 until 40 && y in 20 until 40 }
        val effects = StickerEffects(outlineWidth = 6f, smoothness = 0f)
        assertTrue(outlineAt(square, 43, 30, effects) > 128)
        assertTrue(outlineAt(square, 49, 30, effects) < 128)
    }

    // --- the layer --------------------------------------------------------------------------------------

    @Test
    fun noEffectsNoLayer() {
        assertNull(stickerLayer(alpha(10) { _, _ -> true }, 10f, 10f, PlacementCrop(), StickerEffects(), 1f))
    }

    @Test
    fun theLayerReachesAsFarAsTheEffectsDo() {
        val effects = StickerEffects(outlineWidth = 5f, shadowRadius = 10f)
        val layer = checkNotNull(stickerLayer(alpha(100) { _, _ -> true }, 100f, 100f, PlacementCrop(), effects, 1f))
        // Outline, then three sigmas of a blur of radius 10, then two pixels to spare.
        assertEquals(-(5f + 15f + 2f) / 100f, layer.left, 1e-4f)
        assertTrue(layer.width * 100f >= 100f + 2 * 22f)
    }

    @Test
    fun theEffectsCountInThePaintedBounds() {
        val photo = photo(StickerEffects(glowRadius = 20f))
        val plain = photo(StickerEffects())
        assertEquals(plain.transform.bounds, plain.paintedBounds(aspect = 1f))
        assertTrue(photo.paintedBounds(aspect = 1f).width > plain.paintedBounds(aspect = 1f).width)
    }

    // --- drawing ----------------------------------------------------------------------------------------

    private fun draw(width: Int, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): ImageBitmap {
        val image = ImageBitmap(width, width)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(width.toFloat(), width.toFloat()), block)
        return image
    }

    @Test
    fun theOutlineIsDrawnSharpInItsColour() {
        val square = alpha(40) { x, y -> x in 10 until 30 && y in 10 until 30 }
        val effects = StickerEffects(outlineWidth = 4f, outlineArgb = 0xFFFF0000, smoothness = 1f)
        val layer = StickerLayerImage(checkNotNull(stickerLayer(square, 40f, 40f, PlacementCrop(), effects, 1f)))
        // Drawn in a box three times larger than it was worked out for: the edge must still be about a pixel wide.
        val map = draw(120) { drawStickerEffects(layer, effects, 1f) }.toPixelMap()
        val colour = map[60, 60 + 3 * 12]
        assertEquals(1f, colour.alpha, .01f)
        assertEquals(1f, colour.red, .01f)
        assertEquals(0f, colour.green, .01f)
        val ramp = (60 until 120).count { y -> map[60, y].alpha in .05f..0.95f }
        assertTrue("edge $ramp pixels wide", ramp <= 3)
    }

    @Test
    fun theShadowFallsTheSameWayOnThePageWhenTheElementTurns() {
        val dot = alpha(40) { x, y -> x in 18 until 22 && y in 18 until 22 }
        val effects = StickerEffects(shadowDistance = 10f, shadowAngleDegrees = 90f, shadowArgb = 0xFF000000)
        val layer = StickerLayerImage(checkNotNull(stickerLayer(dot, 40f, 40f, PlacementCrop(), effects, 1f)))
        // Not turned: below.
        val straight = draw(40) { drawStickerEffects(layer, effects, 1f) }.toPixelMap()
        assertTrue(straight[20, 30].alpha > .5f)
        assertTrue(straight[30, 20].alpha < .1f)
        // Turned a quarter clockwise, the element's right is the page's down, so the shadow goes right in it.
        val turned = draw(40) { drawStickerEffects(layer, effects, 1f, rotationDegrees = 90f) }.toPixelMap()
        assertTrue(turned[30, 20].alpha > .5f)
        assertTrue(turned[20, 30].alpha < .1f)
    }

    // --- export -----------------------------------------------------------------------------------------

    private val recipe = EditRecipe(assetId = "sticker", originalChecksum = "sum", createdAt = NOW, updatedAt = NOW)

    private fun photo(effects: StickerEffects) = CompositionElement.Photo(
        id = "photo",
        transform = ElementTransform(NormalizedRect(.25f, .25f, .5f, .5f)),
        zIndex = 0,
        media = MediaReference("sticker", "sum", "sticker.png", "image/png", 100, 100),
        recipe = PhotoRecipeSnapshot(recipe),
        sticker = effects,
    )

    private fun render(effects: StickerEffects): java.awt.image.BufferedImage {
        val project = CompositionProject(
            id = "p", name = "P", format = PageFormat(400, 400, "square"),
            pages = listOf(CompositionPage("page-0", 0)), elements = listOf(photo(effects)),
            background = CompositionBackground.Solid(0xFF000000), createdAt = NOW, updatedAt = NOW,
        )
        // A white square in the middle fifth of a transparent photo.
        val png = PixelBuffer(100, 100, IntArray(10_000) { i -> if (i % 100 in 40 until 60 && i / 100 in 40 until 60) -1 else 0 }).encodePng()
        return ImageIO.read(ByteArrayInputStream(CompositionRenderer().render(project, 0, mapOf("sticker" to png))))
    }

    @Test
    fun theExportDrawsTheOutlineAroundTheSilhouetteNotTheBox() {
        // A unit is 400 / 1080 of a pixel: 27 units are 10 pixels.
        val image = render(StickerEffects(outlineWidth = 27f, outlineArgb = 0xFFFF0000, smoothness = 0f))
        // The photo's square runs from 180 to 220 on the page; the box from 100 to 300.
        assertEquals(0xFFFF0000.toInt(), image.getRGB(225, 200))
        assertEquals(0xFF000000.toInt(), image.getRGB(240, 200))
        assertEquals(0xFFFFFFFF.toInt(), image.getRGB(200, 200))
    }

    @Test
    fun withoutEffectsTheExportIsAsBefore() {
        val image = render(StickerEffects())
        assertEquals(0xFF000000.toInt(), image.getRGB(225, 200))
        assertEquals(0xFFFFFFFF.toInt(), image.getRGB(200, 200))
    }

    @Test
    fun aVideoFrameIsDrawnWithTheSameEffects() {
        val effects = StickerEffects(outlineWidth = 27f, outlineArgb = 0xFFFF0000, smoothness = 0f)
        val still = render(effects)
        val project = CompositionProject(
            id = "p", name = "P", format = PageFormat(400, 400, "square"),
            pages = listOf(CompositionPage("page-0", 0)), elements = listOf(photo(effects)),
            background = CompositionBackground.Solid(0xFF000000), createdAt = NOW, updatedAt = NOW,
        )
        val png = PixelBuffer(100, 100, IntArray(10_000) { i -> if (i % 100 in 40 until 60 && i / 100 in 40 until 60) -1 else 0 }).encodePng()
        val renderer = CompositionRenderer()
        // Two frames in a row through one renderer, at the video's exact size, as the encoder asks for them.
        repeat(2) {
            val frame = ImageIO.read(ByteArrayInputStream(renderer.render(project, 0, mapOf("sticker" to png), size = 400 to 400)))
            for (x in listOf(200, 225, 240)) assertEquals(still.getRGB(x, 200), frame.getRGB(x, 200))
        }
    }
}
