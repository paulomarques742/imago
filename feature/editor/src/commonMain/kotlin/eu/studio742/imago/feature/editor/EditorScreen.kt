@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package eu.studio742.imago.feature.editor

import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.ui.text.style.TextAlign
import eu.studio742.imago.core.designsystem.i18n.uiText
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.designsystem.i18n.resolve
import eu.studio742.imago.core.designsystem.i18n.resolveNow
import org.jetbrains.compose.resources.stringResource
import eu.studio742.imago.feature.editor.resources.*
import kotlin.math.exp
import androidx.compose.ui.input.pointer.PointerEventType
import eu.studio742.imago.core.render.libraryAuth
import eu.studio742.imago.core.render.rawQuickPreview
import eu.studio742.imago.core.render.developedRawTile
import eu.studio742.imago.core.render.withRecipe
import coil3.request.crossfade
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Deblur
import androidx.compose.material.icons.outlined.Camera
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import coil3.compose.LocalPlatformContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import eu.studio742.imago.core.render.DOUBLE_TAP_PHOTO_ZOOM
import eu.studio742.imago.core.render.ClippingWarning
import eu.studio742.imago.core.render.PhotoCanvas
import eu.studio742.imago.core.render.photoCanvasShowsClipping
import eu.studio742.imago.core.render.pixelHeight
import eu.studio742.imago.core.render.pixelWidth
import eu.studio742.imago.core.render.MIN_CROP_ZOOM
import eu.studio742.imago.core.render.MIN_PHOTO_ZOOM
import eu.studio742.imago.core.render.PhotoTransform
import eu.studio742.imago.core.render.frameGeometry
import eu.studio742.imago.core.render.photoBounds
import eu.studio742.imago.core.render.PhotoBounds
import eu.studio742.imago.core.render.drag
import eu.studio742.imago.core.render.pinch
import eu.studio742.imago.core.render.settle
import eu.studio742.imago.core.render.toggleDoubleTap
import eu.studio742.imago.core.designsystem.AutoSaveStatus
import eu.studio742.imago.core.designsystem.FocusedAdjustmentScale
import eu.studio742.imago.core.designsystem.ImagoScaleTint
import eu.studio742.imago.core.designsystem.ImagoSlider
import eu.studio742.imago.core.designsystem.SheetHandle
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.onStage
import eu.studio742.imago.core.designsystem.LocalImagoUiPalette
import eu.studio742.imago.core.designsystem.ImagoDarkPalette
import eu.studio742.imago.core.designsystem.EditorBackground
import eu.studio742.imago.core.designsystem.ImagoParameterSlider
import eu.studio742.imago.core.designsystem.ImagoMotion
import eu.studio742.imago.core.designsystem.ImagoRadii
import eu.studio742.imago.core.designsystem.ImagoSizes
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.LocalImagoWindow
import eu.studio742.imago.core.designsystem.LocalReducedMotion
import eu.studio742.imago.core.designsystem.imagoGlassBlur
import eu.studio742.imago.core.designsystem.imagoTween
import eu.studio742.imago.core.model.isRawOriginal
import eu.studio742.imago.core.model.rawExposure
import eu.studio742.imago.core.model.rawRendering
import eu.studio742.imago.core.model.CURRENT_RAW_RENDERING
import eu.studio742.imago.core.model.RecipePart
import eu.studio742.imago.core.model.SavedRecipe
import eu.studio742.imago.core.model.CropRect
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.Geometry
import eu.studio742.imago.core.model.Perspective
import eu.studio742.imago.core.model.MAX_UPRIGHT_GUIDES
import eu.studio742.imago.core.model.MIN_UPRIGHT_GUIDES
import eu.studio742.imago.core.model.UPRIGHT_GUIDED
import eu.studio742.imago.core.model.UPRIGHT_AUTO
import eu.studio742.imago.core.model.UPRIGHT_FULL
import eu.studio742.imago.core.model.UPRIGHT_LEVEL
import eu.studio742.imago.core.model.UPRIGHT_VERTICAL
import eu.studio742.imago.core.model.UPRIGHT_OFF
import eu.studio742.imago.core.model.UprightGuide
import eu.studio742.imago.core.render.asComposeImage
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Density
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState

/** How long the mask's red stays lit after the finger lets go. */
private const val MASK_FLASH_MILLIS = 900L

/** How much each accessibility action moves the crop. A coarse step, which is what the finger does not give. */
internal const val CROP_NUDGE = 0.03f

/** The radius within which a touch counts as having grabbed a frame handle. */
internal val CROP_HANDLE_HIT_RADIUS = 28.dp

/**
 * What the chrome takes up at the top and bottom of the editor screen.
 *
 * Measured and not estimated. There used to be two hand-written numbers — a `56.dp` for a bar that
 * measures 64, and `panelHeight` alone for a column that also has the toolbar below — and the
 * difference was photo covered up. As long as the height comes from whoever takes it, it cannot
 * diverge.
 */
/**
 * How much the chrome takes from the stage, and on which side.
 *
 * On a narrow screen the panel sits at the bottom and eats height; in a rail it sits on the right and
 * eats width. The stage does not need to know which of the two is mounted — only to step back by
 * whatever is here.
 */
private data class EditorChromeInsets(
    val top: Dp = 64.dp,
    val bottom: Dp = 0.dp,
    val end: Dp = 0.dp,
)

/** The rail's width: a slice of the window, but never so narrow that the sliders stop being usable. */
private val RAIL_WIDTH_MIN = 320.dp
private val RAIL_WIDTH_MAX = 400.dp
private const val RAIL_WIDTH_FRACTION = 0.3f

/** What the recipe editor adds to the editor's bar and menu; null while editing a photo. */
internal class RecipeEditActions(
    val onSave: () -> Unit,
    val onDuplicate: () -> Unit,
    val onDelete: () -> Unit,
    val onExport: (RecipeDelivery) -> Unit,
    val canShare: Boolean,
)

