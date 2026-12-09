package eu.studio742.imago.feature.composer

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.designsystem.i18n.text
import eu.studio742.imago.core.designsystem.i18n.toUiText
import eu.studio742.imago.core.ml.GeneratedMask
import eu.studio742.imago.core.ml.MaskGenerator
import eu.studio742.imago.core.ml.MaskIslands
import eu.studio742.imago.core.ml.MaskModel
import eu.studio742.imago.core.ml.ModelSource
import eu.studio742.imago.core.ml.RgbImage
import eu.studio742.imago.core.ml.cleanMask
import eu.studio742.imago.core.ml.crop
import eu.studio742.imago.core.model.UserMessageException
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.core.composition.MediaReference
import eu.studio742.imago.core.data.CompositionMediaRepository
import eu.studio742.imago.core.designsystem.i18n.LocalizedException
import eu.studio742.imago.core.designsystem.i18n.uiText
import eu.studio742.imago.core.model.BrushStroke
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.render.decodePixelsReduced
import eu.studio742.imago.core.render.encodePng
import eu.studio742.imago.feature.composer.resources.composer_cutout_apply_failed
import eu.studio742.imago.feature.composer.resources.composer_cutout_empty
import eu.studio742.imago.feature.editor.EditorAsset
import java.io.File
import java.time.Instant
import kotlinx.coroutines.NonCancellable
import eu.studio742.imago.core.render.PixelBuffer
import eu.studio742.imago.core.render.paintBrushStrokes
import eu.studio742.imago.core.render.toImageBitmap
import eu.studio742.imago.feature.composer.resources.Res
import eu.studio742.imago.feature.composer.resources.composer_cutout_failed
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A rectangle on the photo, as fractions of its width and height. */
data class CutoutBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** The box in pixels of a [photoWidth] × [photoHeight] photo, at least one pixel each way. */
    fun pixels(photoWidth: Int, photoHeight: Int): IntArray {
        val x0 = (left * photoWidth).roundToInt().coerceIn(0, photoWidth - 1)
        val y0 = (top * photoHeight).roundToInt().coerceIn(0, photoHeight - 1)
        val x1 = (right * photoWidth).roundToInt().coerceIn(x0 + 1, photoWidth)
        val y1 = (bottom * photoHeight).roundToInt().coerceIn(y0 + 1, photoHeight)
        return intArrayOf(x0, y0, x1, y1)
    }

    companion object {
        val Whole = CutoutBox(0f, 0f, 1f, 1f)

        /** The box between two corners, in either order, clamped to the photo. */
        fun between(ax: Float, ay: Float, bx: Float, by: Float) = CutoutBox(
            min(ax, bx).coerceIn(0f, 1f),
            min(ay, by).coerceIn(0f, 1f),
            max(ax, bx).coerceIn(0f, 1f),
            max(ay, by).coerceIn(0f, 1f),
        )
    }
}

/**
 * What a tap on island [island] does to the islands kept. All are kept to begin with (null); the first tap
 * on one keeps only it, later taps add or take away, and ending with none or with all goes back to all.
 */
fun tapIslands(kept: Set<Int>?, island: Int, count: Int): Set<Int>? {
    if (island == MaskIslands.NONE || count <= 1) return kept
    val next = when {
        kept == null -> setOf(island)
        island in kept -> kept - island
        else -> kept + island
    }
    return next.takeUnless { it.isEmpty() || it.size == count }
}

/** The pixels a drawn box must cover on each side before it counts: under that, it was a tap. */
const val CUTOUT_MIN_BOX_PIXELS = 16

/** How far from a tap an island is still found, in pixels of the mask. */
private const val TAP_REACH = 6

/** How opaque an island left out shows in the preview: there, so it can be tapped back, but clearly out. */
private const val DROPPED_ALPHA = 0.4f

/**
 * The brush's feather on the cut, from 0 to 100. Lower than the editor's default: a cut wants an edge,
 * and a wide soft rim would leave a half-transparent halo around the sticker.
 */
const val CUTOUT_BRUSH_FEATHER = 25f

