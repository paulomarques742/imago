@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package eu.studio742.imago.feature.composer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.material.icons.outlined.ZoomOutMap
import eu.studio742.imago.feature.composer.resources.composer_cutout_fit
import kotlin.math.pow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixOff
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eu.studio742.imago.core.designsystem.ImagoSlider
import eu.studio742.imago.feature.composer.resources.composer_cutout_brush_hint
import eu.studio742.imago.feature.composer.resources.composer_cutout_erase_hint
import eu.studio742.imago.feature.composer.resources.composer_cutout_tool_box
import eu.studio742.imago.feature.composer.resources.composer_cutout_tool_brush
import eu.studio742.imago.feature.composer.resources.composer_cutout_tool_erase
import eu.studio742.imago.feature.composer.resources.composer_size
import eu.studio742.imago.feature.composer.resources.composer_apply
import eu.studio742.imago.feature.composer.resources.composer_cutout_making
import eu.studio742.imago.feature.editor.EditorAsset
import androidx.compose.material3.Button
import eu.studio742.imago.feature.composer.resources.composer_undo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import eu.studio742.imago.core.composition.CompositionElement
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.i18n.resolve
import eu.studio742.imago.core.ml.RgbImage
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.render.asComposeImage
import eu.studio742.imago.core.render.changesTheImage
import eu.studio742.imago.core.render.libraryAuth
import eu.studio742.imago.core.render.softwareBitmap
import eu.studio742.imago.core.render.toPixelBuffer
import eu.studio742.imago.core.render.withRecipe
import eu.studio742.imago.feature.composer.resources.Res
import eu.studio742.imago.feature.composer.resources.composer_back
import eu.studio742.imago.feature.composer.resources.composer_cutout_downloading
import eu.studio742.imago.feature.composer.resources.composer_cutout_finding
import eu.studio742.imago.feature.composer.resources.composer_cutout_hint
import eu.studio742.imago.feature.composer.resources.composer_cutout_nothing_found
import eu.studio742.imago.feature.composer.resources.composer_cutout_whole_photo
import eu.studio742.imago.feature.composer.resources.composer_remove_background
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * Opens the background-removal screen on a photo element, or null where this device cannot run the model:
 * then the tool is left out.
 */
internal val LocalCutoutLauncher = androidx.compose.runtime.staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * The photo the model reads, as its long side. Immich's preview is usually smaller and then that is what
 * comes; the model sees 320 pixels of whatever is inside the box, so this only matters for small boxes.
 */
private const val CutoutPhotoEdge = 2048

/** How faint the photo shows under the cut: enough to see what was left out and tap it back. */
private const val UNDERLAY_ALPHA = 0.25f

/**
 * The background-removal screen for [photo]: the photo with its recipe, the part the model found over a
 * transparency checkerboard, a box drawn by dragging and islands kept or dropped by tapping.
 */