@Composable
fun EditorRoute(
    asset: EditorAsset,
    onBack: () -> Unit,
    assets: List<EditorAsset> = listOf(asset),
    selectedIndex: Int = 0,
    onSelectIndex: (Int) -> Unit = {},
    target: PhotoEditTarget = PhotoEditTarget.Asset(asset),
    onCompositionCommit: (EditRecipe) -> Unit = {},
    viewModel: EditorViewModel = editorViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exportOrigin by viewModel.exportOrigin.collectAsStateWithLifecycle()
    val compositionMode = target is PhotoEditTarget.Composition
    val recipeMode = target is PhotoEditTarget.Recipe
    DisposableEffect(asset.id, target) {
        viewModel.open(target)
        onDispose { viewModel.saveNow() }
    }
    // A recipe is saved by hand, unlike a photo: leaving with changes asks first, and one that is not
    // the user's yet — a filter, a new recipe — asks for a name the first time it is saved.
    var askingToLeave by rememberSaveable { mutableStateOf(false) }
    var namingRecipe by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    var leaveOnceSaved by rememberSaveable { mutableStateOf(false) }
    var copyingRecipe by rememberSaveable { mutableStateOf(false) }
    val leave = {
        viewModel.saveNow()
        onBack()
    }
    val requestLeave = {
        if (recipeMode && state.hasUnsavedRecipeChanges) askingToLeave = true else leave()
    }
    val saveRecipe = { thenLeave: Boolean ->
        if (state.recipeEdit?.saved != null) viewModel.saveRecipeEdits() else namingRecipe = true
        leaveOnceSaved = thenLeave
    }
    // The save is asynchronous: leaving waits for it to land, and does not happen if it failed.
    LaunchedEffect(leaveOnceSaved, namingRecipe, state.hasUnsavedRecipeChanges, state.recipeEdit?.saved) {
        if (leaveOnceSaved && !namingRecipe && !state.hasUnsavedRecipeChanges && state.recipeEdit?.saved != null) {
            leaveOnceSaved = false
            leave()
        }
    }
    BackHandler { requestLeave() }
    val recipeExporter = if (recipeMode) {
        val files = rememberRecipeFileActions(onOpened = {}, onFailed = viewModel::reportRecipeFileFailed)
        rememberRecipeExporter(files, onFailed = viewModel::reportRecipeFileFailed).also { RecipeExportDialog(it) }
    } else {
        null
    }
    val background by viewModel.editorBackground.collectAsStateWithLifecycle()
    EditorScreen(
        state = state,
        background = EditorBackground.of(background),
        compositionMode = compositionMode,
        onBack = requestLeave,
        onConfirm = {
            viewModel.currentRecipe()?.let(onCompositionCommit)
            onBack()
        },
        assets = assets,
        selectedIndex = selectedIndex,
        onSelectIndex = onSelectIndex,
        onRetry = viewModel::retry,
        onSelectPanel = viewModel::selectPanel,
        onSelectSheet = viewModel::selectSheet,
        onRestoreHistory = viewModel::restoreHistory,
        onReset = viewModel::reset,
        canReset = viewModel::canReset,
        versionActions = remember(viewModel) {
            VersionActions(viewModel::createVersion, viewModel::renameVersion, viewModel::deleteVersion, viewModel::previewVersion, viewModel::applyVersion)
        },
        onApplyConflict = viewModel::applyConflictVersion,
        onAdjustment = viewModel::updateAdjustment,
        onAdjustmentFinished = viewModel::finishAdjustment,
        onResetAdjustment = viewModel::resetAdjustment,
        onShowOriginal = viewModel::showOriginal,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onSelectHslBand = viewModel::selectHslBand,
        onSelectCurveChannel = viewModel::selectCurveChannel,
        onToggleClippingShadows = { viewModel.toggleClipping(shadows = true) },
        onToggleClippingHighlights = { viewModel.toggleClipping(shadows = false) },
        onAddCurvePoint = viewModel::addCurvePoint,
        onMoveCurvePoint = viewModel::moveCurvePoint,
        onRemoveCurvePoint = viewModel::removeCurvePoint,
        onResetCurve = viewModel::resetCurve,
        onHsl = viewModel::updateHsl,
        onResetHsl = viewModel::resetHsl,
        onSelectCropAspect = viewModel::selectCropAspect,
        onResetCrop = viewModel::resetCrop,
        onCropGestureStart = viewModel::beginCropGesture,
        onCropRectChange = viewModel::updateCropRect,
        onCropGestureFinished = viewModel::finishCropGesture,
        onStraighten = viewModel::updateStraighten,
        onResetStraighten = viewModel::resetStraighten,
        onRotateClockwise = viewModel::rotateClockwise,
        onToggleMirrorHorizontal = viewModel::toggleMirrorHorizontal,
        onToggleMirrorVertical = viewModel::toggleMirrorVertical,
        onResetGeometry = viewModel::resetGeometry,
        onCopyRecipe = { if (state.recipe != null) copyingRecipe = true },
        onPasteRecipe = viewModel::pasteCopiedRecipe,
        onSaveRecipe = viewModel::saveCurrentRecipe,
        onApplySavedRecipe = viewModel::applySavedRecipe,
        onApplyBuiltInRecipe = viewModel::applyBuiltInRecipe,
        onToggleRecipeFavorite = viewModel::toggleSavedRecipeFavorite,
        onToggleBuiltInRecipeFavorite = viewModel::toggleBuiltInRecipeFavorite,
        onUpdateSavedRecipe = viewModel::updateSavedRecipe,
        onDeleteSavedRecipe = viewModel::deleteSavedRecipe,
        onAddCopiedRecipe = viewModel::addCopiedRecipe,
        onConsumeRecipeNotice = viewModel::consumeRecipeNotice,
        onExportGallery = viewModel::exportToGallery,
        onExportImmich = viewModel::exportToImmich,
        onShareEdited = rememberEditedShare()?.let { share -> { viewModel.shareEdited(share) } },
        exportOrigin = exportOrigin,
        onPrepareExport = viewModel::prepareExport,
        onConsumeExportResult = viewModel::consumeExportResult,
        onExportPermissionDenied = {
            viewModel.reportExportError(uiText(Res.string.editor_gallery_permission_needed))
        },
        reelStyle = { viewModel.reelStyle },
        onReelStyle = viewModel::rememberReelStyle,
        maskActions = remember(viewModel) {
            MaskActions(
                onAdd = viewModel::addMask,
                onSelect = viewModel::selectMask,
                onSelectComponent = viewModel::selectMaskComponent,
                onFocusComponent = viewModel::focusMaskComponent,
                onAddComponent = viewModel::addMaskComponent,
                onDeleteComponent = viewModel::deleteMaskComponent,
                onSetComponentInverted = viewModel::setMaskComponentInverted,
                onDuplicate = viewModel::duplicateMask,
                onShowList = viewModel::showMaskList,
                onDelete = viewModel::deleteMask,
                onSetEnabled = viewModel::setMaskEnabled,
                onSetInverted = viewModel::setMaskInverted,
                onSetOverlayPinned = viewModel::setMaskOverlayPinned,
                onDismissNotice = viewModel::dismissMaskNotice,
                onBeginGesture = viewModel::beginMaskGesture,
                onMove = viewModel::moveMask,
                onSetRadius = viewModel::setMaskRadius,
                onSetWidth = viewModel::setMaskWidth,
                onRotate = viewModel::rotateMask,
                onBrushStart = viewModel::beginBrushStroke,
                onBrushTo = viewModel::extendBrushStroke,
                onBrushCancel = viewModel::cancelBrushStroke,
                onBrushErasing = viewModel::setBrushErasing,
                onBrushAutoMask = viewModel::setBrushAutoMask,
                onBrushSetting = viewModel::setBrushSetting,
                onBrushSettingFinished = viewModel::finishBrushSetting,
                onRangeSample = viewModel::sampleRange,
                onRangeAddSamples = viewModel::setRangeAddsSamples,
                onLuminanceMap = viewModel::setLuminanceMapOn,
                onColorSampleRemove = viewModel::removeColorSample,
                onLuminanceRange = viewModel::setLuminanceRange,
                onRangeSetting = viewModel::setRangeSetting,
                onRangeSettingFinished = viewModel::finishAdjustment,
            )
        },
        retouchActions = remember(viewModel) {
            RetouchActions(
                onMode = viewModel::setRetouchMode,
                onSetting = viewModel::setRetouchSetting,
                onSettingFinished = viewModel::finishRetouchSetting,
                onSelect = viewModel::selectRetouch,
                onStrokeStart = viewModel::beginRetouchStroke,
                onStrokeTo = viewModel::extendRetouchStroke,
                onStrokeCancel = viewModel::cancelRetouchStroke,
                onMoveSource = viewModel::moveRetouchSource,
                onMove = viewModel::moveRetouch,
                onGestureFinished = viewModel::finishRetouchGesture,
                onDelete = viewModel::deleteRetouch,
                onRefresh = viewModel::refreshRetouch,
                onShowRetouches = viewModel::setShowsRetouches,
                onVisualizeSpots = viewModel::setVisualizesSpots,
            )
        },
        whiteBalanceActions = remember(viewModel) {
            WhiteBalancePickActions(
                onStart = viewModel::startWhiteBalancePick,
                onPick = viewModel::pickWhiteBalance,
                onAccept = viewModel::acceptWhiteBalancePick,
                onCancel = viewModel::cancelWhiteBalancePick,
                onPreset = viewModel::selectWhiteBalancePreset,
                onProfile = viewModel::selectProfile,
                onUpgradeDevelopment = viewModel::upgradeDevelopment,
                onFileLensCorrection = viewModel::setFileLensCorrection,
            )
        },
        perspectiveActions = remember(viewModel) {
            PerspectiveActions(
                onConstrainCrop = viewModel::setConstrainCrop,
                onReset = viewModel::resetPerspective,
                onUprightMode = viewModel::setUprightMode,
                onGuideGestureStart = viewModel::beginGuideGesture,
                onGuidesChange = viewModel::updateGuides,
                onGuideGestureEnd = viewModel::finishGuideGesture,
                onRemoveLastGuide = viewModel::removeLastGuide,
                onClearGuides = viewModel::clearGuides,
            )
        },
        colorGradeActions = remember(viewModel) {
            ColorGradeActions(
                onSelectWheel = viewModel::selectColorGradeWheel,
                onHandle = viewModel::updateColorGradeHandle,
                onComponent = viewModel::updateColorGrade,
                onResetWheel = viewModel::resetColorGradeWheel,
                onResetAll = viewModel::resetColorGrading,
                onGestureFinished = viewModel::finishAdjustment,
                onLutAmount = viewModel::updateLutAmount,
                onLutRemove = viewModel::removeLut,
            )
        },
        recipeActions = if (recipeMode) {
            RecipeEditActions(
                onSave = { saveRecipe(false) },
                onDuplicate = viewModel::duplicateRecipeEdit,
                onDelete = { confirmingDelete = true },
                onExport = { delivery ->
                    viewModel.recipeAsEdited()?.let { recipeExporter?.start(listOf(it), delivery) }
                },
                canShare = recipeExporter?.canShare == true,
            )
        } else {
            null
        },
    )

    if (askingToLeave) {
        AlertDialog(
            onDismissRequest = { askingToLeave = false },
            title = { Text(stringResource(Res.string.editor_unsaved_recipe_title)) },
            text = { Text(stringResource(Res.string.editor_unsaved_recipe_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        askingToLeave = false
                        saveRecipe(true)
                    },
                ) { Text(stringResource(Res.string.editor_tool_save)) }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            askingToLeave = false
                            leave()
                        },
                    ) { Text(stringResource(Res.string.editor_discard), color = ImagoUi.colors.danger) }
                    TextButton(onClick = { askingToLeave = false }) { Text(stringResource(Res.string.editor_cancel)) }
                }
            },
        )
    }
    if (namingRecipe) {
        val edit = state.recipeEdit
        RecipeDetailsDialog(
            title = stringResource(Res.string.editor_save_recipe),
            initialName = edit?.suggestedName?.resolve().orEmpty(),
            initialCollection = edit?.suggestedCollection?.resolve() ?: stringResource(Res.string.editor_default_collection),
            collections = state.savedRecipes.collections(),
            confirmLabel = stringResource(Res.string.editor_tool_save),
            onDismiss = {
                namingRecipe = false
                leaveOnceSaved = false
            },
            onConfirm = { name, collection, parts ->
                viewModel.saveRecipeEdits(name, collection, parts)
                namingRecipe = false
            },
            // What was touched on the sample is ticked from the start: it is why the recipe is being saved.
            initialParts = state.recipeParts + (state.recipe?.let { edit?.baseline?.changedParts(it) }.orEmpty()),
        )
    }
    if (copyingRecipe) {
        CopyRecipeDialog(
            initial = state.recipeParts,
            onDismiss = { copyingRecipe = false },
            onCopy = { parts ->
                viewModel.copyCurrentRecipe(parts)
                copyingRecipe = false
            },
        )
    }
    if (confirmingDelete) {
        val name = state.recipeEdit?.saved?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(Res.string.editor_delete_recipe_question)) },
            text = { Text(stringResource(Res.string.editor_recipe_delete_body, name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        // Gone, so there is nothing left to ask about saving: straight out.
                        viewModel.deleteRecipeEdit(onDeleted = onBack)
                    },
                ) { Text(stringResource(Res.string.editor_delete), color = ImagoUi.colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(Res.string.editor_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(
    state: EditorUiState,
    background: EditorBackground,
    compositionMode: Boolean,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    assets: List<EditorAsset>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onRetry: () -> Unit,
    onSelectPanel: (EditorPanel) -> Unit,
    onSelectSheet: (EditorSheet) -> Unit,
    onRestoreHistory: (Int) -> Unit,
    onReset: (ResetTarget) -> Unit,
    canReset: (ResetTarget) -> Boolean,
    versionActions: VersionActions,
    onApplyConflict: (Long) -> Unit,
    onAdjustment: (Adjustment, Float) -> Unit,
    onAdjustmentFinished: () -> Unit,
    onResetAdjustment: (Adjustment) -> Unit,
    onShowOriginal: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectHslBand: (HslColorBand) -> Unit,
    onSelectCurveChannel: (CurveChannel) -> Unit,
    onToggleClippingShadows: () -> Unit,
    onToggleClippingHighlights: () -> Unit,
    onAddCurvePoint: (Int, Int) -> Unit,
    onMoveCurvePoint: (Int, Int, Int) -> Unit,
    onRemoveCurvePoint: (Int) -> Unit,
    onResetCurve: () -> Unit,
    onHsl: (HslColorBand, HslComponent, Float) -> Unit,
    onResetHsl: (HslColorBand, HslComponent) -> Unit,
    onSelectCropAspect: (String?) -> Unit,
    onResetCrop: () -> Unit,
    onCropGestureStart: () -> Unit,
    onCropRectChange: (CropRect) -> Unit,
    onCropGestureFinished: () -> Unit,
    onStraighten: (Float) -> Unit,
    onResetStraighten: () -> Unit,
    onRotateClockwise: () -> Unit,
    onToggleMirrorHorizontal: () -> Unit,
    onToggleMirrorVertical: () -> Unit,
    onResetGeometry: () -> Unit,
    onCopyRecipe: () -> Unit,
    onPasteRecipe: () -> Unit,
    onSaveRecipe: (String, String, Set<RecipePart>) -> Unit,
    onApplySavedRecipe: (String) -> Unit,
    onApplyBuiltInRecipe: (String) -> Unit,
    onToggleRecipeFavorite: (String) -> Unit,
    onToggleBuiltInRecipeFavorite: (String) -> Unit,
    onUpdateSavedRecipe: (String, String, String, Set<RecipePart>) -> Unit,
    onDeleteSavedRecipe: (String) -> Unit,
    onAddCopiedRecipe: suspend (SavedRecipe) -> Unit = {},
    onConsumeRecipeNotice: () -> Unit,
    onExportGallery: () -> Unit,
    onExportImmich: (String) -> Unit,
    /** Null where there is no share sheet to hand the edit to. */
    onShareEdited: (() -> Unit)?,
    exportOrigin: ImmichExportOrigin,
    onPrepareExport: () -> Unit,
    onConsumeExportResult: () -> Unit,
    onExportPermissionDenied: () -> Unit,
    /** Read when the sheet opens: the last style may have changed since this screen was composed. */
    reelStyle: () -> ReelStyle,
    onReelStyle: (ReelStyle) -> Unit,
    maskActions: MaskActions,
    colorGradeActions: ColorGradeActions,
    perspectiveActions: PerspectiveActions,
    whiteBalanceActions: WhiteBalancePickActions,
    recipeActions: RecipeEditActions?,
    retouchActions: RetouchActions = RetouchActions(),
) {
    val recipeMode = recipeActions != null
    // `rememberSaveable` for the ones that open over the photo: a dialog that disappears halfway
    // because the screen rotated looks like an app failure, and on a tablet it rotates all the time.
    // `editingSavedRecipe` and `deletingSavedRecipe` stay out: they keep a whole `SavedRecipe` and not
    // a boolean — persisting them would require a `Saver` this step does not need to have.
    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    var showReel by rememberSaveable { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf(false) }
    var showSaveRecipeDialog by rememberSaveable { mutableStateOf(false) }
    var showRecipeLibrary by rememberSaveable { mutableStateOf(false) }
    var editingSavedRecipe by remember { mutableStateOf<SavedRecipe?>(null) }
    var deletingSavedRecipe by remember { mutableStateOf<SavedRecipe?>(null) }
    val assetId = state.asset?.id
    // With width to spare, the tools leave the bottom of the photo and move to a column beside it.
    // There is no longer a drawer opening and closing: the photo and the controls are both in view at
    // the same time, which is the only thing a large screen has to offer here.
    val editorWindow = LocalImagoWindow.current
    val rail = editorWindow.prefersSidePanel
    val railWidth = (editorWindow.width * RAIL_WIDTH_FRACTION).coerceIn(RAIL_WIDTH_MIN, RAIL_WIDTH_MAX)
    // A photo opens with the bar in view and no tool open: the bar says what can be done, and the
    // photo is still almost all there is.
    var drawer by rememberSaveable(assetId) { mutableStateOf(DrawerDetent.CLOSED) }
    // A tap on the photo hides the whole interface, and another brings it back as it was. In a rail
    // only the top bar goes: the column covers no photo, and taking it away would resize the stage.
    var chromeHidden by rememberSaveable(assetId) { mutableStateOf(false) }
    /**
     * A tool's panel is in view — either because the drawer is open, or because there is no drawer at
     * all and the tools live in the rail.
     *
     * Whoever wants to know that asks here and never [drawer], which in a rail means nothing. That is
     * how crop once stopped arming on a tablet: the button was in view in the column, but the
     * condition that turns it on was looking at a drawer that does not exist there.
     */
    val toolsVisible = rail || (drawer != DrawerDetent.CLOSED && !chromeHidden)
    // Declared here, and not next to the layout, because the framing effects observe it.
    val cropMode = toolsVisible && state.isCropping
    // Closing the drawer closes the tool, and the photo comes back; hiding the interface keeps the map.
    val visualizingSpots = state.isRetouching && state.visualizesSpots && (rail || drawer != DrawerDetent.CLOSED)
    val showingLuminanceMap = state.showsLuminanceMap && (rail || drawer != DrawerDetent.CLOSED)
    // While a value is being dragged, the panel fades and lets the whole photo show: only the
    // focused mode's ruler survives. It lives here, and not inside the panel, because that ruler —
    // drawn outside it — is what needs to know what is being moved.
    var editingKey by remember(assetId, state.panel, state.sheet) { mutableStateOf<Any?>(null) }
    var transform by remember(assetId) { mutableStateOf(PhotoTransform()) }
    // The last adjustment touched in the panel. With mouse and keyboard this is the one the arrows
    // fine-tune — on the phone it serves no purpose, and does not get in the way.
    var lastAdjustment by remember(assetId) { mutableStateOf<Adjustment?>(null) }
    val panelHeight = when (state.sheet) {
        EditorSheet.CROP -> ImagoSizes.CropPanelHeight
        // The curve itself is over the photo; down here only its name, its way out and the channels.
        EditorSheet.CURVE -> CURVE_PANEL_HEIGHT
        // Colour grading is the only tool whose control is a circle, and a circle cannot be cut: the
        // angle is half of what it says. It asks for more height than the sliders, and gives it back
        // while dragging, which is when the panel fades.
        EditorSheet.COLOR_GRADING -> (editorWindow.height * ImagoSizes.WheelPanelHeightFraction)
            .coerceIn(ImagoSizes.WheelPanelHeightMin, ImagoSizes.WheelPanelHeightMax)
        // The window's height, and not the screen's: it is the same measure as the rail, and serves desktop.
        else -> (editorWindow.height * ImagoSizes.PanelHeightFraction)
            .coerceIn(ImagoSizes.PanelHeightMin, ImagoSizes.PanelHeightMax)
    }
    // Expanded, the panel shows the whole category at once instead of a slice of it. Only the panels
    // that are lists grow; the others have the height their control needs, and no more.
    val expandedPanelHeight = if (state.sheet in EXPANDABLE_SHEETS) {
        (editorWindow.height * EXPANDED_PANEL_FRACTION).coerceAtLeast(panelHeight)
    } else {
        panelHeight
    }
    val detentHeight = when (drawer) {
        DrawerDetent.CLOSED -> 0.dp
        DrawerDetent.NORMAL -> panelHeight
        DrawerDetent.EXPANDED -> expandedPanelHeight
    }
    // The height the panel is drawn at: the detent's, eased there, or the finger's while the handle is
    // being dragged.
    val drawerHeight = remember(assetId) { Animatable(detentHeight.value) }
    val drawerMotion = imagoTween<Float>(ImagoMotion.Default)
    var handleDragHeight by remember(assetId) { mutableStateOf<Float?>(null) }
    LaunchedEffect(detentHeight) {
        if (handleDragHeight == null) drawerHeight.animateTo(detentHeight.value, drawerMotion)
    }
    val shownDrawerHeight = (handleDragHeight ?: drawerHeight.value).dp
    // Measured by the chrome blocks themselves, not estimated. The initial value is a seed so the
    // first frame does not jump — from then on the measurement rules.
    var chromeInsets by remember { mutableStateOf(EditorChromeInsets(bottom = panelHeight + 104.dp)) }
    // What the stage reads. In a rail the chrome measurement does not serve — it would measure the
    // whole column, top to bottom, and the stage would shrink until it vanished. The rail's width is known up front.
    val stageInsets = if (rail) {
        EditorChromeInsets(top = chromeInsets.top, bottom = 0.dp, end = railWidth)
    } else {
        chromeInsets
    }
    val chromeDensity = LocalDensity.current
    val cropHitRadius = with(chromeDensity) { CROP_HANDLE_HIT_RADIUS.toPx() }
    val quarterTurns by rememberUpdatedState(
        ((state.renderParameters.rotation % 360) + 360) % 360 / 90,
    )
    // The gesture uses the dimensions actually visible; that way, zoom and pan stay aligned with the
    // viewport when a crop is active.
    val imageSize by rememberUpdatedState(
        state.bitmap?.let { bitmap ->
            val swaps = quarterTurns % 2 == 1
            val orientedWidth = if (swaps) bitmap.height else bitmap.width
            val orientedHeight = if (swaps) bitmap.width else bitmap.height
            val croppedWidth = (orientedWidth * state.renderParameters.cropWidth).roundToInt().coerceAtLeast(1)
            val croppedHeight = (orientedHeight * state.renderParameters.cropHeight).roundToInt().coerceAtLeast(1)
            if (swaps) croppedHeight to croppedWidth else croppedWidth to croppedHeight
        } ?: (1 to 1),
    )
    // The **full** oriented dimensions. `imageSize` comes multiplied by the crop, but in crop mode the
    // canvas gets `cropWidth = 1` — swapping one for the other made the gesture's limits disagree with
    // the renderer right on the first frame.
    val fullImageSize by rememberUpdatedState(
        state.bitmap?.let { it.pixelWidth to it.pixelHeight } ?: (1 to 1),
    )
    // Everything the gesture block reads that is NOT a `by remember { mutableStateOf }` has to go
    // through here. A `mutableStateOf` survives recompositions and so can be read directly; a `val`
    // computed in the composition cannot — the block only restarts when `assetId` changes and stays
    // holding the value that existed then. That is how `cropMode` got stuck at false and crop mode
    // stopped responding to the finger.
    val croppingNow by rememberUpdatedState(cropMode)
    val railNow by rememberUpdatedState(rail)
    val currentGeometry by rememberUpdatedState(state.recipe?.geometry)
    val maskHitRadius = with(chromeDensity) { MASK_HANDLE_HIT_RADIUS.toPx() }
    val maskRotateGap = with(chromeDensity) { MASK_ROTATE_HANDLE_GAP.toPx() }
    // The bridge between what the mask stores — image coordinates — and what is on screen.
    // The guided Upright is on while its sheet is open: elsewhere a finger on the photo is the photo's.
    val guidingNow by rememberUpdatedState(
        state.sheet == EditorSheet.PERSPECTIVE && state.recipe?.geometry?.perspective?.upright == UPRIGHT_GUIDED,
    )
    val currentGuides by rememberUpdatedState(state.recipe?.geometry?.perspective?.guides.orEmpty())
    var guideFinger by remember(assetId) { mutableStateOf<Offset?>(null) }
    val guideHitRadius = with(chromeDensity) { GUIDE_HANDLE_HIT_RADIUS.toPx() }
    val loupePhoto = remember(state.bitmap) { state.bitmap?.asComposeImage() }
    val maskFrameGeometry by rememberUpdatedState(
        state.bitmap?.let { state.renderParameters.frameGeometry(it.pixelWidth, it.pixelHeight) },
    )
    // Not tied to the drawer, unlike crop. Lowering the drawer is precisely how one reaches the bottom
    // of the photo, and that is where a foreground mask has to be placeable; requiring the panel open
    // made the lower half unreachable. Crop is different because the drawer is the mode's only way out.
    val maskingNow by rememberUpdatedState(state.isMaskEditing)
    val selectedMaskNow by rememberUpdatedState(state.selectedMask)
    val selectedComponentNow by rememberUpdatedState(state.selectedComponent)
    // A brush selected: one finger paints. The radius is the screen's, in pixels — Lightroom's brush,
    // which covers less of the photo the closer one zooms in.
    val paintingNow by rememberUpdatedState(state.isPainting)
    val retouchingNow by rememberUpdatedState(state.isRetouching)
    val retouchesNow by rememberUpdatedState(state.recipe?.retouches.orEmpty())
    val selectedRetouchNow by rememberUpdatedState(state.selectedRetouchId)
    val showsRetouchesNow by rememberUpdatedState(state.showsRetouches)
    val extendableRetouchNow by rememberUpdatedState(state.extendableRetouchId)
    // A touch the Remove tool took (a dab, a pin) is not also the tap that hides the interface, the
    // double tap that zooms or the long press that shows the original. The tap detector sees the touch
    // before the gesture block can consume it, so the block leaves word here instead.
    val retouchClaimedTouch = remember { booleanArrayOf(false) }
    val retouchActionsNow by rememberUpdatedState(retouchActions)
    val retouchRadiusPx by rememberUpdatedState(with(chromeDensity) { brushRadiusDp(state.retouchTool.size).dp.toPx() })
    val brushRadiusPx by rememberUpdatedState(with(chromeDensity) { brushRadiusDp(state.brushTool.active.size).dp.toPx() })
    var brushFinger by remember(assetId) { mutableStateOf<Offset?>(null) }
    // A range selected: one finger samples it — a tap a point, a drag an area, drawn while it is dragged.
    val samplingNow by rememberUpdatedState(state.isSamplingRange)
    var samplingArea by remember(assetId) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    // The mouse over the photo, so the desktop shows where the brush would land before the click.
    var brushHover by remember(assetId) { mutableStateOf<Offset?>(null) }
    // The red lights up on touch and goes off on its own shortly after: fixed, it hid the result one is
    // trying to judge. "Show mask" is what pins it.
    var maskTouchCount by remember(assetId) { mutableIntStateOf(0) }
    var maskFlashing by remember(assetId) { mutableStateOf(false) }
    LaunchedEffect(maskTouchCount) {
        if (maskTouchCount == 0) return@LaunchedEffect
        maskFlashing = true
        delay(MASK_FLASH_MILLIS)
        maskFlashing = false
    }
    // The crop view has its own state. Sharing the viewer's was tempting and wrong: the `isFit` that
    // re-enables the swipe between photos is true for any zoom up to 1.01, and a zoom-out left by crop
    // reopened the pager with the photo shrunk.
    var cropTransform by remember(assetId) { mutableStateOf(PhotoTransform()) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    // Outside crop the stage is the whole screen, and the top bar and the drawer sit over it.
    val stageCoveredPx by rememberUpdatedState(
        with(chromeDensity) { stageInsets.top.toPx() to stageInsets.bottom.toPx() },
    )
    // A new shape is centred on, and sized to, the photo that is seen — not the whole image, which
    // after a hard crop or a zoom put its handles off screen.
    val placedMaskActions = remember(maskActions) {
        maskActions.copy(
            newShapePlacement = placement@{
                val geometry = maskFrameGeometry ?: return@placement MaskPlacement.WholeImage
                val surface = stageSize.takeIf { it != IntSize.Zero } ?: return@placement MaskPlacement.WholeImage
                val bounds = photoBounds(
                    surfaceWidth = surface.width,
                    surfaceHeight = surface.height,
                    imageWidth = imageSize.first,
                    imageHeight = imageSize.second,
                    transform = transform,
                    quarterTurns = quarterTurns,
                )
                val (coveredTop, coveredBottom) = stageCoveredPx
                MaskProjection(bounds, geometry).newShapePlacement(
                    Rect(0f, coveredTop, surface.width.toFloat(), surface.height - coveredBottom),
                )
            },
        )
    }
    // Incremented by whoever wants the view to readjust to the frame. An explicit request and not a
    // reaction to the crop changing, because dragging the photo also changes the crop — and there
    // reframing would undo the choice just made.
    var reframeRequest by remember(assetId) { mutableIntStateOf(0) }
    var straightening by remember(assetId) { mutableStateOf(false) }
    val gestureScope = rememberCoroutineScope()
    var settleJob by remember(assetId) { mutableStateOf<Job?>(null) }
    var cropSettleJob by remember(assetId) { mutableStateOf<Job?>(null) }
    val reducedMotion = LocalReducedMotion.current
    // Fit and double tap animate; the pinch does not, because it is already following the finger.
    val animateTransform: (PhotoTransform) -> Unit = { target ->
        settleJob?.cancel()
        settleJob = gestureScope.launch {
            val start = transform
            if (reducedMotion) {
                transform = target
            } else {
                animate(0f, 1f, animationSpec = tween(ImagoMotion.Default)) { fraction, _ ->
                    transform = PhotoTransform(
                        zoom = start.zoom + (target.zoom - start.zoom) * fraction,
                        panX = start.panX + (target.panX - start.panX) * fraction,
                        panY = start.panY + (target.panY - start.panY) * fraction,
                    )
                }
            }
        }
    }
    val animateCropTransform: (PhotoTransform) -> Unit = { target ->
        cropSettleJob?.cancel()
        cropSettleJob = gestureScope.launch {
            val start = cropTransform
            if (reducedMotion) {
                cropTransform = target
            } else {
                animate(0f, 1f, animationSpec = tween(ImagoMotion.Default)) { fraction, _ ->
                    cropTransform = PhotoTransform(
                        zoom = start.zoom + (target.zoom - start.zoom) * fraction,
                        panX = start.panX + (target.panX - start.panX) * fraction,
                        panY = start.panY + (target.panY - start.panY) * fraction,
                    )
                }
            }
        }
    }
    // While cropping, the view always settles on the whole photo. Rotating swaps the axes and changes
    // the fit; entering the mode and resetting come back here. The crop itself is not a key — dragging
    // the photo also changes it, and reframing then would undo the choice just made.
    LaunchedEffect(
        cropMode,
        stageSize,
        reframeRequest,
        state.recipe?.geometry?.rotation,
    ) {
        if (!cropMode || stageSize == IntSize.Zero) return@LaunchedEffect
        val target = cropRestingTransform(
            stageWidth = stageSize.width,
            stageHeight = stageSize.height,
            imageWidth = fullImageSize.first,
            imageHeight = fullImageSize.second,
            quarterTurns = quarterTurns,
        )
        if (cropTransform.needsReframing(target)) animateCropTransform(target)
    }
    // Leaving crop cannot leave the viewer with a zoom-out it does not accept.
    LaunchedEffect(cropMode) {
        if (!cropMode) cropTransform = PhotoTransform()
    }
    val pagerState = rememberPagerState(initialPage = selectedIndex) { assets.size }
    val context = LocalPlatformContext.current
    val gestureHaptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val saveToDevice = rememberSaveToDevice(onSave = onExportGallery, onDenied = onExportPermissionDenied)
    LaunchedEffect(state.exportMessage, state.exportError) {
        val message = state.exportMessage ?: state.exportError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.resolveNow())
        onConsumeExportResult()
    }
    LaunchedEffect(state.recipeNotice) {
        val message = state.recipeNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.resolveNow())
        onConsumeRecipeNotice()
    }
    LaunchedEffect(selectedIndex, assets.size) {
        if (!pagerState.isScrollInProgress && pagerState.currentPage != selectedIndex) {
            pagerState.scrollToPage(selectedIndex.coerceIn(0, assets.lastIndex))
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        val settledPage = pagerState.settledPage
        if (settledPage != selectedIndex) {
            gestureHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSelectIndex(settledPage)
        }
    }
    // Back closes the open tool before it leaves the photo — the same as tapping the tool again.
    BackHandler(enabled = !rail && drawer != DrawerDetent.CLOSED && !chromeHidden) {
        drawer = DrawerDetent.CLOSED
    }
    // With the interface hidden, back brings it back before it does anything else.
    BackHandler(enabled = !rail && chromeHidden) { chromeHidden = false }
    // Declared after, so it runs first: back leaves the selector, as its cancel does, before anything else.
    BackHandler(enabled = state.isPickingWhiteBalance) { whiteBalanceActions.onCancel() }
    // The source of the recipe previews is the same bitmap as the preview, reduced once. Switching
    // photos throws away the previous ones, which no longer describe anything.
    LaunchedEffect(assetId, state.bitmap) {
        val bitmap = state.bitmap ?: return@LaunchedEffect
        RecipePreviewCache.setSource(assetId ?: return@LaunchedEffect, bitmap, state.highPrecisionSource,
            state.recipe?.rawRendering() ?: CURRENT_RAW_RENDERING, state.recipe?.rawExposure() ?: 0f, state.cameraLight)
    }
    // Undo, redo and compare are what is done most often while developing a photo, and on a tablet
    // with a keyboard there is no reason to fetch them from the bar every time. Backslash is the compare
    // key by convention, and does here the same as a long press on the photo.
    val keyboardFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { keyboardFocus.requestFocus() } }
    // The panels follow the theme; what sits on the stage follows the stage, which may be neither.
    val stage = ImagoUi.colors.onStage(background)
    Scaffold(
        modifier = Modifier
            .focusRequester(keyboardFocus)
            .focusable()
            .onKeyEvent { event ->
                when {
                    // Compare: while the key is down the original shows, like the long press on the
                    // photo. Backslash is the convention; space is what the hand already has when
                    // developing with the mouse in the other.
                    event.type == KeyEventType.KeyUp && (event.key == Key.Backslash || event.key == Key.Spacebar) -> {
                        onShowOriginal(false); true
                    }
                    event.type != KeyEventType.KeyDown -> false
                    event.isCtrlPressed && event.key == Key.Z && event.isShiftPressed -> {
                        if (state.canRedo) onRedo(); true
                    }
                    event.isCtrlPressed && event.key == Key.Z -> {
                        if (state.canUndo) onUndo(); true
                    }
                    event.isCtrlPressed && event.key == Key.Y -> {
                        if (state.canRedo) onRedo(); true
                    }
                    event.key == Key.Backslash || event.key == Key.Spacebar -> { onShowOriginal(true); true }
                    // Lightroom's brackets: smaller and larger brush.
                    state.isPainting && (event.key == Key.LeftBracket || event.key == Key.RightBracket) -> {
                        val step = if (event.key == Key.LeftBracket) -BRUSH_SIZE_KEY_STEP else BRUSH_SIZE_KEY_STEP
                        maskActions.onBrushSetting(BrushSetting.SIZE, state.brushTool.active.size + step)
                        maskActions.onBrushSettingFinished()
                        true
                    }
                    event.isCtrlPressed && event.key == Key.C -> { onCopyRecipe(); true }
                    event.isCtrlPressed && event.key == Key.V -> {
                        if (state.canPasteRecipe) onPasteRecipe(); true
                    }
                    // The arrows fine-tune the last adjustment touched; with none at hand, they move
                    // between photos — which is what the finger does by swiping.
                    event.key == Key.DirectionLeft || event.key == Key.DirectionRight -> {
                        val forward = event.key == Key.DirectionRight
                        // Colour grading joins the list because blending and balance are sliders like
                        // the others; the wheels are not fine-tuned with the arrows.
                        val adjustment = lastAdjustment?.takeIf {
                            state.sheet == EditorSheet.ADJUSTMENTS ||
                                state.sheet == EditorSheet.MASK_ADJUSTMENTS ||
                                state.sheet == EditorSheet.COLOR_GRADING
                        }
                        if (adjustment != null) {
                            val span = adjustment.range.endInclusive - adjustment.range.start
                            val step = span / 200f * (if (event.isShiftPressed) 10f else 1f)
                            val value = state.valueOf(adjustment) + if (forward) step else -step
                            onAdjustment(adjustment, value.coerceIn(adjustment.range.start, adjustment.range.endInclusive))
                            onAdjustmentFinished()
                        } else if (assets.size > 1) {
                            val next = (selectedIndex + if (forward) 1 else -1).coerceIn(0, assets.lastIndex)
                            if (next != selectedIndex) onSelectIndex(next)
                        }
                        true
                    }
                    else -> false
                }
            },
        containerColor = ImagoUi.colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // The photo is the whole screen, under the system bars; it is the controls, and only they,
        // that step back to the safe areas.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            CompositionLocalProvider(LocalImagoUiPalette provides stage) {
            HorizontalPager(
                state = pagerState,
                key = { page -> assets.getOrNull(page)?.id ?: "gone-$page" },
                beyondViewportPageCount = 1,
                // With a mask open, a horizontal drag is for its handles and not for switching
                // photos.
                userScrollEnabled = transform.isFit && !cropMode && !state.isMaskEditing,
                modifier = Modifier
                    .fillMaxSize()
                    // The rail does not sit over the photo, it sits beside it: the stage ends where the
                    // column starts, and so does the swipe between photos.
                    .padding(end = stageInsets.end)
                    .clipToBounds()
                    .background(ImagoUi.colors.workspace),
            ) { page ->
                val pageAsset = assets.getOrNull(page) ?: return@HorizontalPager
                val isActiveAsset = pageAsset.id == assetId
                Box(Modifier.fillMaxSize().background(ImagoUi.colors.workspace), contentAlignment = Alignment.Center) {
                    // What holds the photo's place stays until the stage has drawn it: the stage is opaque, and for
                    // the seconds between the photo being ready and its first frame it was a black screen.
                    var stageShown by remember(pageAsset.id, state.bitmap) { mutableStateOf(false) }
                    LaunchedEffect(pageAsset.id, state.bitmap) {
                        if (state.bitmap != null) {
                            delay(STAGE_FIRST_FRAME_LIMIT_MS)
                            stageShown = true
                        }
                    }
                    if (!isActiveAsset || state.bitmap == null || !stageShown) {
                        // A RAW from the phone takes seconds to develop, and its own full-size develop would queue
                        // behind the one the editor is already making: the phone's small look of it holds the place.
                        val quickRaw = isRawOriginal(null, pageAsset.fileName) && pageAsset.previewUrl.startsWith("content:")
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .apply { if (quickRaw) rawQuickPreview(pageAsset.previewUrl) else data(rememberEditorImageData(pageAsset)) }
                                .libraryAuth(pageAsset.apiKey)
                                .crossfade(false)
                                .build(),
                            contentDescription = pageAsset.fileName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ImagoUi.colors.workspace),
                        )
                        // The edit as the library already shows it, from its kept render: over the camera's own look
                        // as soon as the saved recipe is read, so that the wait is for the edited photo and not for
                        // another one. A photo the library has not developed yet has nothing to show here.
                        val saved = state.placeholderRecipe
                        if (quickRaw && isActiveAsset && saved != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(pageAsset.previewUrl)
                                    .size(EDITOR_PLACEHOLDER_PIXELS)
                                    .crossfade(false)
                                    .withRecipe(saved)
                                    .developedRawTile()
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    if (isActiveAsset && state.bitmap != null) {
                        val renderParameters = if (cropMode) {
                            state.renderParameters.copy(cropX = 0f, cropY = 0f, cropWidth = 1f, cropHeight = 1f)
                        } else {
                            state.renderParameters
                        }
                        // The stage. The photo, the frame and the gestures are three `fillMaxSize`
                        // children of a single container: outside crop it fills the screen, as it always
                        // did; while cropping it steps back by what the chrome takes, once and in one
                        // place. As long as all three read the same box, they cannot disagree again about
                        // where the photo is — which is what two copied `padding` chains guaranteed.
                        Box(
                            modifier = (
                                if (cropMode) {
                                    Modifier
                                        .fillMaxSize()
                                        .padding(top = stageInsets.top, bottom = stageInsets.bottom)
                                } else {
                                    Modifier.fillMaxSize()
                                }
                                ).onSizeChanged { stageSize = it },
                        ) {
                            PhotoCanvas(
                                bitmap = state.bitmap,
                                highPrecisionSource = state.highPrecisionSource,
                                parameters = renderParameters,
                                showOriginal = if (cropMode) false else state.showOriginal,
                                transform = if (cropMode) cropTransform else transform,
                                minZoom = if (cropMode) MIN_CROP_ZOOM else MIN_PHOTO_ZOOM,
                                // The channel comes from the already filtered list and not from
                                // `recipe.masks`: a mask that is off or has no adjustments does not
                                // reach the render, and the ones after it move up a channel.
                                maskOverlay = if (!cropMode && (state.maskOverlayPinned || maskFlashing || showingLuminanceMap)) {
                                    renderParameters.masks.indexOfFirst { it.id == state.selectedMaskId }
                                } else {
                                    -1
                                },
                                clipping = if (cropMode || visualizingSpots || showingLuminanceMap) ClippingWarning.NONE else state.clipping,
                                spots = if (visualizingSpots) state.retouchTool.spots else null,
                                luminanceMap = showingLuminanceMap && !cropMode,
                                background = ImagoUi.colors.workspace,
                                modifier = Modifier.fillMaxSize(),
                                onFirstFrame = { stageShown = true },
                            )
                            val guidesGeometry = maskFrameGeometry
                            if (guidingNow && !cropMode && guidesGeometry != null && stageSize != IntSize.Zero) {
                                UprightGuidesOverlay(
                                    guides = state.recipe?.geometry?.perspective?.guides.orEmpty(),
                                    bounds = photoBounds(
                                        surfaceWidth = stageSize.width,
                                        surfaceHeight = stageSize.height,
                                        imageWidth = imageSize.first,
                                        imageHeight = imageSize.second,
                                        transform = transform,
                                        quarterTurns = quarterTurns,
                                    ),
                                    geometry = guidesGeometry,
                                    photo = loupePhoto,
                                    finger = guideFinger,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (editingKey in PERSPECTIVE_ADJUSTMENTS && !cropMode && stageSize != IntSize.Zero) {
                                PerspectiveGrid(
                                    bounds = photoBounds(
                                        surfaceWidth = stageSize.width,
                                        surfaceHeight = stageSize.height,
                                        imageWidth = imageSize.first,
                                        imageHeight = imageSize.second,
                                        transform = transform,
                                        quarterTurns = quarterTurns,
                                    ),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            val maskToDraw = selectedMaskNow?.takeIf { maskingNow && !cropMode }
                            val maskGeometry = maskFrameGeometry
                            if (maskToDraw != null && maskGeometry != null && stageSize != IntSize.Zero) {
                                MaskOverlay(
                                    mask = maskToDraw,
                                    selectedComponent = state.selectedComponent,
                                    bounds = photoBounds(
                                        surfaceWidth = stageSize.width,
                                        surfaceHeight = stageSize.height,
                                        imageWidth = imageSize.first,
                                        imageHeight = imageSize.second,
                                        transform = transform,
                                        quarterTurns = quarterTurns,
                                    ),
                                    geometry = maskGeometry,
                                    modifier = Modifier.fillMaxSize(),
                                    // While Size or Feather is being dragged the circle sits in the middle
                                    // of the photo, which is the only way to see what the number means.
                                    brushCursor = if (state.isPainting) {
                                        (
                                            brushFinger ?: brushHover ?: if (editingKey == BrushSetting.SIZE || editingKey == BrushSetting.FEATHER) {
                                                Offset(stageSize.width / 2f, stageSize.height / 2f)
                                            } else {
                                                null
                                            }
                                            )?.let { BrushCursor(it, brushRadiusPx, state.brushTool.active.feather) }
                                    } else {
                                        null
                                    },
                                    samplingArea = samplingArea,
                                )
                            }
                            val retouchGeometry = maskFrameGeometry
                            if (state.isRetouching && state.showsRetouches && !cropMode && retouchGeometry != null && stageSize != IntSize.Zero) {
                                RetouchOverlay(
                                    retouches = state.recipe?.retouches.orEmpty(),
                                    selectedId = state.selectedRetouchId,
                                    extendable = state.extendableRetouchId != null && state.extendableRetouchId == state.selectedRetouchId,
                                    bounds = photoBounds(
                                        surfaceWidth = stageSize.width,
                                        surfaceHeight = stageSize.height,
                                        imageWidth = imageSize.first,
                                        imageHeight = imageSize.second,
                                        transform = transform,
                                        quarterTurns = quarterTurns,
                                    ),
                                    geometry = retouchGeometry,
                                    modifier = Modifier.fillMaxSize(),
                                    // As the masks' brush: in the middle while Size or Feather is dragged.
                                    brushCursor = (
                                        brushFinger ?: brushHover ?: if (editingKey == RetouchSetting.SIZE || editingKey == RetouchSetting.FEATHER) {
                                            Offset(stageSize.width / 2f, stageSize.height / 2f)
                                        } else {
                                            null
                                        }
                                        )?.let { BrushCursor(it, retouchRadiusPx, state.retouchTool.feather) },
                                )
                            }
                            if (cropMode && state.recipe != null) {
                                CropOverlay(
                                    imageWidth = state.bitmap.pixelWidth,
                                    imageHeight = state.bitmap.pixelHeight,
                                    rotation = state.recipe.geometry.rotation,
                                    cropRect = state.recipe.geometry.cropRect,
                                    lockedRatio = lockedCropRatio(
                                        state.recipe.geometry.aspectLock,
                                        state.bitmap.pixelWidth,
                                        state.bitmap.pixelHeight,
                                        state.recipe.geometry.rotation,
                                    ),
                                    aspectLabel = state.recipe.geometry.aspectLock,
                                    transform = cropTransform,
                                    gridDivisions = if (straightening) 9 else 3,
                                    onGestureStart = onCropGestureStart,
                                    onCropRectChange = onCropRectChange,
                                    onGestureFinished = onCropGestureFinished,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            // A single gesture block, not two. With the frame and the photo responding
                            // to the same finger, whoever decides whose gesture it is has to be the
                            // same `awaitFirstDown` — two sibling blocks would fight over the touch.
                            // Semantics is not composition: the texts are read before it.
                            val croppingDescription = stringResource(Res.string.editor_state_cropping)
                            val fitDescription = stringResource(Res.string.editor_state_fit)
                            val zoomDescription = stringResource(Res.string.editor_state_zoom, "%.1f".format(transform.zoom))
                            val zoomInAction = stringResource(Res.string.editor_action_zoom_in)
                            val fitAction = stringResource(Res.string.editor_action_fit)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .semantics {
                                        stateDescription = if (cropMode) {
                                            croppingDescription
                                        } else if (transform.isFit) {
                                            fitDescription
                                        } else {
                                            zoomDescription
                                        }
                                        // Pinch and double tap do not exist for TalkBack users.
                                        customActions = listOf(
                                            CustomAccessibilityAction(zoomInAction) {
                                                animateTransform(
                                                    PhotoTransform(zoom = DOUBLE_TAP_PHOTO_ZOOM),
                                                )
                                                true
                                            },
                                            CustomAccessibilityAction(fitAction) {
                                                animateTransform(PhotoTransform())
                                                true
                                            },
                                        )
                                    }
                                    // `transform` must NOT go into the keys: changing it relaunches the
                                    // block, and the new block's `awaitFirstDown` only resolves with a new
                                    // touch — fingers already down and dragging are never seen again. The
                                    // state is read from the snapshot, so it is always up to date. The
                                    // same goes for `cropMode` and the crop itself.
                                    .pointerInput(assetId) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            settleJob?.cancel()
                                            cropSettleJob?.cancel()

                                            val cropping = croppingNow
                                            val geometry = currentGeometry
                                            val minZoom =
                                                if (cropping) MIN_CROP_ZOOM else MIN_PHOTO_ZOOM
                                            val (imageWidth, imageHeight) =
                                                if (cropping) fullImageSize else imageSize
                                            var current = if (cropping) cropTransform else transform

                                            fun bounds(of: PhotoTransform) = photoBounds(
                                                surfaceWidth = size.width,
                                                surfaceHeight = size.height,
                                                imageWidth = imageWidth,
                                                imageHeight = imageHeight,
                                                transform = of,
                                                quarterTurns = quarterTurns,
                                                minZoom = minZoom,
                                            )

                                            // Only handles and edges move the frame. The inside became
                                            // photo like anywhere else — that is what makes "dragging
                                            // moves the image" hold everywhere.
                                            var handle: CropHandle? = null
                                            var workingCrop = geometry?.cropRect ?: CropRect()
                                            var frozenFrame: CropFrame? = null
                                            var pinching = false
                                            var moved = false

                                            if (cropping && geometry != null) {
                                                val frame = cropFrameOf(bounds(current), workingCrop)
                                                handle = hitCropHandle(
                                                    frame = frame,
                                                    position = down.position,
                                                    radius = cropHitRadius,
                                                )?.takeIf { it != CropHandle.MOVE }
                                                // Without a handle, the frame freezes: it stays still on
                                                // screen and it is the photo that moves underneath.
                                                if (handle == null) frozenFrame = frame
                                                // Opens the history entry for the whole gesture. A
                                                // touch that moves nothing leaves no mark —
                                                // `finishAdjustment` compares with the initial state.
                                                onCropGestureStart()
                                            }

                                            // The masks branch mirrors crop's, and for the same
                                            // reason: without a handle, the finger belongs to the
                                            // photo. What changes is the space — a mask handle lives
                                            // in image coordinates, not frame ones.
                                            val maskGeometry = maskFrameGeometry
                                            val activeMask = selectedMaskNow
                                                ?.takeIf { maskingNow && !cropping && maskGeometry != null }
                                            var maskHandle: MaskHandle? = null
                                            var activeComponent = selectedComponentNow
                                            // Painting owns every event of the gesture, the lift
                                            // included: a dab is a tap, and the tap would otherwise also
                                            // hide the interface.
                                            var brushing = false
                                            var lastBrushPoint = down.position
                                            // Sampling a range owns the gesture the same way: the lift
                                            // is the sample, a point or the area dragged.
                                            var sampling = false
                                            val samplingStart = down.position
                                            if (activeMask != null && maskGeometry != null) {
                                                val projection = MaskProjection(bounds(current), maskGeometry)
                                                // A touch beside the photo is not a dab or a sample, and so
                                                // it is not claimed: it stays a plain tap, the one that
                                                // brings the hidden interface back. Claiming every touch
                                                // left no way to show the panel again once it was hidden.
                                                val onPhoto = bounds(current).let { photo ->
                                                    down.position.x in photo.left..photo.right &&
                                                        down.position.y in photo.top..photo.bottom
                                                }
                                                maskHandle = maskHandlesOf(activeMask, projection, activeComponent, maskRotateGap)?.let {
                                                    hitMaskHandle(it, down.position, maskHitRadius)
                                                }
                                                // Another shape's pin takes the handles to it, and the
                                                // finger that landed on it already moves it, as in
                                                // Lightroom.
                                                if (maskHandle == null) {
                                                    hitMaskComponentPin(
                                                        mask = activeMask,
                                                        selectedComponent = activeComponent,
                                                        projection = projection,
                                                        position = down.position,
                                                        radius = maskHitRadius,
                                                    )?.let { pinned ->
                                                        activeComponent = pinned
                                                        maskActions.onFocusComponent(pinned)
                                                        maskHandle = MaskHandle.MOVE
                                                    }
                                                }
                                                if (maskHandle == null && paintingNow && onPhoto) {
                                                    val start = projection.toImage(down.position)
                                                    maskActions.onBrushStart(
                                                        activeMask.id,
                                                        start.x,
                                                        start.y,
                                                        projection.imageRadius(down.position, brushRadiusPx),
                                                    )
                                                    brushing = true
                                                    lastBrushPoint = down.position
                                                    brushFinger = down.position
                                                    maskTouchCount++
                                                    down.consume()
                                                }
                                                if (maskHandle == null && samplingNow && onPhoto) {
                                                    sampling = true
                                                    samplingArea = null
                                                    down.consume()
                                                }
                                                if (maskHandle != null) {
                                                    maskTouchCount++
                                                    maskActions.onBeginGesture(activeMask.id, uiText(Res.string.editor_mask_adjusted))
                                                }
                                            }

                                            // The Remove tool, the brush's way: a pin under the finger
                                            // is taken (the selected correction's source first), and
                                            // anywhere else on the photo a new correction is painted.
                                            var retouchPainting = false
                                            var retouchGrip: Pair<String, RetouchGrip>? = null
                                            var retouchGripMoved = false
                                            var retouchTouched = false
                                            var lastRetouchImage: Offset? = null
                                            var lastRetouchPoint = down.position
                                            retouchClaimedTouch[0] = false
                                            if (retouchingNow && !cropping && maskGeometry != null) {
                                                val projection = MaskProjection(bounds(current), maskGeometry)
                                                val onPhoto = bounds(current).let { photo ->
                                                    down.position.x in photo.left..photo.right &&
                                                        down.position.y in photo.top..photo.bottom
                                                }
                                                retouchGrip = if (showsRetouchesNow) {
                                                    hitRetouch(
                                                        retouchesNow,
                                                        selectedRetouchNow,
                                                        projection,
                                                        down.position,
                                                        maskHitRadius,
                                                        areaGrabbable = extendableRetouchNow == null || extendableRetouchNow != selectedRetouchNow,
                                                    )
                                                } else {
                                                    null
                                                }
                                                val grip = retouchGrip
                                                if (grip != null || onPhoto) retouchClaimedTouch[0] = true
                                                if (grip != null) {
                                                    if (grip.first != selectedRetouchNow) retouchActionsNow.onSelect(grip.first)
                                                    lastRetouchImage = projection.toImage(down.position)
                                                    down.consume()
                                                } else if (onPhoto) {
                                                    val start = projection.toImage(down.position)
                                                    retouchActionsNow.onStrokeStart(start.x, start.y, projection.imageRadius(down.position, retouchRadiusPx))
                                                    retouchPainting = true
                                                    retouchTouched = true
                                                    brushFinger = down.position
                                                    down.consume()
                                                }
                                            }

                                            // The guided Upright's guides, the masks' way: in image
                                            // coordinates, an end under the finger is dragged, and
                                            // elsewhere — with room for another — the finger draws a
                                            // new guide from where it landed.
                                            var guideGrip: GuideGrip? = null
                                            var workingGuides = currentGuides
                                            var guiding = false
                                            if (guidingNow && !cropping && maskGeometry != null) {
                                                val projection = MaskProjection(bounds(current), maskGeometry)
                                                guideGrip = hitGuideEnd(workingGuides, projection, down.position, guideHitRadius)
                                                if (guideGrip == null && workingGuides.size < MAX_UPRIGHT_GUIDES) {
                                                    val start = projection.toImage(down.position)
                                                    if (start.x in 0f..1f && start.y in 0f..1f) {
                                                        workingGuides = workingGuides + UprightGuide(start.x, start.y, start.x, start.y)
                                                        guideGrip = GuideGrip(workingGuides.lastIndex, 2)
                                                    }
                                                }
                                                if (guideGrip != null) {
                                                    guiding = true
                                                    perspectiveActions.onGuideGestureStart()
                                                    perspectiveActions.onGuidesChange(workingGuides)
                                                    guideFinger = down.position
                                                }
                                            }

                                            // `fullImageSize` and not `state.bitmap` for the same
                                            // reason: when the block started the bitmap could still
                                            // be null, and the aspect ratio got stuck at 1:1.
                                            val (sourceWidth, sourceHeight) = fullImageSize
                                            val lockedRatio = lockedCropRatio(
                                                aspectLock = geometry?.aspectLock,
                                                imageWidth = sourceWidth,
                                                imageHeight = sourceHeight,
                                                rotation = geometry?.rotation ?: 0,
                                            )
                                            val imageRatio = orientedImageRatio(
                                                imageWidth = sourceWidth,
                                                imageHeight = sourceHeight,
                                                rotation = geometry?.rotation ?: 0,
                                            )

                                            do {
                                                val event = awaitPointerEvent()
                                                val pressed = event.changes.filter { it.pressed }
                                                if (brushing) event.changes.forEach { it.consume() }
                                                if (pressed.size >= 2 && brushing) {
                                                    // Two fingers are for moving the photo, as in
                                                    // Lightroom: the stroke they interrupted goes away.
                                                    maskActions.onBrushCancel()
                                                    brushing = false
                                                    brushFinger = null
                                                }
                                                if (sampling) event.changes.forEach { it.consume() }
                                                if (pressed.size >= 2 && sampling) {
                                                    // Two fingers move the photo: the sample they
                                                    // interrupted is not taken.
                                                    sampling = false
                                                    samplingArea = null
                                                }
                                                if (sampling) {
                                                    val change = event.changes.firstOrNull() ?: continue
                                                    if ((change.position - samplingStart).getDistance() > viewConfiguration.touchSlop) {
                                                        samplingArea = samplingStart to change.position
                                                    }
                                                    continue
                                                }
                                                if (brushing && activeMask != null && maskGeometry != null) {
                                                    val change = event.changes.firstOrNull() ?: continue
                                                    val projection = MaskProjection(bounds(current), maskGeometry)
                                                    // Every position the pointer passed through, not only
                                                    // this frame's: a fast stroke stays a curve.
                                                    val positions = change.historical.map { it.position } + change.position
                                                    positions.forEach { position ->
                                                        val travelled = (position - lastBrushPoint).getDistance()
                                                        if (travelled >= brushRadiusPx * BRUSH_POINT_SPACING || (!change.pressed && travelled > 0f)) {
                                                            val point = projection.toImage(position)
                                                            maskActions.onBrushTo(activeMask.id, point.x, point.y)
                                                            lastBrushPoint = position
                                                        }
                                                    }
                                                    brushFinger = change.position
                                                    continue
                                                }
                                                if (retouchPainting || retouchGrip != null) event.changes.forEach { it.consume() }
                                                if (pressed.size >= 2 && retouchPainting) {
                                                    // Two fingers move the photo: the correction they
                                                    // interrupted goes away, as a brush stroke does.
                                                    retouchActionsNow.onStrokeCancel()
                                                    retouchPainting = false
                                                    brushFinger = null
                                                }
                                                if (pressed.size >= 2) retouchGrip = null
                                                if (retouchPainting && maskGeometry != null) {
                                                    val change = event.changes.firstOrNull() ?: continue
                                                    val projection = MaskProjection(bounds(current), maskGeometry)
                                                    val positions = change.historical.map { it.position } + change.position
                                                    positions.forEach { position ->
                                                        val travelled = (position - lastRetouchPoint).getDistance()
                                                        if (travelled >= retouchRadiusPx * BRUSH_POINT_SPACING || (!change.pressed && travelled > 0f)) {
                                                            val point = projection.toImage(position)
                                                            retouchActionsNow.onStrokeTo(point.x, point.y)
                                                            lastRetouchPoint = position
                                                        }
                                                    }
                                                    brushFinger = change.position
                                                    continue
                                                }
                                                val grip = retouchGrip
                                                if (grip != null && maskGeometry != null) {
                                                    val change = pressed.firstOrNull() ?: continue
                                                    // A tap on a pin only selects: the correction moves
                                                    // once the finger has really travelled.
                                                    if (!retouchGripMoved && (change.position - down.position).getDistance() < viewConfiguration.touchSlop) continue
                                                    retouchGripMoved = true
                                                    retouchTouched = true
                                                    val projection = MaskProjection(bounds(current), maskGeometry)
                                                    val now = projection.toImage(change.position)
                                                    val retouch = retouchesNow.firstOrNull { it.id == grip.first } ?: continue
                                                    when (grip.second) {
                                                        RetouchGrip.SOURCE -> retouch.pin()?.let { (x, y) ->
                                                            retouchActionsNow.onMoveSource(retouch.id, now.x - x, now.y - y)
                                                        }
                                                        RetouchGrip.AREA -> lastRetouchImage?.let { last ->
                                                            retouchActionsNow.onMove(retouch.id, now.x - last.x, now.y - last.y)
                                                        }
                                                    }
                                                    lastRetouchImage = now
                                                    continue
                                                }
                                                if (pressed.size >= 2) {
                                                    // A second finger abandons the frame and becomes
                                                    // the pinch. From here there is no going back:
                                                    // returning the gesture to the frame when a finger
                                                    // lifts would jump where it was.
                                                    if (handle != null) {
                                                        handle = null
                                                        frozenFrame = cropFrameOf(bounds(current), workingCrop)
                                                    }
                                                    // The same abandonment for the mask: without it a
                                                    // radius would be left half pulled by the pinch.
                                                    maskHandle = null
                                                    guideGrip = null
                                                    guideFinger = null
                                                    pinching = true
                                                    val centroid = event.calculateCentroid(useCurrent = true)
                                                    if (centroid != Offset.Unspecified) {
                                                        val panChange = event.calculatePan()
                                                        current = current.pinch(
                                                            // This frame's ratio, of the order of 1.005 —
                                                            // it accumulates, never compared with a threshold.
                                                            zoomChange = event.calculateZoom(),
                                                            panChangeX = panChange.x,
                                                            panChangeY = panChange.y,
                                                            centroidX = centroid.x,
                                                            centroidY = centroid.y,
                                                            surfaceWidth = size.width,
                                                            surfaceHeight = size.height,
                                                            imageWidth = imageWidth,
                                                            imageHeight = imageHeight,
                                                            quarterTurns = quarterTurns,
                                                            minZoom = minZoom,
                                                        )
                                                        val frame = frozenFrame
                                                        if (cropping && frame != null) {
                                                            current = current.clampedToCropFrame(
                                                                stageWidth = size.width,
                                                                stageHeight = size.height,
                                                                imageWidth = imageWidth,
                                                                imageHeight = imageHeight,
                                                                quarterTurns = quarterTurns,
                                                                frame = frame,
                                                            )
                                                            cropTransform = current
                                                            workingCrop = cropRectOf(bounds(current), frame)
                                                            onCropRectChange(workingCrop)
                                                        } else {
                                                            transform = current
                                                        }
                                                        moved = true
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                } else if (maskHandle != null && !pinching &&
                                                    activeMask != null && maskGeometry != null
                                                ) {
                                                    val change = pressed.firstOrNull() ?: continue
                                                    val projection = MaskProjection(bounds(current), maskGeometry)
                                                    val now = projection.toImage(change.position)
                                                    val centre = activeMask.centreInImage(activeComponent)
                                                    val aspect = maskGeometry.imageAspect
                                                    when (maskHandle) {
                                                        MaskHandle.MOVE -> {
                                                            val before = projection.toImage(change.previousPosition)
                                                            maskActions.onMove(
                                                                activeMask.id,
                                                                now.x - before.x,
                                                                now.y - before.y,
                                                            )
                                                        }
                                                        MaskHandle.ROTATE -> if (centre != null) {
                                                            maskActions.onRotate(
                                                                activeMask.id,
                                                                maskAngleFrom(
                                                                    centreX = centre.x,
                                                                    centreY = centre.y,
                                                                    pointX = now.x,
                                                                    pointY = now.y,
                                                                    aspect = aspect,
                                                                    handleOffset = activeMask.rotateHandleOffset(activeComponent),
                                                                ),
                                                            )
                                                        }
                                                        // Absolute and not incremental: that way the
                                                        // handle stays under the finger instead of drifting.
                                                        else -> if (centre != null) {
                                                            val local = maskLocalOffset(
                                                                centreX = centre.x,
                                                                centreY = centre.y,
                                                                pointX = now.x,
                                                                pointY = now.y,
                                                                angleDegrees = activeMask.angleInImage(activeComponent),
                                                                aspect = aspect,
                                                            )
                                                            when (maskHandle) {
                                                                MaskHandle.RADIUS_X ->
                                                                    maskActions.onSetRadius(activeMask.id, abs(local.x), null)
                                                                MaskHandle.RADIUS_Y ->
                                                                    maskActions.onSetRadius(activeMask.id, null, abs(local.y))
                                                                else ->
                                                                    maskActions.onSetWidth(activeMask.id, abs(local.y) * 2f)
                                                            }
                                                        }
                                                    }
                                                    moved = true
                                                    change.consume()
                                                } else if (guideGrip != null && !pinching && maskGeometry != null) {
                                                    val change = pressed.firstOrNull() ?: continue
                                                    val grip = guideGrip
                                                    val point = MaskProjection(bounds(current), maskGeometry).toImage(change.position)
                                                    workingGuides = workingGuides.mapIndexed { index, guide ->
                                                        if (index != grip.index) {
                                                            guide
                                                        } else {
                                                            guide.withEnd(grip.end, point.x.coerceIn(0f, 1f), point.y.coerceIn(0f, 1f))
                                                        }
                                                    }
                                                    perspectiveActions.onGuidesChange(workingGuides)
                                                    guideFinger = change.position
                                                    change.consume()
                                                } else if (handle != null && !pinching) {
                                                    val change = pressed.firstOrNull() ?: continue
                                                    val delta = change.position - change.previousPosition
                                                    // The delta is normalised by the photo's REAL
                                                    // rectangle, not by the fit: with zoom, a finger
                                                    // pixel no longer meant the same in crop.
                                                    val drawn = bounds(current)
                                                    workingCrop = workingCrop.dragged(
                                                        handle = handle,
                                                        deltaX = delta.x / drawn.width.coerceAtLeast(1f),
                                                        deltaY = delta.y / drawn.height.coerceAtLeast(1f),
                                                        lockedPixelRatio = lockedRatio,
                                                        imagePixelRatio = imageRatio,
                                                    )
                                                    onCropRectChange(workingCrop)
                                                    moved = true
                                                    change.consume()
                                                } else if (pressed.size == 1 && !pinching &&
                                                    (cropping || !current.isFit)
                                                ) {
                                                    val change = pressed.first()
                                                    val delta = change.position - change.previousPosition
                                                    current = current.drag(
                                                        deltaX = delta.x,
                                                        deltaY = delta.y,
                                                        surfaceWidth = size.width,
                                                        surfaceHeight = size.height,
                                                        imageWidth = imageWidth,
                                                        imageHeight = imageHeight,
                                                        quarterTurns = quarterTurns,
                                                        minZoom = minZoom,
                                                    )
                                                    val frame = frozenFrame
                                                    if (cropping && frame != null) {
                                                        current = current.clampedToCropFrame(
                                                            stageWidth = size.width,
                                                            stageHeight = size.height,
                                                            imageWidth = imageWidth,
                                                            imageHeight = imageHeight,
                                                            quarterTurns = quarterTurns,
                                                            frame = frame,
                                                        )
                                                        cropTransform = current
                                                        // The frame stayed still on screen; what
                                                        // changed was the image under it, and that is
                                                        // where the new crop comes from.
                                                        workingCrop = cropRectOf(bounds(current), frame)
                                                        onCropRectChange(workingCrop)
                                                    } else {
                                                        transform = current
                                                    }
                                                    moved = true
                                                    change.consume()
                                                }
                                            } while (event.changes.any { it.pressed })

                                            if (cropping && geometry != null) onCropGestureFinished()
                                            if (maskHandle != null) onAdjustmentFinished()
                                            if (brushing) {
                                                brushFinger = null
                                                onAdjustmentFinished()
                                            }
                                            if (sampling && activeMask != null && maskGeometry != null) {
                                                val projection = MaskProjection(bounds(current), maskGeometry)
                                                val area = samplingArea
                                                if (area == null) {
                                                    val point = projection.toImage(samplingStart)
                                                    if (point.x in 0f..1f && point.y in 0f..1f) {
                                                        maskActions.onRangeSample(activeMask.id, point.x, point.y, 0f, 0f)
                                                        maskTouchCount++
                                                    }
                                                } else {
                                                    // The corners on the photo; under a rotation the area
                                                    // read is the rectangle that holds them both.
                                                    val first = projection.toImage(area.first)
                                                    val second = projection.toImage(area.second)
                                                    val left = kotlin.math.min(first.x, second.x).coerceIn(0f, 1f)
                                                    val right = kotlin.math.max(first.x, second.x).coerceIn(0f, 1f)
                                                    val top = kotlin.math.min(first.y, second.y).coerceIn(0f, 1f)
                                                    val bottom = kotlin.math.max(first.y, second.y).coerceIn(0f, 1f)
                                                    if (right > left && bottom > top) {
                                                        maskActions.onRangeSample(
                                                            activeMask.id,
                                                            (left + right) / 2f,
                                                            (top + bottom) / 2f,
                                                            right - left,
                                                            bottom - top,
                                                        )
                                                        maskTouchCount++
                                                    }
                                                }
                                                samplingArea = null
                                            }
                                            if (guiding) {
                                                guideFinger = null
                                                perspectiveActions.onGuideGestureEnd()
                                            }
                                            if (retouchTouched) {
                                                brushFinger = null
                                                retouchActionsNow.onGestureFinished()
                                            }
                                            if (moved) {
                                                val settled = current.settle(
                                                    surfaceWidth = size.width,
                                                    surfaceHeight = size.height,
                                                    imageWidth = imageWidth,
                                                    imageHeight = imageHeight,
                                                    quarterTurns = quarterTurns,
                                                    minZoom = minZoom,
                                                )
                                                if (cropping) {
                                                    if (settled != current) cropTransform = settled
                                                    // Releasing a gesture does not reframe, whether it
                                                    // comes from the frame or the photo: if someone
                                                    // zoomed in to hit an edge, throwing them back to
                                                    // the whole view would undo their work. Whoever
                                                    // wants the whole photo again has the double tap
                                                    // and the reset button.
                                                } else if (settled != current) {
                                                    animateTransform(settled)
                                                }
                                            }
                                        }
                                    }
                                    // The mouse wheel does the zoom the pinch does, with the same maths
                                    // and around the cursor. The phone has no wheel; on a mouse or
                                    // touchpad it is the obvious gesture.
                                    .pointerInput(assetId) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                when (event.type) {
                                                    PointerEventType.Move -> if (event.changes.none { it.pressed }) {
                                                        brushHover = event.changes.firstOrNull()?.position
                                                    }
                                                    PointerEventType.Exit -> brushHover = null
                                                    else -> Unit
                                                }
                                                if (event.type != PointerEventType.Scroll) continue
                                                val change = event.changes.firstOrNull() ?: continue
                                                val delta = change.scrollDelta.y
                                                if (delta == 0f) continue
                                                change.consume()
                                                settleJob?.cancel()
                                                cropSettleJob?.cancel()
                                                val cropping = croppingNow
                                                val (imageWidth, imageHeight) = if (cropping) fullImageSize else imageSize
                                                val minZoom = if (cropping) MIN_CROP_ZOOM else MIN_PHOTO_ZOOM
                                                val current = if (cropping) cropTransform else transform
                                                val zoomed = current.pinch(
                                                    // Wheel up zooms in; one step is an eighth, which
                                                    // gives a smooth approach without jumps.
                                                    zoomChange = exp(-delta * 0.125f),
                                                    panChangeX = 0f,
                                                    panChangeY = 0f,
                                                    centroidX = change.position.x,
                                                    centroidY = change.position.y,
                                                    surfaceWidth = size.width,
                                                    surfaceHeight = size.height,
                                                    imageWidth = imageWidth,
                                                    imageHeight = imageHeight,
                                                    quarterTurns = quarterTurns,
                                                    elastic = false,
                                                    minZoom = minZoom,
                                                )
                                                if (cropping) cropTransform = zoomed else transform = zoomed
                                            }
                                        }
                                    }
                                    .pointerInput(assetId) {
                                        detectTapGestures(
                                            onTap = {
                                                // While cropping, a tap cannot hide the interface:
                                                // the frame is being worked on, and its way out is
                                                // in the panel.
                                                if (!croppingNow && !retouchClaimedTouch[0]) chromeHidden = !chromeHidden
                                            },
                                            onDoubleTap = { position ->
                                                // Two dabs, not a zoom: in the Remove tool the photo
                                                // zooms with two fingers.
                                                if (retouchClaimedTouch[0]) return@detectTapGestures
                                                if (croppingNow) {
                                                    reframeRequest++
                                                } else {
                                                    val (imageWidth, imageHeight) = imageSize
                                                    animateTransform(
                                                        transform.toggleDoubleTap(
                                                            tapX = position.x,
                                                            tapY = position.y,
                                                            surfaceWidth = size.width,
                                                            surfaceHeight = size.height,
                                                            imageWidth = imageWidth,
                                                            imageHeight = imageHeight,
                                                            quarterTurns = quarterTurns,
                                                        ),
                                                    )
                                                }
                                                gestureHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onLongPress = {
                                                if (croppingNow || retouchClaimedTouch[0]) return@detectTapGestures
                                                gestureHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onShowOriginal(true)
                                            },
                                            onPress = {
                                                if (croppingNow) return@detectTapGestures
                                                tryAwaitRelease()
                                                onShowOriginal(false)
                                            },
                                        )
                                    },
                            )
                            val pickerGeometry = maskFrameGeometry
                            if (state.isPickingWhiteBalance && !cropMode && pickerGeometry != null &&
                                loupePhoto != null && stageSize != IntSize.Zero
                            ) {
                                WhiteBalancePickerOverlay(
                                    bounds = photoBounds(
                                        surfaceWidth = stageSize.width,
                                        surfaceHeight = stageSize.height,
                                        imageWidth = imageSize.first,
                                        imageHeight = imageSize.second,
                                        transform = transform,
                                        quarterTurns = quarterTurns,
                                    ),
                                    geometry = pickerGeometry,
                                    photo = loupePhoto,
                                    onPick = whiteBalanceActions.onPick,
                                    onAccept = whiteBalanceActions.onAccept,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    if (isActiveAsset && state.isLoading) {
                        // A RAW is developed before it can be edited, which takes longer than a JPEG; saying
                        // so keeps the wait from looking like a fault.
                        val raw = isRawOriginal(null, pageAsset.fileName)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Md),
                        ) {
                            CircularProgressIndicator(color = ImagoUi.colors.emphasis)
                            if (raw) {
                                Text(
                                    text = stringResource(Res.string.editor_developing_raw),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ImagoUi.colors.secondaryText,
                                )
                            }
                        }
                    }
                    if (isActiveAsset && state.error != null) {
                        // An error must never be left without a way out. The recipe is still saved
                        // locally, so all that is left is fetching the preview again.
                        Surface(
                            color = ImagoUi.colors.elevated,
                            shape = RoundedCornerShape(ImagoRadii.Medium),
                            modifier = Modifier.padding(ImagoSpacing.Xxl),
                        ) {
                            Column(
                                modifier = Modifier.padding(ImagoSpacing.Lg),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
                            ) {
                                Text(text = state.error.resolve(), color = ImagoUi.colors.secondaryText)
                                TextButton(onClick = onRetry) { Text(stringResource(Res.string.editor_try_again)) }
                            }
                        }
                    }
                }
            }

            }
            // The system draws its bar's icons for the theme, across the stage and the rail alike, so
            // they cannot follow a stage of the opposite kind: they get the theme's ground to sit on.
            if (stage.isLight != ImagoUi.colors.isLight) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(ImagoUi.colors.navigation),
                )
            }

            // The panel and the toolbar are a single piece stacked at the bottom. Aligning them
            // separately put the bar over the panel's bottom.
            AnimatedVisibility(
                // In a rail it is always in view: beside the photo it covers nothing, and hiding it
                // would only resize the stage.
                visible = rail || !chromeHidden,
                modifier = Modifier
                    .align(if (rail) Alignment.TopEnd else Alignment.BottomCenter)
                    .then(
                        if (rail) {
                            Modifier.width(railWidth).fillMaxHeight().statusBarsPadding()
                        } else {
                            Modifier
                        },
                    ),
                enter = fadeIn(imagoTween(ImagoMotion.Default)) +
                    slideInVertically(imagoTween(ImagoMotion.Default)) { it / 3 },
                exit = fadeOut(imagoTween(ImagoMotion.Fast)) +
                    slideOutVertically(imagoTween(ImagoMotion.Fast)) { it / 3 },
            ) {
                // `navigationBarsPadding` moved down from `AnimatedVisibility` to here, and it is the
                // `Column` that is measured — not the container. `slideInVertically` moves the child
                // inside a container that clips it during the transition: measuring from outside would
                // give a height growing frame by frame, and the stage trembling with it.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .then(if (rail) Modifier.fillMaxSize() else Modifier)
                        // The order is not indifferent: `onSizeChanged` reports the size of what is
                        // below it in the chain. With the padding outside, the navigation bar was left
                        // out of the count and the stage stepped back less than it should.
                        .onSizeChanged { measured ->
                            // In a rail there is nothing to measure: the column is as tall as the screen
                            // and what the stage needs to know is its width, which is already known.
                            if (rail) return@onSizeChanged
                            val height = with(chromeDensity) { measured.height.toDp() }
                            if (height > 0.dp && height != chromeInsets.bottom) {
                                chromeInsets = chromeInsets.copy(bottom = height)
                            }
                        },
                ) {
                    // They float over the photo, but live inside the column being measured — that is
                    // how they look like they are on top and still count for the stage's step back.
                    // Seeing them cover the image was the defect being fixed.
                    if (cropMode && state.recipe != null) {
                        CropActionRow(
                            rotation = state.recipe.geometry.rotation,
                            mirrorH = state.recipe.geometry.mirrorH,
                            mirrorV = state.recipe.geometry.mirrorV,
                            canReset = state.recipe.geometry != Geometry(),
                            onRotateClockwise = onRotateClockwise,
                            onToggleMirrorHorizontal = onToggleMirrorHorizontal,
                            onToggleMirrorVertical = onToggleMirrorVertical,
                            onReset = {
                                onResetGeometry()
                                reframeRequest++
                            },
                            modifier = Modifier.padding(bottom = ImagoSpacing.Sm),
                        )
                        StraightenRuler(
                            degrees = state.renderParameters.straighten,
                            onDegrees = onStraighten,
                            onDragStart = { straightening = true },
                            onDragEnd = {
                                straightening = false
                                onAdjustmentFinished()
                            },
                            onReset = onResetStraighten,
                            modifier = Modifier.padding(bottom = ImagoSpacing.Sm),
                        )
                    }
                    if (rail || shownDrawerHeight > 0.dp) AdjustmentPanel(
                        state = state,
                        // In the drawer it is as tall as the drawer is open; in the rail it is all
                        // that is left between the top tools and the bottom bar.
                        modifier = if (rail) {
                            Modifier.fillMaxWidth().weight(1f)
                        } else {
                            Modifier.fillMaxWidth().height(shownDrawerHeight)
                        },
                        rail = rail,
                        handle = if (rail) {
                            null
                        } else {
                            Modifier.drawerHandle(
                                height = { handleDragHeight ?: drawerHeight.value },
                                normal = panelHeight.value,
                                expanded = expandedPanelHeight.value,
                                onDrag = { handleDragHeight = it },
                                onSettle = { detent, from ->
                                    drawer = detent
                                    drawerHeight.snapTo(from)
                                    handleDragHeight = null
                                    drawerHeight.animateTo(
                                        when (detent) {
                                            DrawerDetent.CLOSED -> 0f
                                            DrawerDetent.NORMAL -> panelHeight.value
                                            DrawerDetent.EXPANDED -> expandedPanelHeight.value
                                        },
                                        drawerMotion,
                                    )
                                },
                                onToggle = {
                                    drawer = if (drawer == DrawerDetent.EXPANDED || expandedPanelHeight <= panelHeight) {
                                        DrawerDetent.NORMAL
                                    } else {
                                        DrawerDetent.EXPANDED
                                    }
                                },
                                onClose = { drawer = DrawerDetent.CLOSED },
                            )
                        },
                        editingKey = editingKey,
                        onEditing = { key ->
                            editingKey = key
                            (key as? Adjustment)?.let { lastAdjustment = it }
                        },
                        onSelectPanel = onSelectPanel,
                        onSelectSheet = onSelectSheet,
                        onRestoreHistory = onRestoreHistory,
                        onReset = onReset,
                        canReset = canReset,
                        versionActions = versionActions,
                        onApplyConflict = onApplyConflict,
                        onAdjustment = onAdjustment,
                        onAdjustmentFinished = onAdjustmentFinished,
                        onResetAdjustment = onResetAdjustment,
                        onSelectHslBand = onSelectHslBand,
                        onSelectCurveChannel = onSelectCurveChannel,
                        onToggleClippingShadows = onToggleClippingShadows,
                        onToggleClippingHighlights = onToggleClippingHighlights,
                        onAddCurvePoint = onAddCurvePoint,
                        onMoveCurvePoint = onMoveCurvePoint,
                        onRemoveCurvePoint = onRemoveCurvePoint,
                        onResetCurve = onResetCurve,
                        onHsl = onHsl,
                        onResetHsl = onResetHsl,
                        onSelectCropAspect = onSelectCropAspect,
                        onResetCrop = onResetCrop,
                        onStraighten = onStraighten,
                        onResetStraighten = onResetStraighten,
                        onRotateClockwise = onRotateClockwise,
                        onToggleMirrorHorizontal = onToggleMirrorHorizontal,
                        onToggleMirrorVertical = onToggleMirrorVertical,
                        onResetGeometry = onResetGeometry,
                        maskActions = placedMaskActions,
                        retouchActions = retouchActions,
                        colorGradeActions = colorGradeActions,
                        perspectiveActions = perspectiveActions,
                        whiteBalanceActions = whiteBalanceActions,
                    )
                    val openTool = when (state.sheet) {
                        EditorSheet.CROP, EditorSheet.PERSPECTIVE -> EditorTool.CROP
                        EditorSheet.HISTORY -> EditorTool.HISTORY
                        EditorSheet.REMOVE -> EditorTool.REMOVE
                        else -> EditorTool.ADJUSTMENTS
                    }
                    EditorToolBar(
                        selected = openTool.takeIf { rail || drawer != DrawerDetent.CLOSED },
                        tools = editorTools(recipeMode),
                        onSelect = { tool ->
                            when (val tap = toolTap(tool, openTool, drawer, rail)) {
                                ToolTap.OpenLibrary -> showRecipeLibrary = true
                                ToolTap.Close -> drawer = DrawerDetent.CLOSED
                                is ToolTap.Open -> {
                                    // The drawer was lowered to see the photo, and its tool is still the
                                    // one open: raising it again must land where it was — the mask being
                                    // adjusted, the curve — and not on the tool's first sheet.
                                    val reopening = !rail && drawer == DrawerDetent.CLOSED && tool == openTool
                                    if (!reopening) onSelectSheet(tap.sheet)
                                    if (drawer == DrawerDetent.CLOSED) drawer = DrawerDetent.NORMAL
                                }
                            }
                        },
                        modifier = Modifier.alpha(if (rail || editingKey == null) 1f else 0f),
                    )
                }
            }

            val curvePoints = state.recipe?.editableCurvePoints(state.curveChannel)
            if (toolsVisible && state.sheet == EditorSheet.CURVE && curvePoints != null) {
                CurveOverlay(
                    lut = when (state.curveChannel) {
                        CurveChannel.RGB -> state.renderParameters.toneCurveRgb
                        CurveChannel.RED -> state.renderParameters.toneCurveRed
                        CurveChannel.GREEN -> state.renderParameters.toneCurveGreen
                        CurveChannel.BLUE -> state.renderParameters.toneCurveBlue
                    },
                    color = state.curveChannel.curveColor(ImagoUi.colors.onImage),
                    points = curvePoints,
                    onEditing = { editingKey = it },
                    onAddPoint = onAddCurvePoint,
                    onMovePoint = onMoveCurvePoint,
                    onRemovePoint = onRemoveCurvePoint,
                    onGestureFinished = onAdjustmentFinished,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = stageInsets.top,
                            bottom = stageInsets.bottom,
                            end = stageInsets.end,
                        )
                        .padding(ImagoSpacing.Lg),
                )
            }

            // With a value being dragged, the panel left — only the parameter, the value and the ruler
            // stay, over the whole photo.
            val focused = editingKey as? Adjustment
            AnimatedVisibility(
                visible = focused != null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = ImagoSpacing.Xxxl, end = stageInsets.end),
                enter = fadeIn(imagoTween(ImagoMotion.Instant)),
                exit = fadeOut(imagoTween(ImagoMotion.Instant)),
            ) {
                focused?.let { adjustment ->
                    val value = state.valueOf(adjustment)
                    FocusedAdjustmentScale(
                        label = adjustment.label(),
                        valueText = state.formatValue(adjustment, value),
                        value = value,
                        range = adjustment.range,
                        tint = when (adjustment) {
                            Adjustment.TEMPERATURE, Adjustment.EXPOSURE -> ImagoScaleTint.TEMPERATURE
                            Adjustment.TINT -> ImagoScaleTint.TINT
                            else -> ImagoScaleTint.NEUTRAL
                        },
                        formatBound = { state.formatValue(adjustment, it) },
                    )
                }
            }

            AnimatedVisibility(
                visible = !chromeHidden,
                // The bar belongs to the photo, not to the screen. Full width it crossed the rail and put
                // its actions — compare, undo, redo, menu — exactly over the row of categories, which
                // could no longer be tapped. It ends where the photo ends.
                modifier = Modifier.align(Alignment.TopCenter).padding(end = stageInsets.end),
                enter = fadeIn(imagoTween(ImagoMotion.Fast)),
                exit = fadeOut(imagoTween(ImagoMotion.Fast)),
            ) {
            // The bar already applies `WindowInsets.statusBars` inside, so the measured height
            // includes the status bar — and that is why the stage stopped taking
            // `statusBarsPadding()`, which counted it a second time.
            TopAppBar(
                modifier = Modifier.onSizeChanged { measured ->
                    val height = with(chromeDensity) { measured.height.toDp() }
                    if (height > 0.dp && height != chromeInsets.top) {
                        chromeInsets = chromeInsets.copy(top = height)
                    }
                },
                windowInsets = WindowInsets.statusBars,
                title = {
                    if (recipeMode) {
                        RecipeEditTitle(state)
                    } else {
                        AutoSaveStatus(
                            isSaving = state.isSaving,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = when {
                                compositionMode -> stringResource(Res.string.editor_cancel_edit)
                                recipeMode -> stringResource(Res.string.editor_back_to_recipes)
                                else -> stringResource(Res.string.editor_back_to_library)
                            },
                        )
                    }
                },
                actions = {
                    if (compositionMode) {
                        TextButton(onClick = onConfirm, enabled = state.recipe != null) { Text(stringResource(Res.string.editor_apply)) }
                    }
                    // The long press shows the original, but a hidden gesture cannot be the only way
                    // to compare: this button does exactly the same.
                    IconButton(
                        onClick = { onShowOriginal(!state.showOriginal) },
                        enabled = state.bitmap != null,
                    ) {
                        Icon(
                            imageVector = if (state.showOriginal) {
                                Icons.Outlined.Visibility
                            } else {
                                Icons.Outlined.VisibilityOff
                            },
                            contentDescription = if (state.showOriginal) {
                                stringResource(Res.string.editor_show_edited)
                            } else {
                                stringResource(Res.string.editor_show_original)
                            },
                        )
                    }
                    IconButton(onClick = onUndo, enabled = state.canUndo) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = stringResource(Res.string.editor_undo))
                    }
                    IconButton(onClick = onRedo, enabled = state.canRedo) {
                        Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = stringResource(Res.string.editor_redo))
                    }
                    // Export is not a tool — it is where the photo goes when it is done — and so it
                    // sits up here and not in the bar of tools. Editing a recipe, Save takes its place.
                    if (recipeMode) {
                        TextButton(
                            onClick = { recipeActions?.onSave?.invoke() },
                            // A recipe that is not the user's yet can always be saved — that is how
                            // it becomes theirs; one that is only saves when something changed.
                            enabled = state.recipe != null && !state.needsNewerApp &&
                                (state.hasUnsavedRecipeChanges || state.recipeEdit?.saved == null),
                        ) { Text(stringResource(Res.string.editor_tool_save)) }
                    } else if (!compositionMode) {
                        IconButton(
                            onClick = { showExportDialog = true },
                            enabled = state.bitmap != null && !state.isExporting,
                        ) {
                            // Save, not share: what the dialog does first is keep the edit — on the
                            // phone, in Immich. Sharing is one of the ways out inside it.
                            Icon(Icons.Outlined.Save, contentDescription = stringResource(Res.string.editor_tool_export))
                        }
                    }
                    Box {
                        IconButton(onClick = { showContextMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(Res.string.editor_more_options))
                        }
                        DropdownMenu(
                            expanded = showContextMenu,
                            onDismissRequest = { showContextMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.editor_copy_recipe)) },
                                enabled = state.recipe != null,
                                onClick = {
                                    showContextMenu = false
                                    onCopyRecipe()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.editor_paste_recipe)) },
                                enabled = state.canPasteRecipe && state.recipe != null,
                                onClick = {
                                    showContextMenu = false
                                    onPasteRecipe()
                                },
                            )
                            // Editing a recipe, saving it "to recipes" is what Save and Duplicate already do.
                            if (!recipeMode) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.editor_save_to_recipes)) },
                                    enabled = state.recipe != null,
                                    onClick = {
                                        showContextMenu = false
                                        showSaveRecipeDialog = true
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.editor_recipe_library)) },
                                onClick = {
                                    showContextMenu = false
                                    showRecipeLibrary = true
                                },
                            )
                            recipeActions?.let { actions ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.editor_duplicate)) },
                                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                    enabled = state.recipe != null && !state.needsNewerApp,
                                    onClick = {
                                        showContextMenu = false
                                        actions.onDuplicate()
                                    },
                                )
                                // A filter is not the user's to delete, and a new recipe has nothing yet.
                                if (state.recipeEdit?.saved != null) {
                                    if (actions.canShare) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(Res.string.editor_recipe_share)) },
                                            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                            enabled = state.recipe != null && !state.needsNewerApp,
                                            onClick = {
                                                showContextMenu = false
                                                actions.onExport(RecipeDelivery.SHARE)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.editor_save_as)) },
                                        leadingIcon = { Icon(Icons.Outlined.Save, contentDescription = null) },
                                        enabled = state.recipe != null && !state.needsNewerApp,
                                        onClick = {
                                            showContextMenu = false
                                            actions.onExport(RecipeDelivery.SAVE)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.editor_delete), color = ImagoUi.colors.danger) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = ImagoUi.colors.danger)
                                        },
                                        onClick = {
                                            showContextMenu = false
                                            actions.onDelete()
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = stage.text,
                    navigationIconContentColor = stage.text,
                    actionIconContentColor = stage.text,
                ),
            )
            }

            // Comparison has to announce itself, or it is mistaken for the photo reloading.
            AnimatedVisibility(
                visible = state.showOriginal,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    // Centred over the photo and not over the screen: with the rail mounted, the middle
                    // of the two is not the same place.
                    .padding(top = 72.dp, end = stageInsets.end),
                enter = fadeIn(imagoTween(ImagoMotion.Instant)),
                exit = fadeOut(imagoTween(ImagoMotion.Instant)),
            ) {
                Text(
                    text = stringResource(Res.string.editor_original),
                    style = MaterialTheme.typography.labelLarge,
                    color = ImagoUi.colors.onImage,
                    modifier = Modifier
                        .clip(RoundedCornerShape(ImagoRadii.Pill))
                        .background(ImagoUi.colors.imageShade.copy(alpha = 0.56f))
                        .padding(horizontal = ImagoSpacing.Md, vertical = ImagoSpacing.Xs),
                )
            }

            if (!transform.isFit) {
                Text(
                    text = "%.1f×".format(transform.zoom),
                    style = MaterialTheme.typography.labelSmall,
                    color = ImagoUi.colors.onImage.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        // It sits on the measured chrome, and not on the panel's height: that one does
                        // not count the toolbar, and the badge was hidden behind it.
                        // `chromeInsets.bottom` already includes the navigation bar.
                        .padding(
                            bottom = if (!chromeHidden && !rail) {
                                stageInsets.bottom + ImagoSpacing.Md
                            } else {
                                ImagoSpacing.Xl
                            },
                            end = stageInsets.end,
                        )
                        .clip(RoundedCornerShape(ImagoRadii.Pill))
                        .background(ImagoUi.colors.imageShade.copy(alpha = 0.56f))
                        .padding(horizontal = ImagoSpacing.Sm, vertical = ImagoSpacing.Xs),
                )
            }
        }
    }
    if (showSaveRecipeDialog) {
        RecipeDetailsDialog(
            title = stringResource(Res.string.editor_save_recipe),
            initialName = "",
            initialCollection = stringResource(Res.string.editor_default_collection),
            collections = state.savedRecipes.collections(),
            confirmLabel = stringResource(Res.string.editor_tool_save),
            onDismiss = { showSaveRecipeDialog = false },
            onConfirm = { name, collection, parts ->
                onSaveRecipe(name, collection, parts ?: state.recipeParts)
                showSaveRecipeDialog = false
            },
            initialParts = state.recipeParts,
        )
    }
    editingSavedRecipe?.let { saved ->
        RecipeDetailsDialog(
            title = stringResource(Res.string.editor_organize_recipe),
            initialName = saved.name,
            initialCollection = saved.collection,
            collections = state.savedRecipes.collections(),
            confirmLabel = stringResource(Res.string.editor_save_changes),
            onDismiss = {
                editingSavedRecipe = null
                showRecipeLibrary = true
            },
            onConfirm = { name, collection, parts ->
                onUpdateSavedRecipe(saved.id, name, collection, parts ?: saved.appliedParts)
                editingSavedRecipe = null
                showRecipeLibrary = true
            },
            initialParts = saved.appliedParts,
        )
    }
    val community = rememberCommunityRecipesController()
    if (showRecipeLibrary) {
        // With the photo open, each recipe shows already applied to it — the difference between
        // choosing by name and choosing by result.
        RecipeLibraryScreen(
            saved = state.savedRecipes.toCards(),
            builtIn = builtInCards(state.builtInMarks),
            isLoading = state.isRecipeLibraryLoading,
            assetId = state.asset?.id,
            onBack = { showRecipeLibrary = false },
            onSelect = { card ->
                if (card.isBuiltIn) onApplyBuiltInRecipe(card.id) else onApplySavedRecipe(card.id)
                showRecipeLibrary = false
            },
            onToggleFavorite = { card ->
                if (card.isBuiltIn) onToggleBuiltInRecipeFavorite(card.id) else onToggleRecipeFavorite(card.id)
            },
            onRename = { card ->
                showRecipeLibrary = false
                editingSavedRecipe = state.savedRecipes.firstOrNull { it.id == card.id }
            },
            onDelete = { card ->
                showRecipeLibrary = false
                deletingSavedRecipe = state.savedRecipes.firstOrNull { it.id == card.id }
            },
            onCreate = {
                showRecipeLibrary = false
                showSaveRecipeDialog = true
            },
            community = if (community.available) { modifier -> CommunityRecipesTab(community, modifier) } else null,
        )
        CommunityRecipeDialog(community, state.asset?.id, onOwnPhoto = true, library = state.savedRecipes, save = onAddCopiedRecipe)
    }
    deletingSavedRecipe?.let { saved ->
        AlertDialog(
            onDismissRequest = {
                deletingSavedRecipe = null
                showRecipeLibrary = true
            },
            title = { Text(stringResource(Res.string.editor_delete_recipe_question)) },
            text = { Text(stringResource(Res.string.editor_recipe_delete_body, saved.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSavedRecipe(saved.id)
                        deletingSavedRecipe = null
                        showRecipeLibrary = true
                    },
                ) { Text(stringResource(Res.string.editor_delete)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        deletingSavedRecipe = null
                        showRecipeLibrary = true
                    },
                ) { Text(stringResource(Res.string.editor_cancel)) }
            },
        )
    }
    if (!compositionMode && showExportDialog) {
        LaunchedEffect(state.asset?.id) { onPrepareExport() }
        var exportDestination by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!state.isExporting) showExportDialog = false },
            title = { Text(stringResource(Res.string.editor_export_photo)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.editor_export_body))
                    eu.studio742.imago.feature.library.ExportLibrarySelector(
                        originId = state.asset?.id?.let { eu.studio742.imago.core.model.AssetReference.parse(it).libraryId },
                        onSelected = { exportDestination = it },
                    )
                    Button(
                        onClick = {
                            showExportDialog = false
                            saveToDevice()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(SaveToDeviceLabel)) }
                    ImmichExportAction(
                        origin = exportOrigin,
                        hasDestination = exportDestination != null,
                        onSend = {
                            showExportDialog = false
                            exportDestination?.let(onExportImmich)
                        },
                    )
                    if (onShareEdited != null) {
                        OutlinedButton(
                            onClick = {
                                showExportDialog = false
                                onShareEdited()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(ImagoSizes.IconSmall))
                            Text(stringResource(Res.string.editor_share_edited), modifier = Modifier.padding(start = ImagoSpacing.Sm))
                        }
                    }
                    // Gold, like the door to the Curves: it opens something of its own rather than
                    // sending the photo somewhere.
                    OutlinedButton(
                        onClick = {
                            showExportDialog = false
                            showReel = true
                        },
                        enabled = state.recipe != null,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ImagoUi.colors.accent.copy(alpha = 0.10f),
                            contentColor = ImagoUi.colors.accent,
                        ),
                        border = BorderStroke(1.dp, ImagoUi.colors.accent.copy(alpha = if (state.recipe != null) 0.35f else 0.12f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(Res.string.reel_open)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) { Text(stringResource(Res.string.editor_cancel)) }
            },
        )
    }
    if (!compositionMode && showReel) {
        EditReelSheet(
            state = state,
            initialStyle = reelStyle,
            onStyle = onReelStyle,
            onDismiss = { showReel = false },
        )
    }
    if (state.isExporting) {
        Box(
            modifier = Modifier.fillMaxSize().background(ImagoUi.colors.imageShade.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Text(
                    state.exportPhase?.resolve() ?: stringResource(Res.string.editor_exporting),
                    color = Color.White,
                    modifier = Modifier.padding(top = 12.dp, start = 24.dp, end = 24.dp),
                )
            }
        }
    }
}