/** The brush's starting size, as a fraction of the photo's height. */
const val CUTOUT_BRUSH_DEFAULT = 0.05f
val CUTOUT_BRUSH_RANGE = 0.01f..0.2f

/** The tools of the cut screen: draw a box (and tap islands), or paint the cut in or out by hand. */
enum class CutoutTool { BOX, ADD, ERASE }

/**
 * Walks the photo's pixels inside [box] with the mask's weight there and the island it belongs to. The
 * mask covers the box exactly, stretched to the model's square.
 */
private inline fun forEachBoxPixel(
    photoWidth: Int,
    photoHeight: Int,
    box: CutoutBox,
    mask: GeneratedMask,
    islands: MaskIslands,
    action: (index: Int, weight: Float, island: Int) -> Unit,
) {
    val (x0, y0, x1, y1) = box.pixels(photoWidth, photoHeight).toList()
    val boxWidth = x1 - x0
    val boxHeight = y1 - y0
    for (y in y0 until y1) {
        val my = ((y - y0 + 0.5f) * mask.height / boxHeight - 0.5f).coerceIn(0f, (mask.height - 1).toFloat())
        for (x in x0 until x1) {
            val mx = ((x - x0 + 0.5f) * mask.width / boxWidth - 0.5f).coerceIn(0f, (mask.width - 1).toFloat())
            val weight = bilinear(mask, mx, my)
            if (weight <= 0f) continue
            action(y * photoWidth + x, weight, islands.labels[my.roundToInt() * mask.width + mx.roundToInt()])
        }
    }
}

/**
 * The cut's alpha over the whole photo, from 0 to 1: the mask's weight inside [box] for the islands kept,
 * nothing elsewhere, its pinholes and crumbs cleaned ([cleanMask]), and then the hand-painted [strokes]
 * over it, in order. The cleaning comes first so a hole erased on purpose is not filled back. A stroke may
 * add outside the box: the box points the model at something, it does not fence the person in.
 */
fun cutoutAlpha(
    photoWidth: Int,
    photoHeight: Int,
    box: CutoutBox,
    mask: GeneratedMask,
    islands: MaskIslands,
    kept: Set<Int>?,
    strokes: List<BrushStroke>,
): FloatArray {
    val alpha = FloatArray(photoWidth * photoHeight)
    forEachBoxPixel(photoWidth, photoHeight, box, mask, islands) { index, weight, island ->
        if (kept == null || island in kept) alpha[index] = weight
    }
    cleanMask(alpha, photoWidth, photoHeight)
    paintBrushStrokes(alpha, photoWidth, photoHeight, strokes)
    return alpha
}

/**
 * The photo as it would be cut ([cutoutAlpha]), with the islands left out showing faintly so they can be
 * tapped back in.
 */
fun cutoutPreview(
    photo: RgbImage,
    box: CutoutBox,
    mask: GeneratedMask,
    islands: MaskIslands,
    kept: Set<Int>?,
    strokes: List<BrushStroke> = emptyList(),
): PixelBuffer {
    val alpha = cutoutAlpha(photo.width, photo.height, box, mask, islands, kept, strokes)
    if (kept != null) {
        forEachBoxPixel(photo.width, photo.height, box, mask, islands) { index, weight, island ->
            if (island !in kept) alpha[index] = max(alpha[index], weight * DROPPED_ALPHA)
        }
    }
    val out = PixelBuffer(photo.width, photo.height)
    for (index in alpha.indices) {
        val a = (alpha[index] * 255f).roundToInt().coerceIn(0, 255)
        if (a > 0) out.pixels[index] = (a shl 24) or (photo.argb[index] and 0xffffff)
    }
    return out
}

private fun bilinear(mask: GeneratedMask, x: Float, y: Float): Float {
    val x0 = x.toInt()
    val y0 = y.toInt()
    val x1 = min(x0 + 1, mask.width - 1)
    val y1 = min(y0 + 1, mask.height - 1)
    val fx = x - x0
    val fy = y - y0
    val top = mask.weight(x0, y0) * (1 - fx) + mask.weight(x1, y0) * fx
    val bottom = mask.weight(x0, y1) * (1 - fx) + mask.weight(x1, y1) * fx
    return top * (1 - fy) + bottom * fy
}

