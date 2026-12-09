package eu.studio742.imago.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import eu.studio742.imago.core.designsystem.GlassIconButton
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.model.CropRect
import eu.studio742.imago.core.render.MIN_CROP_ZOOM
import eu.studio742.imago.core.render.PhotoBounds
import eu.studio742.imago.core.render.photoBounds
import eu.studio742.imago.feature.editor.resources.*
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Where the frame starts: the largest centred one with the ratio asked for, or the whole photo when
 * the other app asked for none.
 */
internal fun initialCropForOtherApp(imageWidth: Int, imageHeight: Int, ratio: Float?): CropRect =
    if (ratio == null || ratio <= 0f) CropRect() else centeredCropRect(imageWidth, imageHeight, 0, ratio)

/**
 * Cropping a photo for another app that asked for it (`com.android.camera.action.CROP`): a contact's
 * picture, a profile photo. The frame is the editor's, held to the ratio the app wants when it wants
 * one. Nothing here touches the photo itself or any recipe: the crop goes back to the app and that is
 * all.
 *
 * Unlike the editor, the photo stays still and the frame moves: the whole photo is always in view, so
 * there is nothing to pan to, and dragging the inside of the frame is the shortest way to place a
 * square on a face.
 *
 * [onDone] writes the cropped photo where the app asked; it may take a moment on a large photo.
 */
@Composable
fun CropForOtherAppScreen(
    image: ImageBitmap,
    /** Width over height of the crop in pixels, when the app asked for one. */
    ratio: Float?,
    /** The app asking, by name, when it is known. */
    caller: String?,
    onDone: suspend (CropRect) -> Unit,
    onCancel: () -> Unit,
) {
    val imageWidth = image.width
    val imageHeight = image.height
    var saved by rememberSaveable(imageWidth, imageHeight, ratio) {
        mutableStateOf(initialCropForOtherApp(imageWidth, imageHeight, ratio).let { listOf(it.x, it.y, it.w, it.h) })
    }
    val crop = CropRect(saved[0], saved[1], saved[2], saved[3])
    val setCrop: (CropRect) -> Unit = { saved = listOf(it.x, it.y, it.w, it.h) }
    val currentCrop by rememberUpdatedState(crop)
    var stage by remember { mutableStateOf(IntSize.Zero) }
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hitRadius = with(LocalDensity.current) { CROP_HANDLE_HIT_RADIUS.toPx() }
    val imageRatio = imageWidth.coerceAtLeast(1).toFloat() / imageHeight.coerceAtLeast(1)
    val transform = cropRestingTransform(stage.width, stage.height, imageWidth, imageHeight, quarterTurns = 0)
    fun bounds(): PhotoBounds = photoBounds(
        surfaceWidth = stage.width,
        surfaceHeight = stage.height,
        imageWidth = imageWidth,
        imageHeight = imageHeight,
        transform = transform,
        minZoom = MIN_CROP_ZOOM,
    )

    Column(Modifier.fillMaxSize().background(ImagoUi.colors.workspace).safeDrawingPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = ImagoSpacing.Md, vertical = ImagoSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Md),
        ) {
            GlassIconButton(
                icon = Icons.Filled.Close,
                contentDescription = stringResource(Res.string.editor_cancel),
                onClick = onCancel,
                enabled = !working,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.crop_for_app_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = ImagoUi.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                caller?.let {
                    Text(
                        stringResource(Res.string.crop_for_app_for, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = ImagoUi.colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TextButton(
                enabled = !working,
                onClick = {
                    working = true
                    scope.launch {
                        try {
                            onDone(currentCrop)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            working = false
                        }
                    }
                },
            ) { Text(stringResource(Res.string.crop_for_app_done), color = ImagoUi.colors.emphasis) }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { stage = it }
                .pointerInput(imageWidth, imageHeight, ratio, stage) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val photo = bounds()
                        // Inside the frame moves it, as there is no photo to pan; the edges and
                        // corners resize it, held to the app's ratio when there is one.
                        val handle = hitCropHandle(cropFrameOf(photo, currentCrop), down.position, hitRadius)
                            ?: return@awaitEachGesture
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            if (delta.x != 0f || delta.y != 0f) {
                                setCrop(
                                    currentCrop.dragged(
                                        handle,
                                        delta.x / photo.width.coerceAtLeast(1f),
                                        delta.y / photo.height.coerceAtLeast(1f),
                                        ratio,
                                        imageRatio,
                                    ),
                                )
                                change.consume()
                            }
                        }
                    }
                },
        ) {
            if (stage != IntSize.Zero) {
                Canvas(Modifier.fillMaxSize()) {
                    val photo = bounds()
                    drawImage(
                        image = image,
                        dstOffset = IntOffset(photo.left.roundToInt(), photo.top.roundToInt()),
                        dstSize = IntSize(photo.width.roundToInt(), photo.height.roundToInt()),
                        filterQuality = FilterQuality.Medium,
                    )
                }
                CropOverlay(
                    imageWidth = imageWidth,
                    imageHeight = imageHeight,
                    rotation = 0,
                    cropRect = crop,
                    lockedRatio = ratio,
                    aspectLabel = ratio?.let { stringResource(Res.string.crop_for_app_locked) },
                    transform = transform,
                    gridDivisions = 3,
                    onGestureStart = {},
                    onCropRectChange = setCrop,
                    onGestureFinished = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (working) {
                Box(
                    Modifier.fillMaxSize().background(ImagoUi.colors.imageShade.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = ImagoUi.colors.emphasis) }
            }
        }
    }
    if (failed) {
        AlertDialog(
            onDismissRequest = { failed = false },
            text = { Text(stringResource(Res.string.crop_for_app_failed)) },
            confirmButton = { TextButton(onClick = { failed = false }) { Text(stringResource(Res.string.crop_for_app_close)) } },
        )
    }
}