/** The recipe editor's title: which recipe, and whether what is on screen is saved. */
@Composable
private fun RecipeEditTitle(state: EditorUiState) {
    val edit = state.recipeEdit ?: return
    Column {
        Text(
            text = edit.saved?.name ?: edit.suggestedName?.resolve() ?: stringResource(Res.string.editor_new_recipe),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (state.hasUnsavedRecipeChanges) {
            Text(
                text = stringResource(Res.string.editor_unsaved_marker),
                style = MaterialTheme.typography.labelSmall,
                color = ImagoUi.colors.secondaryText,
            )
        }
    }
}

@Composable
private fun AdjustmentPanel(
    state: EditorUiState,
    modifier: Modifier,
    rail: Boolean,
    /** The drawer's gestures for the handle; null in a rail, where there is no drawer. */
    handle: Modifier?,
    editingKey: Any?,
    onEditing: (Any?) -> Unit,
    onSelectPanel: (EditorPanel) -> Unit,
    onSelectSheet: (EditorSheet) -> Unit,
    onRestoreHistory: (Int) -> Unit,
    onReset: (ResetTarget) -> Unit,
    canReset: (ResetTarget) -> Boolean,
    versionActions: VersionActions,
    onApplyConflict: (Long) -> Unit,
    onAdjustment: (Adjustment, Float) -> Unit,
    onAdjustmentFinished: () -> Unit,
    onResetAdjustment: (Adjustment) -> Unit,
    onSelectHslBand: (HslColorBand) -> Unit,
    onSelectCurveChannel: (CurveChannel) -> Unit,
    onToggleClippingShadows: () -> Unit,
    onToggleClippingHighlights: () -> Unit,
    onAddCurvePoint: (Int, Int) -> Unit,
    onMoveCurvePoint: (Int, Int, Int) -> Unit,
    onRemoveCurvePoint: (Int) -> Unit,
    onResetCurve: () -> Unit,
    onHsl: (HslColorBand, HslComponent, Float) -> Unit,
    onResetHsl: (HslColorBand, HslComponent) -> Unit,
    onSelectCropAspect: (String?) -> Unit,
    onResetCrop: () -> Unit,
    onStraighten: (Float) -> Unit,
    onResetStraighten: () -> Unit,
    onRotateClockwise: () -> Unit,
    onToggleMirrorHorizontal: () -> Unit,
    onToggleMirrorVertical: () -> Unit,
    onResetGeometry: () -> Unit,
    maskActions: MaskActions,
    colorGradeActions: ColorGradeActions,
    perspectiveActions: PerspectiveActions,
    whiteBalanceActions: WhiteBalancePickActions,
    retouchActions: RetouchActions = RetouchActions(),
) {
    // Dragging a value fades the panel to let the photo show underneath. In a rail there is nothing
    // underneath — the photo is beside it, always in view — and fading it would make the column the
    // finger rests on disappear under it.
    val isEditing = editingKey != null && !rail
    val fade = imagoTween<Float>(ImagoMotion.Instant)
    val chromeAlpha by animateFloatAsState(
        targetValue = if (isEditing) 0f else 1f,
        animationSpec = fade,
        label = "chrome",
    )
    val panelColor by animateColorAsState(
        targetValue = when {
            isEditing -> Color.Transparent
            else -> ImagoUi.colors.glass
        },
        animationSpec = imagoTween(ImagoMotion.Instant),
        label = "panelColor",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isEditing) Color.Transparent else ImagoUi.colors.subtleBorder,
        animationSpec = imagoTween(ImagoMotion.Instant),
        label = "panelBorder",
    )
    val panelShape = when {
        // In the rail the panel is not a sheet rising from the bottom but a column against the edge:
        // rounding the corners left background gaps against the screen's edges. The 1dp outline
        // stays, and its inner edge is what separates the photo from the tools.
        rail -> RectangleShape
        else -> RoundedCornerShape(topStart = ImagoRadii.Panel, topEnd = ImagoRadii.Panel)
    }
    Box(modifier) {
        // The blur is on a layer underneath: applying it to the Surface would blur the sliders too.
        // In the rail there is nothing to blur — the photo ends before the column starts — and a blur
        // over a plain background is just GPU work with nothing to show.
        if (!isEditing && !rail) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(panelShape)
                    .imagoGlassBlur()
                    .background(Color.Transparent),
            )
        }
    Surface(
        color = panelColor,
        shape = panelShape,
        modifier = Modifier
            .fillMaxSize()
            .border(width = 1.dp, color = borderColor, shape = panelShape),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            // The handle and the categories are panel chrome: while a value is dragged they leave the
            // scene with the rest, so the screen keeps only the photo and the active control.
            if (handle != null) {
                // Taller than the bar it draws, so a thumb finds it.
                Box(
                    Modifier.fillMaxWidth().then(handle).padding(vertical = ImagoSpacing.Xs).alpha(chromeAlpha),
                    contentAlignment = Alignment.Center,
                ) { SheetHandle() }
            }
            when (state.sheet) {
                EditorSheet.ADJUSTMENTS -> {
                    AdjustmentPanelHeader(
                        panel = state.panel,
                        onSelectPanel = onSelectPanel,
                        onSelectSheet = onSelectSheet,
                        modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                    )
                    SliderPanel(
                        state = state,
                        groups = state.panel.adjustmentGroups(isRaw = state.showsRawProfile),
                        editingKey = editingKey,
                        onEditing = onEditing,
                        onAdjustment = onAdjustment,
                        onAdjustmentFinished = onAdjustmentFinished,
                        onResetAdjustment = onResetAdjustment,
                        whiteBalanceActions = whiteBalanceActions,
                        header = {
                            val recipe = state.recipe
                            if (state.panel == EditorPanel.LIGHT && recipe != null) {
                                HistogramRow(
                                    assetId = state.asset?.id,
                                    recipe = recipe,
                                    clipping = state.clipping,
                                    showsWarning = photoCanvasShowsClipping,
                                    onToggleShadows = onToggleClippingShadows,
                                    onToggleHighlights = onToggleClippingHighlights,
                                    modifier = Modifier.alpha(if (editingKey == null) 1f else 0f),
                                )
                            }
                            if (state.panel == EditorPanel.COLOR && recipe?.lut != null) {
                                LutControls(
                                    lut = recipe.lut!!,
                                    editingKey = editingKey,
                                    onEditing = onEditing,
                                    actions = colorGradeActions,
                                )
                            }
                            if (state.panel == EditorPanel.LIGHT && state.canUpgradeDevelopment) {
                                DevelopmentUpgradeCard(
                                    isWorking = state.isUpgradingDevelopment,
                                    onUpgrade = whiteBalanceActions.onUpgradeDevelopment,
                                    modifier = Modifier.alpha(if (editingKey == null) 1f else 0f),
                                )
                            }
                            if (state.panel == EditorPanel.OPTICS && state.showsFileLensCorrection && recipe != null) {
                                FileLensCorrectionRow(
                                    checked = recipe.rawDevelopment?.lensCorrection == true,
                                    working = state.isRedeveloping,
                                    onCheckedChange = whiteBalanceActions.onFileLensCorrection,
                                    modifier = Modifier.alpha(if (editingKey == null) 1f else 0f),
                                )
                            }
                            if (state.panel == EditorPanel.LIGHT && state.showsRawProfile && recipe != null) {
                                ProfileRow(
                                    assetId = state.asset?.id,
                                    recipe = recipe,
                                    onSelect = whiteBalanceActions.onProfile,
                                    modifier = Modifier.alpha(if (editingKey == null) 1f else 0f),
                                )
                            }
                        },
                    )
                }
                EditorSheet.CURVE -> CurvePanel(
                    editingKey = editingKey,
                    channel = state.curveChannel,
                    onSelectChannel = onSelectCurveChannel,
                    onReset = onResetCurve,
                    onClose = { onSelectSheet(EditorSheet.ADJUSTMENTS) },
                )
                EditorSheet.HSL -> HslPanel(
                    state = state,
                    editingKey = editingKey,
                    onEditing = onEditing,
                    onSelectBand = onSelectHslBand,
                    onHsl = onHsl,
                    onAdjustmentFinished = onAdjustmentFinished,
                    onResetHsl = onResetHsl,
                    onClose = { onSelectSheet(EditorSheet.ADJUSTMENTS) },
                )
                EditorSheet.COLOR_GRADING -> ColorGradingPanel(
                    state = state,
                    editingKey = editingKey,
                    onEditing = onEditing,
                    onAdjustment = onAdjustment,
                    onResetAdjustment = onResetAdjustment,
                    actions = colorGradeActions,
                    onClose = { onSelectSheet(EditorSheet.ADJUSTMENTS) },
                )
                EditorSheet.CROP -> CropAspectSheet(
                    state = state,
                    onSelectCropAspect = onSelectCropAspect,
                    onOpenPerspective = { onSelectSheet(EditorSheet.PERSPECTIVE) },
                )
                EditorSheet.PERSPECTIVE -> PerspectivePanel(
                    state = state,
                    editingKey = editingKey,
                    onEditing = onEditing,
                    onAdjustment = onAdjustment,
                    onAdjustmentFinished = onAdjustmentFinished,
                    onResetAdjustment = onResetAdjustment,
                    actions = perspectiveActions,
                    onClose = { onSelectSheet(EditorSheet.CROP) },
                )
                EditorSheet.REMOVE -> RemoveToolPanel(
                    state = state,
                    editingKey = editingKey,
                    onEditing = onEditing,
                    actions = retouchActions,
                )
                EditorSheet.HISTORY -> HistoryPanel(
                    entries = state.history,
                    currentIndex = state.historyIndex,
                    onRestore = onRestoreHistory,
                    onReset = onReset,
                    canReset = canReset,
                    conflicts = state.conflicts,
                    onApplyConflict = onApplyConflict,
                    versions = if (state.versionsAvailable) {
                        VersionsTab(state.asset?.id, state.versions, state.previewVersionId, versionActions)
                    } else {
                        null
                    },
                )
                EditorSheet.MASKS -> {
                    ToolCategoryBar(
                        selected = state.panel,
                        onSelect = onSelectPanel,
                        modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                    )
                    MaskListPanel(
                        masks = state.masks,
                        notice = state.maskNotice,
                        actions = maskActions,
                        generatedMasks = state.generatedMasksAvailable,
                        generation = state.maskGeneration,
                    )
                }
                // The same `SliderPanel` as the global categories, with the groups filtered. A second
                // copy of it would be a second way for the same slider to behave.
                EditorSheet.MASK_ADJUSTMENTS -> {
                    val mask = state.selectedMask
                    if (mask == null) {
                        MaskListPanel(
                            masks = state.masks,
                            notice = state.maskNotice,
                            actions = maskActions,
                            generatedMasks = state.generatedMasksAvailable,
                            generation = state.maskGeneration,
                        )
                    } else {
                        MaskAdjustmentsHeader(
                            mask = mask,
                            overlayPinned = state.maskOverlayPinned,
                            actions = maskActions,
                            modifier = Modifier.alpha(chromeAlpha),
                        )
                        SliderPanel(
                            state = state,
                            groups = EditorPanel.MASKS.adjustmentGroups(),
                            editingKey = editingKey,
                            onEditing = onEditing,
                            onAdjustment = onAdjustment,
                            onAdjustmentFinished = onAdjustmentFinished,
                            onResetAdjustment = onResetAdjustment,
                            // The brush on top, in the same scroll: what it paints and what the
                            // painting does are one screen, as in Lightroom.
                            header = {
                                if (state.isPainting) {
                                    BrushToolPanel(
                                        tool = state.brushTool,
                                        editingKey = editingKey,
                                        onEditing = onEditing,
                                        actions = maskActions,
                                    )
                                }
                                val range = mask.components.getOrNull(state.selectedComponent)
                                if (state.isSamplingRange && range != null) {
                                    RangeToolPanel(
                                        maskId = mask.id,
                                        component = range,
                                        addSamples = state.rangeAddsSamples,
                                        luminanceMap = state.luminanceMapOn,
                                        editingKey = editingKey,
                                        onEditing = onEditing,
                                        actions = maskActions,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
    }
}

/** A group of sliders, with a header when the panel has more than one family of adjustments. */
private data class AdjustmentGroup(
    val title: String?,
    val entries: List<Pair<Adjustment, String>>,
    /** The header carries the White Balance Selector, as Lightroom's does. */
    val whiteBalancePicker: Boolean = false,
)

@Composable
private fun EditorPanel.adjustmentGroups(isRaw: Boolean = false): List<AdjustmentGroup> = when (this) {
    EditorPanel.LIGHT -> listOf(
        AdjustmentGroup(
            title = null,
            entries = listOf(
                Adjustment.EXPOSURE,
                Adjustment.CONTRAST,
                Adjustment.HIGHLIGHTS,
                Adjustment.SHADOWS,
                Adjustment.WHITES,
                Adjustment.BLACKS,
            ).withLabels(),
        ),
    )
    EditorPanel.COLOR -> listOf(
        AdjustmentGroup(
            title = stringResource(Res.string.editor_white_balance),
            entries = listOf(Adjustment.TEMPERATURE, Adjustment.TINT).withLabels(),
            whiteBalancePicker = true,
        ),
        AdjustmentGroup(
            title = null,
            entries = listOf(Adjustment.VIBRANCE, Adjustment.SATURATION).withLabels(),
        ),
    ) + if (!isRaw) emptyList() else listOf(
        AdjustmentGroup(
            title = stringResource(Res.string.editor_group_calibration),
            entries = listOf(
                Adjustment.CAL_SHADOWS_TINT to stringResource(Res.string.editor_cal_shadows_tint),
                Adjustment.CAL_RED_HUE to stringResource(Res.string.editor_cal_red_hue),
                Adjustment.CAL_RED_SATURATION to stringResource(Res.string.editor_cal_red_saturation),
                Adjustment.CAL_GREEN_HUE to stringResource(Res.string.editor_cal_green_hue),
                Adjustment.CAL_GREEN_SATURATION to stringResource(Res.string.editor_cal_green_saturation),
                Adjustment.CAL_BLUE_HUE to stringResource(Res.string.editor_cal_blue_hue),
                Adjustment.CAL_BLUE_SATURATION to stringResource(Res.string.editor_cal_blue_saturation),
            ),
        ),
    )
    EditorPanel.DETAIL -> listOf(
        AdjustmentGroup(
            title = null,
            entries = listOf(
                Adjustment.TEXTURE,
                Adjustment.CLARITY,
                Adjustment.DEHAZE,
            ).withLabels(),
        ),
        AdjustmentGroup(
            title = stringResource(Res.string.editor_group_sharpening),
            entries = listOf(
                Adjustment.SHARPEN_AMOUNT to stringResource(Res.string.editor_amount),
                Adjustment.SHARPEN_RADIUS to stringResource(Res.string.editor_radius),
                Adjustment.SHARPEN_DETAIL to stringResource(Res.string.editor_panel_detail),
                Adjustment.SHARPEN_MASKING to stringResource(Res.string.editor_masking),
            ),
        ),
        AdjustmentGroup(
            title = stringResource(Res.string.editor_group_noise_reduction),
            entries = listOf(
                Adjustment.NR_LUMINANCE to stringResource(Res.string.editor_nr_luminance),
                Adjustment.NR_LUMINANCE_DETAIL to stringResource(Res.string.editor_panel_detail),
                Adjustment.NR_CONTRAST to stringResource(Res.string.editor_adj_contrast),
                Adjustment.NR_COLOR to stringResource(Res.string.editor_panel_color),
                Adjustment.NR_COLOR_DETAIL to stringResource(Res.string.editor_panel_detail),
                Adjustment.NR_COLOR_SMOOTHNESS to stringResource(Res.string.editor_nr_smoothness),
            ),
        ),
    )
    EditorPanel.OPTICS -> listOf(
        AdjustmentGroup(
            title = stringResource(Res.string.editor_group_lens_vignette),
            entries = listOf(
                Adjustment.LENS_VIGNETTE_AMOUNT to stringResource(Res.string.editor_amount),
                Adjustment.LENS_VIGNETTE_MIDPOINT to stringResource(Res.string.editor_midpoint),
            ),
        ),
        AdjustmentGroup(
            title = stringResource(Res.string.editor_group_defringe),
            entries = listOf(
                Adjustment.LENS_PURPLE_AMOUNT to stringResource(Res.string.editor_defringe_purple),
                Adjustment.LENS_PURPLE_RANGE to stringResource(Res.string.editor_defringe_range),
                Adjustment.LENS_GREEN_AMOUNT to stringResource(Res.string.editor_defringe_green),
                Adjustment.LENS_GREEN_RANGE to stringResource(Res.string.editor_defringe_range),
            ),
        ),
    )
    EditorPanel.EFFECTS -> listOf(
        AdjustmentGroup(
            title = stringResource(Res.string.editor_group_vignette),
            entries = listOf(
                Adjustment.VIGNETTE_AMOUNT to stringResource(Res.string.editor_amount),
                Adjustment.VIGNETTE_MIDPOINT to stringResource(Res.string.editor_midpoint),
                Adjustment.VIGNETTE_ROUNDNESS to stringResource(Res.string.editor_roundness),
                Adjustment.VIGNETTE_FEATHER to stringResource(Res.string.editor_feather),
            ),
        ),
        AdjustmentGroup(
            title = stringResource(Res.string.editor_group_grain),
            entries = listOf(
                Adjustment.GRAIN_AMOUNT to stringResource(Res.string.editor_amount),
                Adjustment.GRAIN_SIZE to stringResource(Res.string.editor_size),
                Adjustment.GRAIN_ROUGHNESS to stringResource(Res.string.editor_roughness),
            ),
        ),
    )
    // The thirteen adjustments a region accepts, by the same families as the global categories. The
    // curve, HSL, vignette and grain are not here — see `Adjustment.isLocal()`. The Amount goes on top,
    // as in Lightroom: it scales the ones below.
    EditorPanel.MASKS -> listOf(
        AdjustmentGroup(
            title = null,
            entries = listOf(Adjustment.MASK_AMOUNT to stringResource(Res.string.editor_amount)),
        ),
        AdjustmentGroup(
            title = stringResource(Res.string.editor_panel_light),
            entries = listOf(
                Adjustment.EXPOSURE,
                Adjustment.CONTRAST,
                Adjustment.HIGHLIGHTS,
                Adjustment.SHADOWS,
                Adjustment.WHITES,
                Adjustment.BLACKS,
            ).withLabels(),
        ),
        AdjustmentGroup(
            title = stringResource(Res.string.editor_panel_color),
            entries = listOf(
                Adjustment.TEMPERATURE,
                Adjustment.TINT,
                Adjustment.VIBRANCE,
                Adjustment.SATURATION,
            ).withLabels(),
        ),
        AdjustmentGroup(
            title = stringResource(Res.string.editor_panel_detail),
            entries = listOf(
                Adjustment.TEXTURE,
                Adjustment.CLARITY,
                Adjustment.DEHAZE,
            ).withLabels(),
        ),
    )
}

/**
 * Lends each adjustment the name the history also uses.
 *
 * Inside a group with a header — "Vignette", "Grain" — the full label would be redundant, and so
 * those are still written by hand as "Amount" or "Size".
 */
@Composable
private fun List<Adjustment>.withLabels(): List<Pair<Adjustment, String>> = map { it to it.label() }

/**
 * Lightroom's white balance menu beside the selector: the preset in use, and the others to choose.
 * Custom is never chosen to change anything — it is what the sliders and the selector make — but it is
 * listed, as Lightroom lists it, and choosing it lets go of Auto.
 */
@Composable
private fun WhiteBalancePresetMenu(
    current: WhiteBalancePreset,
    offered: List<WhiteBalancePreset>,
    onSelect: (WhiteBalancePreset) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(Res.string.editor_white_balance_preset)
    Box {
        TextButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = description },
        ) {
            Text(stringResource(current.labelRes), style = MaterialTheme.typography.labelLarge, color = ImagoUi.colors.secondaryText)
            Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = ImagoUi.colors.secondaryText)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            offered.forEach { preset ->
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(preset.labelRes),
                            color = if (preset == current) ImagoUi.colors.accent else ImagoUi.colors.text,
                        )
                    },
                    onClick = {
                        open = false
                        onSelect(preset)
                    },
                )
            }
        }
    }
}