data class CutoutUiState(
    /** The asset being cut, or null while the screen is closed. */
    val assetId: String? = null,
    val photoWidth: Int = 0,
    val photoHeight: Int = 0,
    val box: CutoutBox = CutoutBox.Whole,
    /** True while the model is downloaded or run; [downloaded] is the download's fraction, null once it runs. */
    val generating: Boolean = false,
    val downloaded: Float? = null,
    val islandCount: Int = 0,
    /** The islands kept, or null for all of them. */
    val kept: Set<Int>? = null,
    val tool: CutoutTool = CutoutTool.BOX,
    /** The brush's radius, as a fraction of the photo's height. */
    val brushSize: Float = CUTOUT_BRUSH_DEFAULT,
    /** The strokes painted by hand, oldest first. Kept through a new box: they are in photo coordinates. */
    val strokes: List<BrushStroke> = emptyList(),
    val preview: ImageBitmap? = null,
    val notice: UiText? = null,
    /** True while the sticker is cut at full resolution and saved. */
    val applying: Boolean = false,
)

/** What Apply made: the sticker as the project refers to it, and the part of the photo it came from. */
data class AppliedSticker(val media: MediaReference, val bounds: CutoutBox, val photoAspect: Float)

/** Renders a photo with its recipe at full resolution, into a temporary JPEG the caller deletes. */
typealias EditedRenderer = suspend (EditorAsset, EditRecipe) -> File

/**
 * The background-removal screen: the subject model run on the box drawn over the photo, and the islands it
 * found chosen by tapping. See [MaskIslands] and [tapIslands].
 *
 * The model is the editor's subject model, which takes no hint of what to cut: the box is how a person
 * points at it. Inside a box the most salient thing is usually what they meant, and the model's 320 pixels
 * cover less of the photo, so the edges come out finer.
 */