@Composable
internal fun ComposerCutoutScreen(
    photo: CompositionElement.Photo,
    cutout: ComposerCutoutViewModel,
    photoUrl: (String) -> String,
    apiKey: (String) -> String,
    onApplied: (AppliedSticker) -> Unit,
    onClose: () -> Unit,
) {
    val colors = ImagoUi.colors
    val state by cutout.state.collectAsState()
    val context = LocalPlatformContext.current
    val assetId = photo.media.assetId
    var underlay by remember(assetId) { mutableStateOf<ImageBitmap?>(null) }
    val viewport = remember(assetId) { CutoutViewport() }
    LaunchedEffect(assetId, photo.recipe.recipe) {
        cutout.begin(assetId)
        try {
            val loaded = loadCutoutPhoto(context, photoUrl(assetId), apiKey(assetId), photo.recipe.recipe)
            underlay = loaded.second
            cutout.photoLoaded(assetId, loaded.first)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            cutout.photoFailed(assetId, error)
        }
    }
    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().background(colors.workspace).safeDrawingPadding().testTag("composer-cutout"),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = ImagoSpacing.Xs), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("cutout-close")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(Res.string.composer_back), tint = colors.text)
            }
            Text(
                stringResource(Res.string.composer_remove_background),
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            Button(
                enabled = state.preview != null && !state.generating && !state.applying,
                onClick = {
                    val asset = EditorAsset(
                        id = assetId,
                        checksum = photo.media.checksum,
                        fileName = photo.media.fileName,
                        previewUrl = photoUrl(assetId),
                        apiKey = apiKey(assetId),
                        fileCreatedAt = photo.media.takenAt ?: java.time.Instant.now().toString(),
                    )
                    cutout.apply(asset, photo.recipe.recipe, onApplied)
                },
                modifier = Modifier.padding(end = ImagoSpacing.Sm).testTag("cutout-apply"),
            ) { Text(stringResource(Res.string.composer_apply)) }
        }
        CutoutStage(
            underlay = underlay,
            state = state,
            viewport = viewport,
            onBox = cutout::setBox,
            onTap = cutout::tap,
            onPaint = cutout::paint,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(ImagoSpacing.Md),
        )
        Column(
            Modifier.fillMaxWidth().padding(ImagoSpacing.Md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
        ) {
            val notice = state.notice
            when {
                state.generating || state.applying -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm)) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = colors.accent, strokeWidth = 2.dp)
                    val downloaded = state.downloaded
                    Text(
                        if (state.applying) {
                            stringResource(Res.string.composer_cutout_making)
                        } else if (downloaded != null) {
                            stringResource(Res.string.composer_cutout_downloading, "${(downloaded * 100).roundToInt()}%")
                        } else {
                            stringResource(Res.string.composer_cutout_finding)
                        },
                        color = colors.secondaryText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                notice != null -> Text(notice.resolve(), color = colors.error, textAlign = TextAlign.Center, modifier = Modifier.testTag("cutout-notice"))
                state.tool == CutoutTool.BOX && state.preview != null && state.islandCount == 0 -> Text(
                    stringResource(Res.string.composer_cutout_nothing_found),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                )
                else -> Text(
                    stringResource(
                        when (state.tool) {
                            CutoutTool.BOX -> Res.string.composer_cutout_hint
                            CutoutTool.ADD -> Res.string.composer_cutout_brush_hint
                            CutoutTool.ERASE -> Res.string.composer_cutout_erase_hint
                        },
                    ),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.tool != CutoutTool.BOX) {
                val sizeLabel = stringResource(Res.string.composer_size)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(sizeLabel, style = MaterialTheme.typography.labelMedium, color = colors.text, modifier = Modifier.width(72.dp))
                    ImagoSlider(
                        state.brushSize,
                        cutout::setBrushSize,
                        CUTOUT_BRUSH_RANGE,
                        CUTOUT_BRUSH_DEFAULT,
                        Modifier.weight(1f).testTag("cutout-brush-size").semantics { contentDescription = sizeLabel },
                    )
                }
            }
            ComposerToolRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                ToolButton(stringResource(Res.string.composer_cutout_tool_box), Icons.Outlined.CropFree, active = state.tool == CutoutTool.BOX) {
                    cutout.setTool(CutoutTool.BOX)
                }
                ToolButton(stringResource(Res.string.composer_cutout_tool_brush), Icons.Outlined.Brush, active = state.tool == CutoutTool.ADD) {
                    cutout.setTool(CutoutTool.ADD)
                }
                ToolButton(stringResource(Res.string.composer_cutout_tool_erase), Icons.Outlined.AutoFixOff, active = state.tool == CutoutTool.ERASE) {
                    cutout.setTool(CutoutTool.ERASE)
                }
                if (state.strokes.isNotEmpty()) {
                    ToolButton(stringResource(Res.string.composer_undo), Icons.AutoMirrored.Outlined.Undo, onClick = cutout::undoStroke)
                }
                if (state.box != CutoutBox.Whole && !state.generating) {
                    ToolButton(stringResource(Res.string.composer_cutout_whole_photo), Icons.Outlined.Fullscreen, onClick = cutout::resetBox)
                }
                if (viewport.zoomed) {
                    ToolButton(stringResource(Res.string.composer_cutout_fit), Icons.Outlined.ZoomOutMap, onClick = viewport::reset)
                }
            }
        }
    }
}