/** The White Balance group's header while the selector is on: the way back, what to do, and keep. */
@Composable
private fun WhiteBalancePickBar(unreadable: Boolean, onCancel: () -> Unit, onAccept: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(Res.string.editor_cancel), tint = ImagoUi.colors.text)
        }
        Text(
            text = stringResource(
                if (unreadable) Res.string.editor_white_balance_unreadable else Res.string.editor_white_balance_pick_hint,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (unreadable) ImagoUi.colors.accent else ImagoUi.colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onAccept) {
            Icon(Icons.Outlined.Check, contentDescription = stringResource(Res.string.editor_apply), tint = ImagoUi.colors.accent)
        }
    }
}

@Composable
private fun SliderPanel(
    state: EditorUiState,
    groups: List<AdjustmentGroup>,
    editingKey: Any?,
    onEditing: (Any?) -> Unit,
    onAdjustment: (Adjustment, Float) -> Unit,
    onAdjustmentFinished: () -> Unit,
    onResetAdjustment: (Adjustment) -> Unit,
    whiteBalanceActions: WhiteBalancePickActions? = null,
    header: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs),
    ) {
        header()
        groups.forEach { group ->
            group.title?.let { title ->
                val headerAlpha by animateFloatAsState(
                    targetValue = if (editingKey == null) 1f else 0f,
                    animationSpec = tween(durationMillis = 160),
                    label = "groupHeader",
                )
                val picker = whiteBalanceActions?.takeIf { group.whiteBalancePicker }
                if (picker != null && state.isPickingWhiteBalance) {
                    WhiteBalancePickBar(
                        unreadable = state.whiteBalanceUnreadable,
                        onCancel = picker.onCancel,
                        onAccept = picker.onAccept,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().alpha(headerAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = ImagoUi.colors.accent,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = ImagoSpacing.Sm, bottom = ImagoSpacing.Xs),
                        )
                        if (picker != null) {
                            state.recipe?.let { recipe ->
                                WhiteBalancePresetMenu(
                                    current = WhiteBalancePreset.of(recipe.whiteBalance, state.cameraLight),
                                    offered = WhiteBalancePreset.offered(state.cameraLight),
                                    onSelect = picker.onPreset,
                                )
                            }
                            IconButton(onClick = picker.onStart) {
                                Icon(
                                    Icons.Outlined.Colorize,
                                    contentDescription = stringResource(Res.string.editor_white_balance_pick),
                                    tint = ImagoUi.colors.secondaryText,
                                )
                            }
                        }
                    }
                }
            }
            group.entries.forEach { (adjustment, label) ->
                val parent = adjustment.parent()
                // While the selector is on, its sliders show what it picks and are not for the finger:
                // the two would be writing the same values in the same history entry.
                val enabled = !state.isPickingWhiteBalance &&
                    (parent == null || state.valueOf(parent) != parent.neutral)
                ImagoParameterSlider(
                    label = label,
                    value = state.valueOf(adjustment),
                    neutral = adjustment.neutral,
                    range = adjustment.range,
                    pointerKey = adjustment,
                    enabled = enabled,
                    editingKey = editingKey,
                    onEditing = onEditing,
                    valueText = { state.formatValue(adjustment, it) },
                    onValueChange = { onAdjustment(adjustment, it) },
                    onValueChangeFinished = onAdjustmentFinished,
                    onReset = { onResetAdjustment(adjustment) },
                )
            }
        }
    }
}

