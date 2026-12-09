package eu.studio742.imago.feature.composer

import eu.studio742.imago.core.ml.GeneratedMask
import eu.studio742.imago.core.ml.MaskIslands
import eu.studio742.imago.core.ml.MaskModel
import eu.studio742.imago.core.ml.ModelSource
import eu.studio742.imago.core.ml.RgbImage
import eu.studio742.imago.core.model.UserMessage
import eu.studio742.imago.core.model.UserMessageException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerCutoutTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeSource(private val local: String? = "model.onnx", private val fails: Boolean = false) : ModelSource {
        var downloads = 0
        override fun localPath(model: MaskModel) = local
        override fun download(model: MaskModel, progress: (Long, Long) -> Unit): String {
            downloads++
            if (fails) throw UserMessageException(UserMessage.MASK_MODEL_DOWNLOAD_FAILED)
            progress(5, 10)
            return "downloaded.onnx"
        }
    }

    /** Two islands, the first and last columns of a 20 × 2 mask: farther apart than a tap reaches. */
    private fun twoIslands() = GeneratedMask(
        MaskModel.SUBJECT, 20, 2,
        ByteArray(40) { if (it % 20 == 0 || it % 20 == 19) -1 else 0 },
    )

    private val photo = RgbImage(40, 20, IntArray(800) { 0xff336699.toInt() })

    private fun viewModel(
        source: ModelSource? = FakeSource(),
        available: Boolean = true,
        model: (MaskModel, String, RgbImage) -> GeneratedMask = { _, _, _ -> twoIslands() },
    ) = ComposerCutoutViewModel(source, available, model, dispatcher, dispatcher)

    @Test
    fun aTapKeepsOneIslandThenAddsAndGoesBackToAll() {
        assertEquals(setOf(1), tapIslands(null, 1, 3))
        assertEquals(setOf(1, 2), tapIslands(setOf(1), 2, 3))
        assertNull(tapIslands(setOf(1, 2), 0, 3))
        assertNull(tapIslands(setOf(1), 1, 3))
        assertEquals(setOf(1), tapIslands(setOf(1), MaskIslands.NONE, 3))
        // With a single island there is nothing to choose.
        assertNull(tapIslands(null, 0, 1))
    }

    @Test
    fun openingRunsTheModelOnTheWholePhoto() {
        var seen: RgbImage? = null
        val cutout = viewModel(model = { _, _, image -> seen = image; twoIslands() })
        cutout.begin("a")
        assertTrue(cutout.state.value.generating)
        cutout.photoLoaded("a", photo)
        val state = cutout.state.value
        assertFalse(state.generating)
        assertEquals(40, seen?.width)
        assertEquals(2, state.islandCount)
        assertNull(state.kept)
        assertNotNull(state.preview)
    }

    @Test
    fun aBoxRunsTheModelOnlyOnThatPart() {
        val sizes = mutableListOf<Pair<Int, Int>>()
        val cutout = viewModel(model = { _, _, image -> sizes += image.width to image.height; twoIslands() })
        cutout.begin("a")
        cutout.photoLoaded("a", photo)
        cutout.setBox(CutoutBox(0.5f, 0f, 1f, 1f))
        assertEquals(20 to 20, sizes.last())
        assertEquals(CutoutBox(0.5f, 0f, 1f, 1f), cutout.state.value.box)
        cutout.resetBox()
        assertEquals(40 to 20, sizes.last())
    }

    @Test
    fun aBoxTooSmallToBeMeantIsIgnored() {
        var runs = 0
        val cutout = viewModel(model = { _, _, _ -> runs++; twoIslands() })
        cutout.begin("a")
        cutout.photoLoaded("a", photo)
        cutout.setBox(CutoutBox(0f, 0f, 0.1f, 1f))
        assertEquals(1, runs)
        assertEquals(CutoutBox.Whole, cutout.state.value.box)
    }

    @Test
    fun tappingAnIslandKeepsOnlyItInTheCut() {
        val cutout = viewModel()
        cutout.begin("a")
        cutout.photoLoaded("a", photo)
        cutout.tap(0.95f, 0.5f)
        val kept = cutout.state.value.kept
        assertEquals(1, kept?.size)
        val alpha = checkNotNull(cutout.cutAlpha())
        // The left island is gone, the right one stays.
        assertEquals(0f, alpha[10 * 40], 0f)
        assertEquals(1f, alpha[10 * 40 + 39], 0.01f)
        // A tap on nothing changes nothing.
        cutout.tap(0.5f, 0.5f)
        assertEquals(kept, cutout.state.value.kept)
    }

    @Test
    fun theModelIsDownloadedWhenItIsNotOnTheDevice() {
        val source = FakeSource(local = null)
        var path: String? = null
        val cutout = viewModel(source = source, model = { _, p, _ -> path = p; twoIslands() })
        cutout.begin("a")
        cutout.photoLoaded("a", photo)
        assertEquals(1, source.downloads)
        assertEquals("downloaded.onnx", path)
    }

    @Test
    fun aFailedDownloadSaysSoAndStops() {
        val cutout = viewModel(source = FakeSource(local = null, fails = true))
        cutout.begin("a")
        cutout.photoLoaded("a", photo)
        val state = cutout.state.value
        assertFalse(state.generating)
        assertNotNull(state.notice)
        assertNull(state.preview)
    }

    @Test
    fun aModelThatFailsSaysSo() {
        val cutout = viewModel(model = { _, _, _ -> error("runtime") })
        cutout.begin("a")
        cutout.photoLoaded("a", photo)
        assertNotNull(cutout.state.value.notice)
        assertFalse(cutout.state.value.generating)
    }

    @Test
    fun withoutModelsTheToolIsNotAvailable() {
        assertFalse(ComposerCutoutViewModel(null).available)
    }

    @Test
    fun pixelsOfAnotherPhotoAreIgnored() {
        var runs = 0
        val cutout = viewModel(model = { _, _, _ -> runs++; twoIslands() })
        cutout.begin("a")
        cutout.photoLoaded("b", photo)
        assertEquals(0, runs)
    }

    @Test
    fun closingForgetsEverything() {
        val cutout = viewModel()
        cutout.begin("a")
        cutout.photoLoaded("a", photo)
        cutout.close()
        assertEquals(CutoutUiState(), cutout.state.value)
        assertNull(cutout.cutAlpha())
    }

    @Test
    fun thePreviewIsTheCutWithTheDroppedIslandsFaint() {
        val mask = twoIslands()
        val islands = MaskIslands.of(mask)
        val right = islands.islandAt(19, 0)
        val image = RgbImage(80, 4, IntArray(320) { 0xff102030.toInt() })
        // The box is the right half: the left half of the photo never shows.
        val box = CutoutBox(0.5f, 0f, 1f, 1f)
        val preview = cutoutPreview(image, box, mask, islands, setOf(right))
        fun alpha(x: Int, y: Int) = preview.pixels[y * 80 + x] ushr 24
        assertEquals(0, alpha(0, 0))
        assertEquals(255, alpha(79, 0))
        assertEquals(0, alpha(60, 0))
        val dropped = alpha(40, 0)
        assertTrue("dropped island should be faint, was $dropped", dropped in 1..150)
        assertEquals(0x102030, preview.pixels[79] and 0xffffff)
    }

    private fun opened(): ComposerCutoutViewModel = viewModel().also {
        it.begin("a")
        it.photoLoaded("a", photo)
    }

    @Test
    fun theBrushAddsAndTheEraserTakesAway() {
        val cutout = opened()
        val middle = 10 * 40
        assertEquals(0f, checkNotNull(cutout.cutAlpha())[middle + 20], 0f)
        cutout.setTool(CutoutTool.ADD)
        cutout.setBrushSize(0.2f)
        cutout.paint(listOf(0.5f, 0.5f))
        assertEquals(1f, checkNotNull(cutout.cutAlpha())[middle + 20], 0.01f)
        cutout.setTool(CutoutTool.ERASE)
        cutout.paint(listOf(0.99f, 0.5f))
        assertEquals(0f, checkNotNull(cutout.cutAlpha())[middle + 39], 0.01f)
        assertEquals(2, cutout.state.value.strokes.size)
        assertTrue(cutout.state.value.strokes.last().erase)
    }

    @Test
    fun paintedEnlargedTheBrushCoversLessOfThePhoto() {
        val cutout = opened()
        cutout.setTool(CutoutTool.ADD)
        cutout.setBrushSize(0.2f)
        cutout.paint(listOf(0.5f, 0.5f), zoom = 4f)
        assertEquals(0.05f, cutout.state.value.strokes.single().radius, 1e-6f)
    }

    @Test
    fun undoTakesTheLastStrokeOff() {
        val cutout = opened()
        cutout.setTool(CutoutTool.ADD)
        cutout.setBrushSize(0.2f)
        cutout.paint(listOf(0.5f, 0.5f))
        cutout.undoStroke()
        assertTrue(cutout.state.value.strokes.isEmpty())
        assertEquals(0f, checkNotNull(cutout.cutAlpha())[10 * 40 + 20], 0f)
        // Nothing left to undo changes nothing.
        cutout.undoStroke()
        assertTrue(cutout.state.value.strokes.isEmpty())
    }

    @Test
    fun withTheBoxToolNothingIsPaintedAndWithTheBrushNothingIsTapped() {
        val cutout = opened()
        cutout.paint(listOf(0.5f, 0.5f))
        assertTrue(cutout.state.value.strokes.isEmpty())
        cutout.setTool(CutoutTool.ADD)
        cutout.tap(0.95f, 0.5f)
        assertNull(cutout.state.value.kept)
    }

    @Test
    fun strokesSurviveANewBoxAndCanAddOutsideIt() {
        val cutout = opened()
        cutout.setTool(CutoutTool.ADD)
        cutout.setBrushSize(0.1f)
        cutout.paint(listOf(0.1f, 0.5f))
        cutout.setTool(CutoutTool.BOX)
        cutout.setBox(CutoutBox(0.5f, 0f, 1f, 1f))
        assertEquals(1, cutout.state.value.strokes.size)
        // The stroke is left of the box, and still in the cut.
        assertEquals(1f, checkNotNull(cutout.cutAlpha())[10 * 40 + 4], 0.01f)
    }

    @Test
    fun theBrushSizeStaysInItsRange() {
        val cutout = opened()
        cutout.setBrushSize(5f)
        assertEquals(CUTOUT_BRUSH_RANGE.endInclusive, cutout.state.value.brushSize, 0f)
    }
}