/**
 * The photo fitted to the space, and the gestures on it, reported as fractions of the photo. With the box
 * tool a drag draws the box and a tap keeps or drops an island; with the brush or the eraser a drag paints
 * a stroke and a tap paints a dab.
 *
 * Two fingers enlarge and move the photo, to refine an edge; on a computer the wheel enlarges around the
 * pointer. A second finger landing mid-stroke drops the stroke: it was the start of a pinch, not a line.
 */
@Composable
private fun CutoutStage(
    underlay: ImageBitmap?,
    state: CutoutUiState,
    viewport: CutoutViewport,
    onBox: (CutoutBox) -> Unit,
    onTap: (Float, Float) -> Unit,
    onPaint: (List<Float>, Float) -> Unit,
    modifier: Modifier,
) {
    val colors = ImagoUi.colors
    val slop = LocalViewConfiguration.current.touchSlop
    BoxWithConstraints(modifier.clipToBounds().testTag("cutout-stage")) {
        if (state.photoWidth == 0 || state.photoHeight == 0) return@BoxWithConstraints
        val view = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val scale = min(view.width / state.photoWidth, view.height / state.photoHeight)
        val fitted = Size(state.photoWidth * scale, state.photoHeight * scale)
        var dragging by remember { mutableStateOf<CutoutBox?>(null) }
        // The stroke being painted, in view pixels: drawn over the photo until the finger lifts, when the
        // cut is worked out again with it.
        var painting by remember { mutableStateOf<List<Offset>>(emptyList()) }
        var finger by remember { mutableStateOf<Offset?>(null) }
        fun photo(point: Offset) = viewport.toPhoto(point, view, fitted)
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(view, fitted) {
                    // The wheel, on a computer: each notch a tenth closer or further, around the pointer.
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val change = event.changes.firstOrNull() ?: continue
                            val notches = change.scrollDelta.y
                            if (notches == 0f) continue
                            viewport.transform(view, fitted, change.position, WHEEL_STEP.pow(-notches), Offset.Zero)
                            change.consume()
                        }
                    }
                }
                .pointerInput(view, fitted, state.generating || state.applying, state.tool) {
                    val busy = state.generating || state.applying
                    val brush = state.tool != CutoutTool.BOX
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = down.position
                        var current = start
                        var drawing = false
                        var pinching = false
                        if (brush && !busy) {
                            painting = listOf(start)
                            finger = start
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2 && !pinching) {
                                pinching = true
                                painting = emptyList()
                                finger = null
                                dragging = null
                            }
                            if (pinching) {
                                if (pressed >= 2) {
                                    viewport.transform(view, fitted, event.calculateCentroid(), event.calculateZoom(), event.calculatePan())
                                }
                                event.changes.forEach { it.consume() }
                                if (pressed == 0) break
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            current = change.position
                            if (!drawing && (abs(current.x - start.x) > slop || abs(current.y - start.y) > slop)) drawing = true
                            if (busy) {
                                // Nothing to draw while the model runs, but the photo can still be enlarged.
                            } else if (brush) {
                                change.consume()
                                if (current != painting.lastOrNull()) painting = painting + current
                                finger = current
                            } else if (drawing) {
                                change.consume()
                                val from = photo(start)
                                val to = photo(current)
                                dragging = CutoutBox.between(from.x, from.y, to.x, to.y)
                            }
                            if (!change.pressed) break
                        }
                        if (pinching || busy) return@awaitEachGesture
                        if (brush) {
                            // A tap is a stroke of one point: a single dab where the finger landed.
                            val points = painting.ifEmpty { listOf(start) }
                            onPaint(points.flatMap { val p = photo(it); listOf(p.x, p.y) }, viewport.zoom)
                            painting = emptyList()
                            finger = null
                        } else {
                            val box = dragging
                            dragging = null
                            val at = photo(start)
                            if (drawing && box != null) onBox(box) else onTap(at.x, at.y)
                        }
                    }
                },
        ) {
            val origin = viewport.origin(view, fitted)
            val shown = Size(fitted.width * viewport.zoom, fitted.height * viewport.zoom)
            val target = IntSize(shown.width.roundToInt(), shown.height.roundToInt())
            val corner = IntOffset(origin.x.roundToInt(), origin.y.roundToInt())
            clipRect(origin.x, origin.y, origin.x + shown.width, origin.y + shown.height) {
                drawCheckerboard(colors.transparencyLight, colors.transparencyDark)
            }
            underlay?.let { drawImage(it, dstOffset = corner, dstSize = target, alpha = UNDERLAY_ALPHA) }
            state.preview?.let { drawImage(it, dstOffset = corner, dstSize = target) }
            val line = 1.5.dp.toPx()
            // The brush keeps its size on the screen, whatever the zoom: see [ComposerCutoutViewModel.paint].
            val radius = state.brushSize * fitted.height
            if (painting.isNotEmpty()) {
                val ink = if (state.tool == CutoutTool.ERASE) colors.imageShade else colors.imageAccent
                val path = Path().apply {
                    moveTo(painting.first().x, painting.first().y)
                    painting.drop(1).forEach { lineTo(it.x, it.y) }
                    // A path of one point draws nothing; a zero-length segment with round caps is a dot.
                    if (painting.size == 1) lineTo(painting.first().x, painting.first().y)
                }
                drawPath(path, ink.copy(alpha = 0.5f), style = Stroke(width = radius * 2, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            finger?.let {
                drawCircle(colors.imageShade.copy(alpha = 0.5f), radius, it, style = Stroke(width = line * 3))
                drawCircle(colors.onImage, radius, it, style = Stroke(width = line))
            }
            val box = dragging ?: state.box.takeIf { it != CutoutBox.Whole }
            if (box != null) {
                val topLeft = Offset(origin.x + box.left * shown.width, origin.y + box.top * shown.height)
                val boxSize = Size(box.width * shown.width, box.height * shown.height)
                drawRect(colors.imageShade.copy(alpha = 0.5f), topLeft, boxSize, style = Stroke(width = line * 3))
                drawRect(colors.onImage, topLeft, boxSize, style = Stroke(width = line))
            }
        }
    }
}

/** One notch of a mouse wheel. */
private const val WHEEL_STEP = 1.15f

/** The photo with its recipe, as pixels for the model and as an image for the screen. */
private suspend fun loadCutoutPhoto(
    context: coil3.PlatformContext,
    url: String,
    apiKey: String,
    recipe: EditRecipe,
): Pair<RgbImage, ImageBitmap> {
    val request = ImageRequest.Builder(context)
        .data(url)
        .libraryAuth(apiKey.takeIf(String::isNotBlank))
        .size(CutoutPhotoEdge)
        .scale(Scale.FIT)
        .precision(Precision.INEXACT)
        .softwareBitmap()
        .withRecipe(recipe.takeIf(EditRecipe::changesTheImage))
        .build()
    val bitmap = when (val result = SingletonImageLoader.get(context).execute(request)) {
        is SuccessResult -> result.image.toBitmap()
        is ErrorResult -> throw result.throwable
    }
    val pixels = bitmap.toPixelBuffer()
    return RgbImage(pixels.width, pixels.height, pixels.pixels) to bitmap.asComposeImage()
}