/**
 * The precision tools that open from inside a category. The curve belongs to light, HSL and grading
 * to colour: they are refinements of the same matter, and that is where they open from.
 */
internal fun EditorPanel.subTools(): List<EditorSheet> = when (this) {
    EditorPanel.LIGHT -> listOf(EditorSheet.CURVE)
    EditorPanel.COLOR -> listOf(EditorSheet.HSL, EditorSheet.COLOR_GRADING)
    else -> emptyList()
}

/**
 * The top of the adjustments panel: the categories across the whole width, and under them the
 * active category's precision tools.
 *
 * The tools used to sit in the categories' row. With two of them, in Colour, the row ran out of width
 * and the last category — Masks — fell off the screen; and side by side with the categories they read
 * as one more category instead of something inside the selected one.
 */
@Composable
internal fun AdjustmentPanelHeader(
    panel: EditorPanel,
    onSelectPanel: (EditorPanel) -> Unit,
    onSelectSheet: (EditorSheet) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        ToolCategoryBar(selected = panel, onSelect = onSelectPanel)
        val subTools = panel.subTools()
        if (subTools.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ImagoSpacing.Lg),
                horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
            ) {
                subTools.forEach { sheet ->
                    SubToolChip(
                        label = sheet.subToolLabel(),
                        icon = sheet.subToolIcon(),
                        onClick = { onSelectSheet(sheet) },
                    )
                }
            }
        }
    }
}