open class ComposerCutoutViewModel(
    private val source: ModelSource?,
    /** Whether this device can cut at all; without it the tool is left out of the interface. */
    val available: Boolean = source != null && MaskGenerator.isAvailable,
    private val runModel: (MaskModel, String, RgbImage) -> GeneratedMask = MaskGenerator::generate,
    private val work: CoroutineDispatcher = Dispatchers.Default,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Where the sticker is kept; with [render], what Apply needs. Without them there is no Apply. */
    private val media: CompositionMediaRepository? = null,
    private val render: EditedRenderer? = null,
) : ViewModel() {
    /** Whether a cut can become a sticker here; the screen is not offered without it. */
    val canApply: Boolean get() = media != null && render != null

    private val mutableState = MutableStateFlow(CutoutUiState())
    val state = mutableState.asStateFlow()

    private var photo: RgbImage? = null
    private var mask: GeneratedMask? = null
    private var islands: MaskIslands? = null
    private var generation: Job? = null
    private var previewJob: Job? = null

    /** Opens the screen on [assetId], before its pixels arrive. */
    fun begin(assetId: String) {
        close()
        mutableState.value = CutoutUiState(assetId = assetId, generating = true)
    }

    /** The photo's pixels, with its recipe applied: the model runs on the whole of it first. */
    fun photoLoaded(assetId: String, image: RgbImage) {
        if (state.value.assetId != assetId) return
        photo = image
        mutableState.update { it.copy(photoWidth = image.width, photoHeight = image.height) }
        generate(CutoutBox.Whole)
    }

    fun photoFailed(assetId: String, error: Throwable) {
        if (state.value.assetId != assetId) return
        val text = error.toUiText(Res.string.composer_cutout_failed, DiagnosticArea.IMAGE, DiagnosticOperation.OTHER)
        mutableState.update { it.copy(generating = false, notice = text) }
    }

    /** Runs the model again on [box], unless it is too small to be anything but a slip of the finger. */
    fun setBox(box: CutoutBox) {
        val image = photo ?: return
        if (box.width * image.width < CUTOUT_MIN_BOX_PIXELS || box.height * image.height < CUTOUT_MIN_BOX_PIXELS) return
        generate(box)
    }

    fun resetBox() {
        if (state.value.box != CutoutBox.Whole) generate(CutoutBox.Whole)
    }

    /** A tap at (x, y), as fractions of the photo: keeps or drops the island there. */
    fun tap(x: Float, y: Float) {
        val current = state.value
        val found = islands ?: return
        if (current.generating || current.applying || current.tool != CutoutTool.BOX) return
        val box = current.box
        if (x < box.left || x > box.right || y < box.top || y > box.bottom) return
        val mx = ((x - box.left) / box.width * found.width).toInt().coerceIn(0, found.width - 1)
        val my = ((y - box.top) / box.height * found.height).toInt().coerceIn(0, found.height - 1)
        val island = found.islandAt(mx, my, TAP_REACH)
        val kept = tapIslands(current.kept, island, found.count)
        if (kept == current.kept) return
        mutableState.update { it.copy(kept = kept) }
        refreshPreview()
    }

    /**
     * Makes the sticker: renders [asset] with [recipe] at full resolution, cuts it with this cut, keeps the
     * PNG ([CompositionMediaRepository.saveSticker]) and hands what it made to [onApplied], on the main
     * thread. The screen stays open, with a notice, if anything fails.
     */
    fun apply(asset: EditorAsset, recipe: EditRecipe, onApplied: (AppliedSticker) -> Unit) {
        val store = media ?: return
        val renderer = render ?: return
        val current = state.value
        if (current.generating || current.applying) return
        val alpha = cutAlpha() ?: return
        val width = current.photoWidth
        val height = current.photoHeight
        val bounds = cutBounds(alpha, width, height)
        if (bounds == null) {
            mutableState.update { it.copy(notice = uiText(Res.string.composer_cutout_empty)) }
            return
        }
        mutableState.update { it.copy(applying = true, notice = null) }
        generation = viewModelScope.launch {
            var png: File? = null
            try {
                val bytes = withContext(io) {
                    val jpeg = renderer(asset, recipe)
                    try { jpeg.readBytes() } finally { jpeg.delete() }
                }
                val cut = withContext(work) {
                    val full = decodePixelsReduced(bytes, stickerDecodeSide(bounds, width, height))
                        ?: throw LocalizedException(uiText(Res.string.composer_cutout_apply_failed))
                    cutSticker(full, alpha, width, height)
                }
                if (cut == null) {
                    mutableState.update { it.copy(applying = false, notice = uiText(Res.string.composer_cutout_empty)) }
                    return@launch
                }
                val file = withContext(io) {
                    File.createTempFile("imago-sticker-", ".png").also { it.writeBytes(cut.pixels.encodePng()) }
                }
                png = file
                val name = asset.fileName.substringBeforeLast('.').ifBlank { "IMAGO" } + "-sticker.png"
                val saved = store.saveSticker(file, name, asset.id, Instant.now().toString())
                val reference = MediaReference(
                    assetId = saved.assetId,
                    checksum = saved.checksum,
                    fileName = saved.fileName,
                    mimeType = "image/png",
                    width = cut.pixels.width.toLong(),
                    height = cut.pixels.height.toLong(),
                    sizeBytes = saved.sizeBytes,
                )
                mutableState.update { it.copy(applying = false) }
                onApplied(AppliedSticker(reference, cut.bounds, width.toFloat() / height))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                val text = error.toUiText(Res.string.composer_cutout_apply_failed, DiagnosticArea.EXPORT, DiagnosticOperation.PHOTO_EXPORT)
                mutableState.update { it.copy(applying = false, notice = text) }
            } finally {
                png?.let { file -> withContext(NonCancellable + io) { file.delete() } }
            }
        }
    }

    fun close() {
        generation?.cancel()
        previewJob?.cancel()
        photo = null
        mask = null
        islands = null
        mutableState.value = CutoutUiState()
    }

    override fun onCleared() = close()

    fun setTool(tool: CutoutTool) = mutableState.update { it.copy(tool = tool) }

    fun setBrushSize(size: Float) = mutableState.update { it.copy(brushSize = size.coerceIn(CUTOUT_BRUSH_RANGE)) }

    /**
     * A stroke of the brush along [points] — `x0, y0, x1, y1, …` as fractions of the photo, a single point
     * for a tap — adding to the cut or taking from it according to the tool.
     *
     * The brush's size is what it measures on the screen: painted with the photo enlarged [zoom] times, it
     * covers that much less of the photo, which is what enlarging is for.
     */
    fun paint(points: List<Float>, zoom: Float = 1f) {
        val current = state.value
        if (current.tool == CutoutTool.BOX || points.size < 2 || mask == null || current.generating || current.applying) return
        val stroke = BrushStroke(
            points = points,
            radius = current.brushSize / zoom.coerceAtLeast(1f),
            feather = CUTOUT_BRUSH_FEATHER,
            erase = current.tool == CutoutTool.ERASE,
        )
        mutableState.update { it.copy(strokes = it.strokes + stroke) }
        refreshPreview()
    }

    fun undoStroke() {
        if (state.value.strokes.isEmpty()) return
        mutableState.update { it.copy(strokes = it.strokes.dropLast(1)) }
        refreshPreview()
    }

    /** The cut's alpha over the whole photo ([cutoutAlpha]), or null before the model has found anything. */
    fun cutAlpha(): FloatArray? {
        val image = photo ?: return null
        val generated = mask ?: return null
        val found = islands ?: return null
        val current = state.value
        return cutoutAlpha(image.width, image.height, current.box, generated, found, current.kept, current.strokes)
    }

    private fun generate(box: CutoutBox) {
        val image = photo ?: return
        val models = source
        if (models == null || !available || state.value.applying) return
        generation?.cancel()
        previewJob?.cancel()
        val assetId = state.value.assetId
        val strokes = state.value.strokes
        mutableState.update { it.copy(box = box, generating = true, downloaded = null, notice = null) }
        generation = viewModelScope.launch {
            try {
                val path = withContext(io) {
                    models.localPath(MaskModel.SUBJECT) ?: models.download(MaskModel.SUBJECT) { received, total ->
                        val fraction = if (total > 0) received.toFloat() / total else 0f
                        mutableState.update { it.copy(downloaded = fraction) }
                    }
                }
                mutableState.update { it.copy(downloaded = null) }
                val (found, split, preview) = withContext(work) {
                    val (x0, y0, x1, y1) = box.pixels(image.width, image.height).toList()
                    val generated = runModel(MaskModel.SUBJECT, path, image.crop(x0, y0, x1, y1))
                    val split = MaskIslands.of(generated)
                    Triple(generated, split, cutoutPreview(image, box, generated, split, null, strokes).toImageBitmap())
                }
                if (state.value.assetId != assetId) return@launch
                mask = found
                islands = split
                mutableState.update {
                    it.copy(generating = false, islandCount = split.count, kept = null, preview = preview)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: UserMessageException) {
                // The download already went into the diagnostics, with what is safe to keep of it.
                mutableState.update { it.copy(generating = false, downloaded = null, notice = error.userMessage.text(error.args)) }
            } catch (error: Throwable) {
                val text = error.toUiText(Res.string.composer_cutout_failed, DiagnosticArea.EDITOR, DiagnosticOperation.MASK_MODEL)
                mutableState.update { it.copy(generating = false, downloaded = null, notice = text) }
            }
        }
    }

    private fun refreshPreview() {
        val image = photo ?: return
        val generated = mask ?: return
        val split = islands ?: return
        val snapshot = state.value
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            val preview = withContext(work) {
                cutoutPreview(image, snapshot.box, generated, split, snapshot.kept, snapshot.strokes).toImageBitmap()
            }
            val now = state.value
            if (now.kept == snapshot.kept && now.box == snapshot.box && now.strokes == snapshot.strokes) {
                mutableState.update { it.copy(preview = preview) }
            }
        }
    }
}
