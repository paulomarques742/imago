package eu.studio742.imago.feature.composer

import eu.studio742.imago.core.composition.CompositionElement
import eu.studio742.imago.core.composition.CompositionPage
import eu.studio742.imago.core.composition.CompositionProject
import eu.studio742.imago.core.composition.ElementTransform
import eu.studio742.imago.core.composition.MediaReference
import eu.studio742.imago.core.composition.NormalizedRect
import eu.studio742.imago.core.composition.PageFormatPreset
import eu.studio742.imago.core.composition.PhotoRecipeSnapshot
import eu.studio742.imago.core.composition.PlacementCrop
import eu.studio742.imago.core.data.CompositionMediaRepository
import eu.studio742.imago.core.data.CompositionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import eu.studio742.imago.core.data.RecipeRepository
import eu.studio742.imago.core.data.SavedMedia
import eu.studio742.imago.core.ml.GeneratedMask
import eu.studio742.imago.core.ml.MaskModel
import eu.studio742.imago.core.ml.ModelSource
import eu.studio742.imago.core.ml.RgbImage
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.render.PixelBuffer
import eu.studio742.imago.core.render.decodePixels
import eu.studio742.imago.core.render.toSkiaBitmap
import eu.studio742.imago.feature.editor.EditorAsset
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val NOW = "2026-12-08T10:00:00Z"

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerStickerTest {
    @After fun tearDown() = Dispatchers.resetMain()

    // --- where the cut is, and how much to decode ---------------------------------------------

    @Test
    fun anEmptyCutHasNoBounds() {
        assertNull(cutBounds(FloatArray(100), 10, 10))
    }

    @Test
    fun theBoundsHoldTheCutWithAMargin() {
        val alpha = FloatArray(100 * 100).also { for (y in 40 until 60) for (x in 20 until 30) it[y * 100 + x] = 1f }
        val bounds = checkNotNull(cutBounds(alpha, 100, 100))
        assertTrue(bounds.left < 0.2f && bounds.left > 0.15f)
        assertTrue(bounds.right > 0.3f && bounds.right < 0.35f)
        assertTrue(bounds.top < 0.4f && bounds.bottom > 0.6f)
    }

    @Test
    fun aSmallCutAsksForMoreOfThePhoto() {
        val whole = stickerDecodeSide(CutoutBox.Whole, 4000, 3000)
        val fifth = stickerDecodeSide(CutoutBox(0f, 0f, 0.2f, 0.2f), 4000, 3000)
        val speck = stickerDecodeSide(CutoutBox(0f, 0f, 0.001f, 0.001f), 4000, 3000)
        assertEquals(STICKER_MAX_EDGE, whole)
        assertEquals(STICKER_MAX_EDGE * 5, fifth)
        // A tiny cut does not ask for a gigantic decode.
        assertEquals(16384, speck)
    }

    // --- the cut --------------------------------------------------------------------------------

    @Test
    fun theStickerIsThePhotoWithTheCutAsItsAlpha() {
        val full = PixelBuffer(200, 100).also { it.pixels.fill(0xff3366cc.toInt()) }
        val alpha = FloatArray(20 * 10).also { for (y in 2 until 8) for (x in 5 until 15) it[y * 20 + x] = 1f }
        val cut = checkNotNull(cutSticker(full, alpha, 20, 10))
        val pixels = cut.pixels
        // The middle of the cut is the photo, opaque; the margin is transparent.
        assertEquals(0xff3366cc.toInt(), pixels.pixels[(pixels.height / 2) * pixels.width + pixels.width / 2])
        assertEquals(0, pixels.pixels[0] ushr 24)
        // The cut spans x 5 to 15 of 20, with a margin of two pixels of the alpha each side.
        assertEquals(0.15f, cut.bounds.left, 0.001f)
        assertEquals(0.85f, cut.bounds.right, 0.001f)
    }

    @Test
    fun aLargeCutIsScaledToTheMaximum() {
        val full = PixelBuffer(STICKER_MAX_EDGE * 2, 100)
        val alpha = FloatArray(40 * 2) { 1f }
        val cut = checkNotNull(cutSticker(full, alpha, 40, 2))
        assertEquals(STICKER_MAX_EDGE, cut.pixels.width)
    }

    // --- where it goes on the page ------------------------------------------------------------

    private val square = ElementTransform(NormalizedRect(0.25f, 0.25f, 0.5f, 0.5f))

    @Test
    fun theStickerSitsOverThePartItCameFrom() {
        // A square photo in a square box on a square page: the photo fills the box exactly.
        val placed = stickerTransform(square, PlacementCrop(), 1f, 1f, CutoutBox(0.5f, 0f, 1f, 0.5f))
        assertEquals(NormalizedRect(0.5f, 0.25f, 0.25f, 0.25f), placed.bounds.rounded())
    }

    @Test
    fun theStickerTurnsWithTheElement() {
        val turned = square.copy(rotationDegrees = 180f)
        val placed = stickerTransform(turned, PlacementCrop(), 1f, 1f, CutoutBox(0.5f, 0f, 1f, 0.5f))
        // Half a turn takes the top right quarter to the bottom left.
        assertEquals(NormalizedRect(0.25f, 0.5f, 0.25f, 0.25f), placed.bounds.rounded())
        assertEquals(180f, placed.rotationDegrees, 0f)
    }

    @Test
    fun theStickerMirrorsWithTheElement() {
        val mirrored = square.copy(mirrorHorizontal = true)
        val placed = stickerTransform(mirrored, PlacementCrop(), 1f, 1f, CutoutBox(0.5f, 0f, 1f, 0.5f))
        assertEquals(NormalizedRect(0.25f, 0.25f, 0.25f, 0.25f), placed.bounds.rounded())
    }

    @Test
    fun aCutHiddenByTheFramingStillShowsWhole() {
        // A wide photo covering a square box: its sides are cropped, and a cut from the left edge sticks out.
        val placed = stickerTransform(square, PlacementCrop(), 2f, 1f, CutoutBox(0f, 0f, 0.25f, 1f))
        assertEquals(NormalizedRect(0f, 0.25f, 0.25f, 0.5f), placed.bounds.rounded())
    }

    private fun NormalizedRect.rounded() = NormalizedRect(r(x), r(y), r(width), r(height))
    private fun r(value: Float) = Math.round(value * 1000f) / 1000f

    // --- Apply ------------------------------------------------------------------------------------

    private class StickerMedia(private val fails: Boolean = false) : CompositionMediaRepository by FakeComposerRepos.FakeMedia {
        var saved: ByteArray? = null
        var source: String? = null
        override suspend fun saveSticker(png: File, fileName: String, sourceAssetId: String, createdAt: String): SavedMedia {
            if (fails) throw IOException("refused")
            saved = png.readBytes()
            source = sourceAssetId
            return SavedMedia("imago:new", "sum", fileName, png.length())
        }
    }

    private fun jpeg(width: Int, height: Int): File {
        val pixels = PixelBuffer(width, height).also { it.pixels.fill(0xff808080.toInt()) }
        val bytes = Image.makeFromBitmap(pixels.toSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, 95)!!.bytes
        return File.createTempFile("render-", ".jpg").also { it.writeBytes(bytes) }
    }

    private val model: (MaskModel, String, RgbImage) -> GeneratedMask = { _, _, _ ->
        // The middle of the photo is the subject.
        GeneratedMask(MaskModel.SUBJECT, 20, 20, ByteArray(400) { i -> if (i % 20 in 5 until 15 && i / 20 in 5 until 15) -1 else 0 })
    }

    private val source = object : ModelSource {
        override fun localPath(model: MaskModel) = "model.onnx"
        override fun download(model: MaskModel, progress: (Long, Long) -> Unit) = "model.onnx"
    }

    private val asset = EditorAsset("imago:photo", "sum", "beach.jpg", "url", "", NOW)
    private val recipe = EditRecipe(assetId = "imago:photo", originalChecksum = "sum", createdAt = NOW, updatedAt = NOW)

    private fun cutout(media: CompositionMediaRepository, render: EditedRenderer): ComposerCutoutViewModel {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        return ComposerCutoutViewModel(source, true, model, dispatcher, dispatcher, media, render).also {
            it.begin("imago:photo")
            it.photoLoaded("imago:photo", RgbImage(40, 40, IntArray(1600) { 0xff808080.toInt() }))
        }
    }

    @Test
    fun applyingSavesAPngWithTransparencyAndHandsBackTheSticker() {
        val media = StickerMedia()
        var applied: AppliedSticker? = null
        val cutout = cutout(media) { _, _ -> jpeg(400, 400) }
        cutout.apply(asset, recipe) { applied = it }
        val sticker = checkNotNull(applied)
        assertEquals("imago:new", sticker.media.assetId)
        assertEquals("image/png", sticker.media.mimeType)
        assertEquals("beach-sticker.png", sticker.media.fileName)
        assertEquals("imago:photo", media.source)
        val png = checkNotNull(decodePixels(checkNotNull(media.saved)))
        assertEquals(sticker.media.width, png.width.toLong())
        assertEquals(0, png.pixels[0] ushr 24)
        assertEquals(255, png.pixels[(png.height / 2) * png.width + png.width / 2] ushr 24)
        assertFalse(cutout.state.value.applying)
    }

    @Test
    fun aFailedSaveLeavesTheScreenOpenWithANotice() {
        var applied: AppliedSticker? = null
        val cutout = cutout(StickerMedia(fails = true)) { _, _ -> jpeg(100, 100) }
        cutout.apply(asset, recipe) { applied = it }
        assertNull(applied)
        assertNotNull(cutout.state.value.notice)
        assertFalse(cutout.state.value.applying)
    }

    @Test
    fun anEmptyCutIsNotApplied() {
        var rendered = false
        val cutout = cutout(StickerMedia()) { _, _ -> rendered = true; jpeg(100, 100) }
        cutout.setTool(CutoutTool.ERASE)
        cutout.setBrushSize(0.2f)
        // A zigzag over the whole subject, rows closer than the brush.
        val rows = (0..6).map { 0.2f + it * 0.1f }
        cutout.paint(rows.flatMapIndexed { i, y -> if (i % 2 == 0) listOf(0.2f, y, 0.8f, y) else listOf(0.8f, y, 0.2f, y) })
        cutout.apply(asset, recipe) { }
        assertFalse(rendered)
        assertNotNull(cutout.state.value.notice)
    }

    @Test
    fun withoutAPlaceToKeepItThereIsNoApply() {
        assertFalse(ComposerCutoutViewModel(source, true).canApply)
    }

    // --- the swap in the project ----------------------------------------------------------------

    @Test
    fun theStickerTakesThePhotosPlaceInOneUndoableEdit() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val photo = CompositionElement.Photo(
            id = "photo",
            transform = ElementTransform(NormalizedRect(0.1f, 0.1f, 0.5f, 0.5f), opacity = 0.8f),
            zIndex = 3,
            media = MediaReference("imago:photo", "sum", "beach.jpg", width = 100, height = 100),
            recipe = PhotoRecipeSnapshot(recipe),
            locked = false,
        )
        val projects = InMemoryProjects(
            CompositionProject(
                id = "p",
                name = "P",
                format = PageFormatPreset.STORY_9_16.format,
                pages = listOf(CompositionPage(id = "page-0", index = 0)),
                elements = listOf(photo),
                createdAt = NOW,
                updatedAt = NOW,
            ),
        )
        val recipes = object : RecipeRepository {
            override suspend fun get(assetId: String): EditRecipe? = null
            override suspend fun save(recipe: EditRecipe) = Unit
        }
        val fakes = FakeComposerRepos
        val viewModel = ComposerEditorViewModel(projects, fakes.templates, fakes.media, recipes, fakes.exports, fakes.brandKits)
        viewModel.open("p"); advanceUntilIdle()
        val media = MediaReference("imago:new", "new-sum", "beach-sticker.png", "image/png", 50, 50)
        viewModel.replaceWithSticker("photo", AppliedSticker(media, CutoutBox(0.25f, 0.25f, 0.75f, 0.75f), 1f))
        advanceUntilIdle()

        val sticker = viewModel.state.value.project!!.elements.single() as CompositionElement.Photo
        assertEquals("photo", sticker.id)
        assertEquals(media, sticker.media)
        assertEquals("imago:new", sticker.recipe.recipe.assetId)
        assertEquals(3, sticker.zIndex)
        assertEquals(0.8f, sticker.transform.opacity, 0f)
        assertEquals(PlacementCrop(), sticker.crop)
        assertEquals("photo", viewModel.state.value.selectedElementId)

        viewModel.undo(); advanceUntilIdle()
        assertEquals(photo.media, (viewModel.state.value.project!!.elements.single() as CompositionElement.Photo).media)
    }

    @Test
    fun aStickersEffectsAreOneUndoableEditEach() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val sticker = CompositionElement.Photo(
            id = "sticker",
            transform = ElementTransform(NormalizedRect(0.1f, 0.1f, 0.5f, 0.5f)),
            zIndex = 0,
            media = MediaReference("imago:new", "sum", "beach-sticker.png", "image/png", 50, 50),
            recipe = PhotoRecipeSnapshot(recipe),
        )
        val projects = InMemoryProjects(
            CompositionProject(
                id = "p",
                name = "P",
                format = PageFormatPreset.STORY_9_16.format,
                pages = listOf(CompositionPage(id = "page-0", index = 0)),
                elements = listOf(sticker),
                createdAt = NOW,
                updatedAt = NOW,
            ),
        )
        val recipes = object : RecipeRepository {
            override suspend fun get(assetId: String): EditRecipe? = null
            override suspend fun save(recipe: EditRecipe) = Unit
        }
        val fakes = FakeComposerRepos
        val viewModel = ComposerEditorViewModel(projects, fakes.templates, fakes.media, recipes, fakes.exports, fakes.brandKits)
        viewModel.open("p"); advanceUntilIdle()
        viewModel.selectElement("sticker")
        fun effects() = (viewModel.state.value.project!!.elements.single() as CompositionElement.Photo).sticker

        viewModel.setStickerOutline(500f)
        viewModel.setStickerOutlineColor(0xFFFF0000)
        viewModel.setStickerShadowDirection(400f)
        advanceUntilIdle()
        assertEquals(MAX_STICKER_OUTLINE, effects().outlineWidth, 0f)
        assertEquals(0xFFFF0000, effects().outlineArgb)
        assertEquals(360f, effects().shadowAngleDegrees, 0f)

        viewModel.undo(); viewModel.undo(); advanceUntilIdle()
        assertEquals(MAX_STICKER_OUTLINE, effects().outlineWidth, 0f)
        assertEquals(0xFFFFFFFF, effects().outlineArgb)
    }

    private class InMemoryProjects(vararg initial: CompositionProject) : CompositionRepository {
        private val stored = initial.associateBy { it.id }.toMutableMap()

        override fun observeAll(): Flow<List<CompositionProject>> = flowOf(emptyList())
        override suspend fun get(id: String): CompositionProject = stored.getValue(id)
        override suspend fun save(project: CompositionProject) { stored[project.id] = project }
        override suspend fun delete(id: String) { stored.remove(id) }
        override suspend fun duplicate(id: String, name: suspend (original: String) -> String): CompositionProject = error("not used")
    }
}