/** The name of each mode with its own interface, as the chip that opens it shows it. */
@Composable
private fun EditorSheet.subToolLabel(): String = when (this) {
    EditorSheet.CURVE -> stringResource(Res.string.editor_chip_curve)
    EditorSheet.PERSPECTIVE -> stringResource(Res.string.editor_chip_perspective)
    EditorSheet.HSL -> "HSL"
    EditorSheet.COLOR_GRADING -> stringResource(Res.string.editor_chip_grading)
    else -> ""
}

private fun EditorSheet.subToolIcon(): ImageVector = when (this) {
    EditorSheet.HSL -> Icons.Filled.Circle
    EditorSheet.COLOR_GRADING -> Icons.Outlined.ColorLens
    EditorSheet.PERSPECTIVE -> Icons.Outlined.Transform
    else -> Icons.Outlined.Timeline
}

/**
 * The door to a precision tool.
 *
 * Gold and a chevron, where the categories are white icons: it has to read as a tool that opens from
 * the category, not as one more category beside it.
 */
@Composable
private fun SubToolChip(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(ImagoRadii.Pill)
    Row(
        modifier = modifier
            .clip(shape)
            .background(ImagoUi.colors.accent.copy(alpha = 0.10f))
            .border(1.dp, ImagoUi.colors.accent.copy(alpha = 0.35f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .sizeIn(minHeight = ImagoSizes.TouchTarget)
            .padding(start = ImagoSpacing.Md, end = ImagoSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = ImagoUi.colors.accent,
            modifier = Modifier.size(ImagoSizes.IconSmall),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = ImagoUi.colors.accent,
            maxLines = 1,
            modifier = Modifier.padding(start = ImagoSpacing.Xs),
        )
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = ImagoUi.colors.accent,
            modifier = Modifier.size(ImagoSizes.IconSmall),
        )
    }
}

@Composable
private fun ToolCategoryBar(
    selected: EditorPanel,
    onSelect: (EditorPanel) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Icons instead of labels: four words side by side fought the panel for width and read like a
    // menu. The name goes into `contentDescription`, which is what TalkBack reads.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ImagoSpacing.Sm),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        EditorPanel.entries.forEach { panel ->
            val isSelected = selected == panel
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(ImagoRadii.Small))
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onSelect(panel) },
                    )
                    .sizeIn(minWidth = ImagoSizes.TouchTarget, minHeight = ImagoSizes.TouchTarget)
                    .padding(horizontal = ImagoSpacing.Md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = panel.vector(),
                    contentDescription = panel.label(),
                    tint = if (isSelected) ImagoUi.colors.text else ImagoUi.colors.tertiaryText,
                    modifier = Modifier.size(ImagoSizes.IconLarge),
                )
                // A dot, and not an underline: it is what the mockup shows, and it weighs less over
                // the photo than a gold bar.
                Box(
                    Modifier
                        .padding(top = ImagoSpacing.Sm)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) ImagoUi.colors.selectedChoiceSurface else Color.Transparent),
                )
            }
        }
    }
}

@Composable
internal fun EditorPanel.label() = when (this) {
    EditorPanel.LIGHT -> stringResource(Res.string.editor_panel_light)
    EditorPanel.COLOR -> stringResource(Res.string.editor_panel_color)
    EditorPanel.DETAIL -> stringResource(Res.string.editor_panel_detail)
    EditorPanel.OPTICS -> stringResource(Res.string.editor_panel_optics)
    EditorPanel.EFFECTS -> stringResource(Res.string.editor_panel_effects)
    EditorPanel.MASKS -> stringResource(Res.string.editor_panel_masks)
}

private fun EditorPanel.vector() = when (this) {
    EditorPanel.LIGHT -> Icons.Outlined.WbSunny
    EditorPanel.COLOR -> Icons.Outlined.Palette
    EditorPanel.DETAIL -> Icons.Outlined.Deblur
    EditorPanel.OPTICS -> Icons.Outlined.Camera
    EditorPanel.EFFECTS -> Icons.Outlined.Grain
    EditorPanel.MASKS -> Icons.Outlined.Adjust
}

/**
 * The curve's place in the drawer: its name, the way back, the reset and the channel. The curve
 * itself is drawn over the photo ([CurveOverlay]), large, as Lightroom does it — in a slice of the
 * drawer it was too small for a finger to place a point with any precision.
 */
@Composable
private fun CurvePanel(
    editingKey: Any?,
    channel: CurveChannel,
    onSelectChannel: (CurveChannel) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    val hintAlpha by animateFloatAsState(
        targetValue = if (editingKey == null) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "curveHint",
    )
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = ImagoSpacing.Lg).alpha(hintAlpha),
        verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs),
    ) {
        SubToolHeader(
            title = stringResource(Res.string.editor_tone_curve),
            onClose = onClose,
            onReset = onReset,
        )
        CurveChannelRow(selected = channel, onSelect = onSelectChannel)
        Text(
            stringResource(Res.string.editor_curve_hint),
            style = MaterialTheme.typography.bodySmall,
            color = ImagoUi.colors.tertiaryText,
        )
    }
}

/** The four curves, as Lightroom's row of discs: the composite in white, then red, green and blue. */
@Composable
private fun CurveChannelRow(selected: CurveChannel, onSelect: (CurveChannel) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Md)) {
        CurveChannel.entries.forEach { channel ->
            val label = stringResource(channel.labelRes)
            val isSelected = channel == selected
            Box(
                modifier = Modifier
                    .size(ImagoSizes.TouchTarget)
                    .clip(CircleShape)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(channel) })
                    // The colour is the only clue on screen; TalkBack needs the name.
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(if (isSelected) 27.dp else 23.dp)
                        .clip(CircleShape)
                        .background(channel.curveColor(ImagoUi.colors.text))
                        .then(
                            if (isSelected) Modifier.border(2.dp, ImagoUi.colors.emphasis, CircleShape)
                            else Modifier.border(1.dp, ImagoUi.colors.border, CircleShape),
                        ),
                )
            }
        }
    }
}

/** The channel's colour, for its disc and for its line over the photo. */
internal fun CurveChannel.curveColor(neutral: Color) = when (this) {
    CurveChannel.RGB -> neutral
    CurveChannel.RED -> Color(0xFFE14B4B)
    CurveChannel.GREEN -> Color(0xFF52A86A)
    CurveChannel.BLUE -> Color(0xFF4F79D8)
}

/**
 * The tone curve, drawn large over the photo.
 *
 * It takes the biggest square that fits between the chrome, and sits above the photo's own gestures:
 * inside the square a finger belongs to the curve. There is no background — the photo under it is
 * what the curve is changing — so the lines carry a dark edge to stay legible over light areas.
 *
 * A point is dragged by how far the finger moves, not taken to where the finger is: grabbing one at
 * the edge of its reach no longer makes it jump.
 */
@Composable
private fun CurveOverlay(
    lut: List<Float>,
    color: Color,
    points: List<eu.studio742.imago.core.model.CurvePoint>,
    onEditing: (Any?) -> Unit,
    onAddPoint: (Int, Int) -> Unit,
    onMovePoint: (Int, Int, Int) -> Unit,
    onRemovePoint: (Int) -> Unit,
    onGestureFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPoints by rememberUpdatedState(points)
    var activePoint by remember { mutableStateOf<Int?>(null) }
    val description = stringResource(Res.string.editor_tone_curve)
    val uiColors = ImagoUi.colors
    val ink = OverlayInk(uiColors.onImage, uiColors.imageShade)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Canvas(
            Modifier
                .size(side)
                // On Android the left edge is the back gesture's, and the black point lives there.
                .excludeSystemGestures()
                .semantics { contentDescription = description }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { position ->
                            val plot = curvePlot(size.width.toFloat(), size.height.toFloat())
                            if (plot.pointIndexAt(currentPoints, position) == null) {
                                val (x, y) = plot.toCurve(position)
                                onAddPoint(x, y)
                                onGestureFinished()
                            }
                        },
                        onDoubleTap = { position ->
                            val plot = curvePlot(size.width.toFloat(), size.height.toFloat())
                            plot.pointIndexAt(currentPoints, position)?.let(onRemovePoint)
                        },
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val plot = curvePlot(size.width.toFloat(), size.height.toFloat())
                        val index = plot.pointIndexAt(currentPoints, down.position) ?: return@awaitEachGesture
                        // Where the point is relative to the finger; kept for the whole drag.
                        val grab = plot.toScreen(currentPoints[index]) - down.position
                        val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                            ?: return@awaitEachGesture
                        activePoint = index
                        onEditing(CURVE_EDITING_KEY)
                        val (startX, startY) = plot.toCurve(start.position + grab)
                        onMovePoint(index, startX, startY)
                        drag(start.id) { change ->
                            val (x, y) = plot.toCurve(change.position + grab)
                            onMovePoint(index, x, y)
                            change.consume()
                        }
                        activePoint = null
                        onEditing(null)
                        onGestureFinished()
                    }
                },
        ) {
            drawCurveGraph(ink, curvePlot(size.width, size.height), lut, color, points, activePoint)
        }
    }
}

/**
 * The curve's drawing: the grid, the line with a dark edge so it reads over light areas, and the
 * points. The editor draws it under the finger; the "Show your edit" video draws it taking shape
 * over the photo, which is why the grid can be left out for a second channel and everything fades.
 */
internal fun DrawScope.drawCurveGraph(
    ink: OverlayInk,
    plot: CurvePlot,
    lut: List<Float>,
    color: Color,
    points: List<eu.studio742.imago.core.model.CurvePoint>,
    activePoint: Int? = null,
    alpha: Float = 1f,
    grid: Boolean = true,
) {
    if (grid) {
        val gridLine = ink.line.copy(alpha = 0.32f * alpha)
        repeat(5) { index ->
            val x = plot.left + index * plot.width / 4f
            val y = plot.top + index * plot.height / 4f
            drawLine(gridLine, Offset(x, plot.top), Offset(x, plot.bottom), strokeWidth = 1.dp.toPx())
            drawLine(gridLine, Offset(plot.left, y), Offset(plot.right, y), strokeWidth = 1.dp.toPx())
        }
    }
    val curve = Path().apply {
        lut.forEachIndexed { sample, value ->
            val x = plot.left + sample / 255f * plot.width
            val y = plot.bottom - value.coerceIn(0f, 1f) * plot.height
            if (sample == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
    drawPath(curve, ink.halo.copy(alpha = 0.45f * alpha), style = Stroke(width = 4.dp.toPx()))
    drawPath(curve, color.copy(alpha = color.alpha * alpha), style = Stroke(width = 2.dp.toPx()))
    points.forEachIndexed { index, point ->
        val center = plot.toScreen(point)
        val active = activePoint == index
        val radius = if (active) 10.dp.toPx() else 8.dp.toPx()
        drawCircle(ink.halo.copy(alpha = 0.45f * alpha), radius = radius + 1.5.dp.toPx(), center = center)
        drawCircle(color.copy(alpha = color.alpha * alpha), radius = radius, center = center)
    }
}

/** The curve's plot inside its box, and the conversions between curve values and the screen. */
internal class CurvePlot(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    /** How close to a point a finger has to land to take it, in pixels. */
    private val reach: Float,
) {
    val width get() = right - left
    val height get() = bottom - top

    fun toScreen(point: eu.studio742.imago.core.model.CurvePoint) =
        Offset(left + point.x / 255f * width, bottom - point.y / 255f * height)

    fun toCurve(position: Offset): Pair<Int, Int> =
        ((position.x - left) / width * 255f).roundToInt().coerceIn(0, 255) to
            ((bottom - position.y) / height * 255f).roundToInt().coerceIn(0, 255)

    fun pointIndexAt(points: List<eu.studio742.imago.core.model.CurvePoint>, position: Offset): Int? =
        points.indices
            .map { it to (toScreen(points[it]) - position).getDistance() }
            .filter { it.second <= reach }
            .minByOrNull { it.second }
            ?.first
}

internal fun Density.curvePlot(width: Float, height: Float): CurvePlot {
    val inset = CURVE_TOUCH_INSET.toPx()
    return CurvePlot(inset, inset, width - inset, height - inset, reach = CURVE_POINT_HIT_RADIUS.toPx())
}

/**
 * The crop frame, drawn over the photo.
 *
 * It only draws. The gestures left here for the stage's single block when the photo started moving
 * under the frame: with both responding to the same finger, whoever decides whose touch it is has to
 * be a single `awaitFirstDown` — two sibling blocks fought over it.
 *
 * The rectangle it sits on comes from [photoBounds] and not from a fit computed here. It is the same
 * calculation the renderer uses for the viewport, which is why the frame does not come loose from
 * the photo when there is zoom.
 */
@Composable
internal fun CropOverlay(
    imageWidth: Int,
    imageHeight: Int,
    rotation: Int,
    cropRect: CropRect,
    /** The frame's width over its height in pixels, when it is held to one. */
    lockedRatio: Float?,
    /** How the held ratio is named to TalkBack; `null` when the frame is free. */
    aspectLabel: String?,
    transform: PhotoTransform,
    gridDivisions: Int,
    onGestureStart: () -> Unit,
    onCropRectChange: (CropRect) -> Unit,
    onGestureFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cropLine = ImagoUi.colors.onImage
    val cropShade = ImagoUi.colors.imageShade.copy(alpha = 0.62f)
    val currentCrop by rememberUpdatedState(cropRect)
    val currentLockedRatio by rememberUpdatedState(lockedRatio)
    val imageRatio = orientedImageRatio(imageWidth, imageHeight, rotation)
    val quarterTurns = ((rotation % 360) + 360) % 360 / 90
    val density = LocalDensity.current
    val borderWidth = with(density) { 2.dp.toPx() }
    val gridWidth = with(density) { 1.dp.toPx() }
    val handleWidth = with(density) { 4.dp.toPx() }
    val handleLength = with(density) { 18.dp.toPx() }

    fun nudge(handle: CropHandle, dx: Float, dy: Float) {
        onGestureStart()
        onCropRectChange(currentCrop.dragged(handle, dx, dy, currentLockedRatio, imageRatio))
        onGestureFinished()
    }

    val frameDescription = stringResource(Res.string.editor_crop_frame)
    val freeAspect = stringResource(Res.string.editor_aspect_free_state)
    val moveLeft = stringResource(Res.string.editor_crop_move_left)
    val moveRight = stringResource(Res.string.editor_crop_move_right)
    val moveUp = stringResource(Res.string.editor_crop_move_up)
    val moveDown = stringResource(Res.string.editor_crop_move_down)
    val enlarge = stringResource(Res.string.editor_crop_enlarge)
    val shrink = stringResource(Res.string.editor_crop_shrink)
    Canvas(
        modifier = modifier.semantics {
            contentDescription = frameDescription
            stateDescription = aspectLabel ?: freeAspect
            // Neither the pinch nor the drag exist for TalkBack users, and the inside of the frame no
            // longer moves it — without these actions crop would stop being reachable.
            customActions = listOf(
                CustomAccessibilityAction(moveLeft) {
                    nudge(CropHandle.MOVE, -CROP_NUDGE, 0f); true
                },
                CustomAccessibilityAction(moveRight) {
                    nudge(CropHandle.MOVE, CROP_NUDGE, 0f); true
                },
                CustomAccessibilityAction(moveUp) {
                    nudge(CropHandle.MOVE, 0f, -CROP_NUDGE); true
                },
                CustomAccessibilityAction(moveDown) {
                    nudge(CropHandle.MOVE, 0f, CROP_NUDGE); true
                },
                CustomAccessibilityAction(enlarge) {
                    nudge(CropHandle.BOTTOM_RIGHT, CROP_NUDGE, CROP_NUDGE); true
                },
                CustomAccessibilityAction(shrink) {
                    nudge(CropHandle.BOTTOM_RIGHT, -CROP_NUDGE, -CROP_NUDGE); true
                },
            )
        },
    ) {
        val bounds = photoBounds(
            surfaceWidth = size.width.toInt(),
            surfaceHeight = size.height.toInt(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            transform = transform,
            quarterTurns = quarterTurns,
            minZoom = MIN_CROP_ZOOM,
        )
        val crop = cropFrameOf(bounds, cropRect)

        // The dimming covers the whole stage and not just the photo: with the zoom-out, what is
        // around it is also outside the crop and should not compete with what is inside.
        val scrim = cropShade
        drawRect(scrim, Offset.Zero, Size(size.width, crop.top.coerceAtLeast(0f)))
        drawRect(scrim, Offset(0f, crop.bottom), Size(size.width, (size.height - crop.bottom).coerceAtLeast(0f)))
        drawRect(scrim, Offset(0f, crop.top), Size(crop.left.coerceAtLeast(0f), crop.height))
        drawRect(scrim, Offset(crop.right, crop.top), Size((size.width - crop.right).coerceAtLeast(0f), crop.height))

        drawRect(
            color = cropLine.copy(alpha = 0.94f),
            topLeft = Offset(crop.left, crop.top),
            size = Size(crop.width, crop.height),
            style = Stroke(width = borderWidth),
        )
        // Thirds at rest; denser while straightening, which is when it serves as a plumb line.
        for (division in 1 until gridDivisions) {
            val x = crop.left + crop.width * division / gridDivisions
            val y = crop.top + crop.height * division / gridDivisions
            drawLine(cropLine.copy(alpha = 0.48f), Offset(x, crop.top), Offset(x, crop.bottom), gridWidth)
            drawLine(cropLine.copy(alpha = 0.48f), Offset(crop.left, y), Offset(crop.right, y), gridWidth)
        }

        fun handleLine(start: Offset, end: Offset) = drawLine(
            color = cropLine,
            start = start,
            end = end,
            strokeWidth = handleWidth,
            cap = StrokeCap.Square,
        )
        val centreX = (crop.left + crop.right) / 2f
        val centreY = (crop.top + crop.bottom) / 2f
        handleLine(Offset(crop.left, crop.top), Offset(crop.left + handleLength, crop.top))
        handleLine(Offset(crop.left, crop.top), Offset(crop.left, crop.top + handleLength))
        handleLine(Offset(crop.right, crop.top), Offset(crop.right - handleLength, crop.top))
        handleLine(Offset(crop.right, crop.top), Offset(crop.right, crop.top + handleLength))
        handleLine(Offset(crop.left, crop.bottom), Offset(crop.left + handleLength, crop.bottom))
        handleLine(Offset(crop.left, crop.bottom), Offset(crop.left, crop.bottom - handleLength))
        handleLine(Offset(crop.right, crop.bottom), Offset(crop.right - handleLength, crop.bottom))
        handleLine(Offset(crop.right, crop.bottom), Offset(crop.right, crop.bottom - handleLength))
        handleLine(Offset(centreX - handleLength / 2f, crop.top), Offset(centreX + handleLength / 2f, crop.top))
        handleLine(Offset(centreX - handleLength / 2f, crop.bottom), Offset(centreX + handleLength / 2f, crop.bottom))
        handleLine(Offset(crop.left, centreY - handleLength / 2f), Offset(crop.left, centreY + handleLength / 2f))
        handleLine(Offset(crop.right, centreY - handleLength / 2f), Offset(crop.right, centreY + handleLength / 2f))
    }
}

/**
 * Which handle the finger grabbed, or `null` if it grabbed none.
 *
 * [CropHandle.MOVE] is still returned for the inside of the frame, but the gesture discards it: from
 * the moment dragging moves the photo, moving the frame by its middle would be asking two things of
 * the same touch. Whoever needs that has the accessibility actions.
 */
internal fun hitCropHandle(frame: CropFrame, position: Offset, radius: Float): CropHandle? {
    val nearLeft = kotlin.math.abs(position.x - frame.left) <= radius
    val nearRight = kotlin.math.abs(position.x - frame.right) <= radius
    val nearTop = kotlin.math.abs(position.y - frame.top) <= radius
    val nearBottom = kotlin.math.abs(position.y - frame.bottom) <= radius
    val beside = position.y in (frame.top - radius)..(frame.bottom + radius)
    val across = position.x in (frame.left - radius)..(frame.right + radius)
    return when {
        nearLeft && nearTop -> CropHandle.TOP_LEFT
        nearRight && nearTop -> CropHandle.TOP_RIGHT
        nearRight && nearBottom -> CropHandle.BOTTOM_RIGHT
        nearLeft && nearBottom -> CropHandle.BOTTOM_LEFT
        nearLeft && beside -> CropHandle.LEFT
        nearRight && beside -> CropHandle.RIGHT
        nearTop && across -> CropHandle.TOP
        nearBottom && across -> CropHandle.BOTTOM
        position.x in frame.left..frame.right && position.y in frame.top..frame.bottom -> CropHandle.MOVE
        else -> null
    }
}

/**
 * The crop drawer: only the aspect ratios.
 *
 * Everything else — straighten, rotate, flip, reset — moved up over the photo. Here there was a list
 * of nine sections squeezed into three hundred points of height, and each of them was height stolen
 * from what is being framed. The aspect ratios stay because they are a choice between names, and a
 * name is not dragged over an image.
 */
@Composable
private fun CropAspectSheet(
    state: EditorUiState,
    onSelectCropAspect: (String?) -> Unit,
    onOpenPerspective: () -> Unit,
) {
    val geometry = state.recipe?.geometry ?: Geometry()
    val aspectDescription = stringResource(Res.string.editor_crop_aspect_description)
    // The perspective sits where the curve sits beside Light: fixed at the end, not lost after the
    // last aspect ratio of a row that scrolls.
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Row(
        modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState())
            .padding(start = ImagoSpacing.Lg, end = ImagoSpacing.Sm, top = ImagoSpacing.Md, bottom = ImagoSpacing.Md)
            .semantics { contentDescription = aspectDescription },
        horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
    ) {
        CropAspectButton(
            label = stringResource(Res.string.editor_aspect_free),
            selected = geometry.aspectLock == null,
            onClick = { onSelectCropAspect(null) },
        )
        CropAspectButton(
            label = stringResource(Res.string.editor_original),
            selected = geometry.aspectLock == ORIGINAL_CROP_ASPECT,
            onClick = { onSelectCropAspect(ORIGINAL_CROP_ASPECT) },
        )
        commonCropAspects.forEach { aspect ->
            CropAspectButton(
                label = aspect.id,
                selected = geometry.aspectLock == aspect.id,
                onClick = { onSelectCropAspect(aspect.id) },
            )
        }
    }
    SubToolChip(
        label = EditorSheet.PERSPECTIVE.subToolLabel(),
        icon = EditorSheet.PERSPECTIVE.subToolIcon(),
        onClick = onOpenPerspective,
        modifier = Modifier.padding(end = ImagoSpacing.Lg),
    )
    }
}

/** The White Balance Selector: turn it on, hand it what the loupe read, keep it or go back. */
data class WhiteBalancePickActions(
    val onStart: () -> Unit,
    val onPick: (eu.studio742.imago.core.render.NeutralWhiteBalance?) -> Unit,
    val onAccept: () -> Unit,
    val onCancel: () -> Unit,
    val onPreset: (WhiteBalancePreset) -> Unit,
    /** The RAW profile's browser, at the top of the Light panel. */
    val onProfile: (RawProfileChoice) -> Unit,
    /** Moves an old RAW edit to the current development. */
    val onUpgradeDevelopment: () -> Unit,
    /** The lens corrections the RAW carries, at the top of the Optics panel. */
    val onFileLensCorrection: (Boolean) -> Unit,
)

/** What the perspective sheet asks of the screen besides the sliders, which go the way of all others. */
data class PerspectiveActions(
    val onConstrainCrop: (Boolean) -> Unit,
    val onReset: () -> Unit,
    val onUprightMode: (String) -> Unit,
    val onGuideGestureStart: () -> Unit,
    val onGuidesChange: (List<UprightGuide>) -> Unit,
    val onGuideGestureEnd: () -> Unit,
    val onRemoveLastGuide: () -> Unit,
    val onClearGuides: () -> Unit,
)

/**
 * The perspective, opened from the crop the way the curve opens from Light: the same `SliderPanel`,
 * under a header that goes back to the crop.
 *
 * The stage shows the result and not the crop's whole photo: the sliders are judged by the frame
 * they produce, and the grid drawn while one is dragged is what tells parallel lines from nearly
 * parallel ones.
 */
@Composable
private fun PerspectivePanel(
    state: EditorUiState,
    editingKey: Any?,
    onEditing: (Any?) -> Unit,
    onAdjustment: (Adjustment, Float) -> Unit,
    onAdjustmentFinished: () -> Unit,
    onResetAdjustment: (Adjustment) -> Unit,
    actions: PerspectiveActions,
    onClose: () -> Unit,
) {
    val chromeAlpha by animateFloatAsState(
        targetValue = if (editingKey == null) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "perspectiveChrome",
    )
    val perspective = state.recipe?.geometry?.perspective ?: Perspective()
    Column(Modifier.fillMaxSize()) {
        SubToolHeader(
            title = EditorSheet.PERSPECTIVE.subToolLabel(),
            onClose = onClose,
            onReset = actions.onReset.takeIf { perspective != Perspective() },
            modifier = Modifier.alpha(chromeAlpha).padding(horizontal = ImagoSpacing.Lg),
        )
        UprightRow(
            perspective = perspective,
            detecting = state.isDetectingUpright,
            notice = state.uprightNotice,
            actions = actions,
            modifier = Modifier.alpha(chromeAlpha).padding(horizontal = ImagoSpacing.Lg),
        )
        ConstrainCropRow(
            checked = perspective.constrainCrop,
            onCheckedChange = actions.onConstrainCrop,
            modifier = Modifier.alpha(chromeAlpha).padding(horizontal = ImagoSpacing.Lg),
        )
        SliderPanel(
            state = state,
            groups = listOf(
                AdjustmentGroup(
                    title = null,
                    entries = listOf(
                        Adjustment.PERSPECTIVE_DISTORTION to stringResource(Res.string.editor_perspective_distortion),
                        Adjustment.PERSPECTIVE_VERTICAL to stringResource(Res.string.editor_perspective_vertical),
                        Adjustment.PERSPECTIVE_HORIZONTAL to stringResource(Res.string.editor_perspective_horizontal),
                        Adjustment.PERSPECTIVE_ASPECT to stringResource(Res.string.editor_perspective_aspect),
                        Adjustment.PERSPECTIVE_SCALE to stringResource(Res.string.editor_perspective_scale),
                        Adjustment.PERSPECTIVE_OFFSET_X to stringResource(Res.string.editor_perspective_offset_x),
                        Adjustment.PERSPECTIVE_OFFSET_Y to stringResource(Res.string.editor_perspective_offset_y),
                    ),
                ),
            ),
            editingKey = editingKey,
            onEditing = onEditing,
            onAdjustment = onAdjustment,
            onAdjustmentFinished = onAdjustmentFinished,
            onResetAdjustment = onResetAdjustment,
        )
    }
}

/**
 * Lightroom's Upright modes that the app can do so far — off and guided — and, in guided, what the
 * finger does on the photo and how many guides there are. The automatic modes join this row when
 * they exist, not before.
 */
@Composable
private fun UprightRow(
    perspective: Perspective,
    detecting: Boolean,
    notice: UiText?,
    actions: PerspectiveActions,
    modifier: Modifier = Modifier,
) {
    val guided = perspective.upright == UPRIGHT_GUIDED
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.editor_upright),
                style = MaterialTheme.typography.bodyMedium,
                color = ImagoUi.colors.text,
                modifier = Modifier.weight(1f),
            )
            if (detecting) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ImagoUi.colors.accent)
            }
        }
        // Six modes do not fit a phone's width: the row scrolls, as the crop's aspect ratios do.
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
        ) {
            listOf(UPRIGHT_OFF, UPRIGHT_AUTO, UPRIGHT_LEVEL, UPRIGHT_VERTICAL, UPRIGHT_FULL, UPRIGHT_GUIDED).forEach { mode ->
                CropAspectButton(
                    label = stringResource(uprightModeName(mode)),
                    selected = perspective.upright == mode,
                    onClick = { actions.onUprightMode(mode) },
                )
            }
        }
        notice?.let {
            Text(
                text = it.resolve(),
                style = MaterialTheme.typography.bodySmall,
                color = ImagoUi.colors.tertiaryText,
            )
        }
        if (guided) {
            Text(
                text = stringResource(Res.string.editor_upright_guided_hint, MIN_UPRIGHT_GUIDES, MAX_UPRIGHT_GUIDES),
                style = MaterialTheme.typography.bodySmall,
                color = ImagoUi.colors.tertiaryText,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.editor_upright_guides_count, perspective.guides.size, MAX_UPRIGHT_GUIDES),
                    style = MaterialTheme.typography.labelLarge,
                    color = ImagoUi.colors.secondaryText,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = actions.onRemoveLastGuide, enabled = perspective.guides.isNotEmpty()) {
                    Text(stringResource(Res.string.editor_upright_remove_last))
                }
                TextButton(onClick = actions.onClearGuides, enabled = perspective.guides.isNotEmpty()) {
                    Text(stringResource(Res.string.editor_upright_clear))
                }
            }
        }
    }
}

@Composable
private fun ConstrainCropRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = SwitchRow(
    title = stringResource(Res.string.editor_constrain_crop),
    hint = stringResource(Res.string.editor_constrain_crop_hint),
    checked = checked,
    onCheckedChange = onCheckedChange,
    modifier = modifier,
)

/** The lens corrections the RAW carries, at the top of the Optics panel; a spinner while the photo develops again. */
@Composable
private fun FileLensCorrectionRow(
    checked: Boolean,
    working: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = SwitchRow(
    title = stringResource(Res.string.editor_file_lens_correction),
    hint = stringResource(Res.string.editor_file_lens_correction_hint),
    checked = checked,
    onCheckedChange = onCheckedChange,
    working = working,
    modifier = modifier,
)

@Composable
private fun SwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    working: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .sizeIn(minHeight = ImagoSizes.TouchTarget)
            .padding(vertical = ImagoSpacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = ImagoUi.colors.text,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = ImagoUi.colors.tertiaryText,
            )
        }
        if (working) {
            CircularProgressIndicator(color = ImagoUi.colors.accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        // The row is the control: the switch only shows its state, so the touch is not counted twice.
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = ImagoUi.colors.accent),
        )
    }
}

/**
 * The grid drawn over the photo while a perspective slider is dragged. Lines that should be vertical
 * or level are judged against it; without it "almost parallel" looks parallel.
 */
@Composable
private fun PerspectiveGrid(bounds: PhotoBounds, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 1.dp.toPx()
        val color = Color.White.copy(alpha = 0.35f)
        for (division in 1 until PERSPECTIVE_GRID_DIVISIONS) {
            val x = bounds.left + bounds.width * division / PERSPECTIVE_GRID_DIVISIONS
            val y = bounds.top + bounds.height * division / PERSPECTIVE_GRID_DIVISIONS
            drawLine(color, Offset(x, bounds.top), Offset(x, bounds.bottom), stroke)
            drawLine(color, Offset(bounds.left, y), Offset(bounds.right, y), stroke)
        }
    }
}

private const val PERSPECTIVE_GRID_DIVISIONS = 8

/** How far from a guide's end a finger still takes it: the size of a fingertip, as the crop's handles. */
private val GUIDE_HANDLE_HIT_RADIUS = 28.dp

/**
 * Rotate, flip and reset, in a capsule over the photo.
 *
 * They were in the drawer, and forced opening a tall panel for a one-tap action. The capsule is the
 * same language as the zoom badge — translucent black and rounded corners — so there are not two ways
 * of saying "this floats over the image".
 */
@Composable
private fun CropActionRow(
    rotation: Int,
    mirrorH: Boolean,
    mirrorV: Boolean,
    canReset: Boolean,
    onRotateClockwise: () -> Unit,
    onToggleMirrorHorizontal: () -> Unit,
    onToggleMirrorVertical: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(ImagoRadii.Pill))
            .background(ImagoUi.colors.imageShade.copy(alpha = 0.56f))
            .padding(horizontal = ImagoSpacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CropActionButton(
            icon = Icons.Outlined.Rotate90DegreesCw,
            label = if (rotation == 0) stringResource(Res.string.editor_rotate_90) else stringResource(Res.string.editor_rotate_90_now, rotation),
            active = rotation != 0,
            onClick = onRotateClockwise,
        )
        CropActionButton(
            icon = Icons.Outlined.SwapHoriz,
            label = stringResource(Res.string.editor_flip_horizontal),
            active = mirrorH,
            onClick = onToggleMirrorHorizontal,
        )
        CropActionButton(
            icon = Icons.Outlined.SwapVert,
            label = stringResource(Res.string.editor_flip_vertical),
            active = mirrorV,
            onClick = onToggleMirrorVertical,
        )
        CropActionButton(
            icon = Icons.Outlined.Restore,
            label = stringResource(Res.string.editor_reset_geometry),
            active = false,
            enabled = canReset,
            onClick = onReset,
        )
    }
}

@Composable
private fun CropActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> ImagoDarkPalette.disabledText
                active -> ImagoUi.colors.imageAccent
                else -> ImagoUi.colors.onImage
            },
            modifier = Modifier.size(ImagoSizes.IconLarge),
        )
    }
}

@Composable
private fun CropAspectButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (selected) ImagoUi.colors.accent.copy(alpha = 0.22f) else ImagoUi.colors.elevated,
        shape = RoundedCornerShape(ImagoRadii.Medium),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) ImagoUi.colors.accent else ImagoUi.colors.border,
        ),
    ) {
        Text(
            text = if (selected) "✓ $label" else label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) ImagoUi.colors.emphasis else ImagoUi.colors.secondaryText,
            modifier = Modifier.padding(horizontal = ImagoSpacing.Md, vertical = ImagoSpacing.Md),
        )
    }
}

@Composable
private fun HslPanel(
    state: EditorUiState,
    editingKey: Any?,
    onEditing: (Any?) -> Unit,
    onSelectBand: (HslColorBand) -> Unit,
    onHsl: (HslColorBand, HslComponent, Float) -> Unit,
    onAdjustmentFinished: () -> Unit,
    onResetHsl: (HslColorBand, HslComponent) -> Unit,
    onClose: () -> Unit,
) {
    val selectorAlpha by animateFloatAsState(
        targetValue = if (editingKey == null) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "hslSelector",
    )
    Column(Modifier.fillMaxSize()) {
        SubToolHeader(
            title = stringResource(Res.string.editor_color_mixer),
            onClose = onClose,
            onReset = null,
            modifier = Modifier.alpha(selectorAlpha).padding(horizontal = ImagoSpacing.Lg),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(selectorAlpha)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs),
            horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Xl),
        ) {
            HslColorBand.entries.forEach { band ->
                val bandLabel = band.historyLabel()
                val selected = state.selectedHslBand == band
                Box(
                    modifier = Modifier
                        .size(ImagoSizes.TouchTarget)
                        .clip(CircleShape)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelectBand(band) },
                        )
                        // Without this TalkBack only sees a coloured circle: the colour is the only clue.
                        .semantics { contentDescription = bandLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 27.dp else 23.dp)
                            .clip(CircleShape)
                            .background(band.selectorColor())
                            .then(
                                if (selected) Modifier.border(2.dp, ImagoUi.colors.emphasis, CircleShape)
                                else Modifier.border(1.dp, ImagoUi.colors.border, CircleShape),
                            ),
                    )
                }
            }
        }
        val band = state.selectedHslBand
        val values = state.recipe?.hslBand(band) ?: eu.studio742.imago.core.model.HslBand()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ImagoSpacing.Lg),
            verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs),
        ) {
            HslComponent.entries.forEach { component ->
                ImagoParameterSlider(
                    label = component.historyLabel(),
                    value = values.component(component),
                    neutral = 0f,
                    range = -100f..100f,
                    pointerKey = "$band-$component",
                    editingKey = editingKey,
                    onEditing = onEditing,
                    valueText = { "%+.0f".format(it) },
                    onValueChange = { onHsl(band, component, it) },
                    onValueChangeFinished = onAdjustmentFinished,
                    onReset = { onResetHsl(band, component) },
                )
            }
        }
    }
}

private fun HslColorBand.selectorColor() = when (this) {
    HslColorBand.RED -> Color(0xFFE14B4B)
    HslColorBand.ORANGE -> Color(0xFFF08A3C)
    HslColorBand.YELLOW -> Color(0xFFE4C84B)
    HslColorBand.GREEN -> Color(0xFF52A86A)
    HslColorBand.AQUA -> Color(0xFF48B9B3)
    HslColorBand.BLUE -> Color(0xFF4F79D8)
    HslColorBand.PURPLE -> Color(0xFF8B68C8)
    HslColorBand.MAGENTA -> Color(0xFFC85A99)
}

/** The curve's edit key; its handles are not sliders but fade the panel all the same. */
private const val CURVE_EDITING_KEY = "curve"

/** How far the drawer is open. The bar under it is always there; this is only the tool's panel. */
internal enum class DrawerDetent { CLOSED, NORMAL, EXPANDED }

/** The panels that are lists, and so have more to show when the drawer is pulled up. */
private val EXPANDABLE_SHEETS = setOf(
    EditorSheet.ADJUSTMENTS,
    EditorSheet.HSL,
    EditorSheet.HISTORY,
    EditorSheet.MASKS,
    EditorSheet.MASK_ADJUSTMENTS,
    EditorSheet.PERSPECTIVE,
)

/** The share of the window an expanded panel takes; the top bar and some photo stay above it. */
private const val EXPANDED_PANEL_FRACTION = 0.7f

/** Faster than this, in dp per second, a released handle goes on to the next detent. */
private const val DRAWER_FLING_VELOCITY = 400f

/** What a tap on a button of the bar does. */
internal sealed interface ToolTap {
    data object OpenLibrary : ToolTap
    data object Close : ToolTap
    data class Open(val sheet: EditorSheet) : ToolTap
}

/**
 * A tap on the bar opens the tool, or closes it if it is the one already open — the bar stays, only
 * the panel goes. In a rail nothing closes: there is no drawer, and the column would be left empty.
 */
internal fun toolTap(tool: EditorTool, openTool: EditorTool, drawer: DrawerDetent, rail: Boolean): ToolTap {
    val sheet = when (tool) {
        EditorTool.ADJUSTMENTS -> EditorSheet.ADJUSTMENTS
        EditorTool.CROP -> EditorSheet.CROP
        EditorTool.HISTORY -> EditorSheet.HISTORY
        EditorTool.REMOVE -> EditorSheet.REMOVE
        EditorTool.RECIPES -> return ToolTap.OpenLibrary
    }
    return if (!rail && drawer != DrawerDetent.CLOSED && tool == openTool) ToolTap.Close else ToolTap.Open(sheet)
}

/**
 * Where a released handle lands: on the nearest detent, or on the next one in the direction of a
 * flick. Heights in dp, the velocity in dp per second, negative upwards.
 */
internal fun settleDetent(height: Float, velocity: Float, normal: Float, expanded: Float): DrawerDetent {
    val detents = buildList {
        add(DrawerDetent.CLOSED to 0f)
        add(DrawerDetent.NORMAL to normal)
        if (expanded > normal + 1f) add(DrawerDetent.EXPANDED to expanded)
    }
    return when {
        velocity < -DRAWER_FLING_VELOCITY -> (detents.firstOrNull { it.second > height + 1f } ?: detents.last()).first
        velocity > DRAWER_FLING_VELOCITY -> (detents.lastOrNull { it.second < height - 1f } ?: detents.first()).first
        else -> detents.minBy { kotlin.math.abs(it.second - height) }.first
    }
}

/**
 * The drawer's handle: dragged, the panel follows the finger and lands on a detent when released;
 * tapped, it grows to show the whole list, or goes back to its usual height. TalkBack also gets a way
 * to close it.
 */
@Composable
private fun Modifier.drawerHandle(
    height: () -> Float,
    normal: Float,
    expanded: Float,
    onDrag: (Float) -> Unit,
    onSettle: suspend (DrawerDetent, from: Float) -> Unit,
    onToggle: () -> Unit,
    onClose: () -> Unit,
): Modifier {
    val density = LocalDensity.current.density
    val growsNow = height() < expanded - 1f
    val toggleLabel = stringResource(if (growsNow) Res.string.editor_panel_expand else Res.string.editor_panel_shrink)
    val closeLabel = stringResource(Res.string.editor_panel_close)
    val dragState = rememberDraggableState { delta -> onDrag((height() - delta / density).coerceIn(0f, expanded)) }
    return this
        .draggable(
            state = dragState,
            orientation = Orientation.Vertical,
            onDragStarted = { onDrag(height()) },
            onDragStopped = { velocity ->
                val from = height()
                onSettle(settleDetent(from, velocity / density, normal, expanded), from)
            },
        )
        .clickable(onClickLabel = toggleLabel, role = Role.Button, onClick = onToggle)
        .semantics {
            customActions = listOf(CustomAccessibilityAction(closeLabel) { onClose(); true })
        }
}

/** The drawer's height with the curve open: the handle, the header, the channels and the hint. */
private val CURVE_PANEL_HEIGHT = 168.dp

/**
 * How far the plot steps in from the curve's own box. The end points sit on the plot's edge, and
 * without this margin half of the circle a finger can grab would fall outside the box.
 */
private val CURVE_TOUCH_INSET = 16.dp

/** How close to a point a finger has to land to take it. */
private val CURVE_POINT_HIT_RADIUS = 24.dp

/** The size the library's kept RAW render is asked at; any request up to it is the same render. */
private const val EDITOR_PLACEHOLDER_PIXELS = 360

/** If the stage never says it drew, the placeholder goes anyway after this long. */
private const val STAGE_FIRST_FRAME_LIMIT_MS = 4_000L
