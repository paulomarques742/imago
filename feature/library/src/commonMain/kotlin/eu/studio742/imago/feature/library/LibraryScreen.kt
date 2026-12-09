@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package eu.studio742.imago.feature.library

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import eu.studio742.imago.core.model.AlbumPlace
import eu.studio742.imago.core.designsystem.i18n.resolve
import eu.studio742.imago.core.designsystem.i18n.resolveNow
import eu.studio742.imago.core.designsystem.i18n.toUiText
import eu.studio742.imago.core.designsystem.i18n.UiText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import eu.studio742.imago.feature.library.resources.*
import eu.studio742.imago.core.render.LibraryRawEdits
import eu.studio742.imago.core.render.developedLibraryRaw
import eu.studio742.imago.core.render.developedRawTile
import eu.studio742.imago.core.render.libraryAuth
import eu.studio742.imago.core.render.rawQuickPreview
import eu.studio742.imago.core.render.withRecipe
import coil3.request.crossfade
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import coil3.compose.LocalPlatformContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import eu.studio742.imago.core.designsystem.ImagoChipRow
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.ImagoNavBarSurface
import eu.studio742.imago.core.designsystem.ImagoRadii
import eu.studio742.imago.core.designsystem.ImagoSizes
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.ImagoWidthClass
import eu.studio742.imago.core.designsystem.LocalImagoWindow
import eu.studio742.imago.core.designsystem.PhotoOverlayIcon
import eu.studio742.imago.core.designsystem.ImagoBrand
import eu.studio742.imago.core.designsystem.ImagoBrandMark
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import eu.studio742.imago.core.data.CatalogSyncState
import eu.studio742.imago.core.model.LibraryFilter
import eu.studio742.imago.core.model.MediaTypeFilter
import eu.studio742.imago.core.render.editedAspectRatio
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The grid and its skeleton share these values. */
private val GRID_GUTTER = 6.dp

/**
 * The width the wide grid aims for when there is room to spare.
 *
 * It is not a hard minimum — it is the target from which the number of columns that make sense is
 * counted. A tile much larger than this stops being a grid and becomes a gallery of half a dozen
 * photos, which is what happened on a tablet with the phone's three fixed columns.
 */
private val GRID_TILE_TARGET = 200.dp

/**
 * The earliest year the date picker offers.
 *
 * An Immich library can have scans of old photographs; 1826 is the date of the oldest known one,
 * and serves as the bottom of the scale without inventing an arbitrary limit.
 */
private const val FIRST_PHOTOGRAPH_YEAR = 1826
private val TILE_RADIUS = 12.dp

/** How long to wait for the month the jump asked for before giving up on it. */
private const val MONTH_LOAD_TIMEOUT_MS = 4_000L
private val EDIT_DOT_SIZE = 7.dp

/** How much a tile the current selection does not accept is dimmed. */
private const val DISABLED_TILE_ALPHA = .35f

/**
 * How many columns fit in the window.
 *
 * Three is what the phone gets, and it is still what is used there. The steps above are not for
 * "tablets" but for widths: a phone held sideways and half a tablet screen end up in the same place,
 * which is what we want.
 */
@Composable
private fun gridColumns(): Int {
    val window = LocalImagoWindow.current
    return when (window.widthClass) {
        ImagoWidthClass.Compact -> 3
        ImagoWidthClass.Medium -> 4
        ImagoWidthClass.Expanded -> (window.width / GRID_TILE_TARGET).toInt().coerceIn(5, 8)
    }
}

@Composable
fun LibraryRoute(
    onOpenAsset: (AssetUiModel, List<AssetUiModel>) -> Unit,
    onOpenRecipes: () -> Unit,
    onOpenComposer: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Null where the library has no trash to show. */
    onOpenTrash: (() -> Unit)? = null,
    /** Null where this platform cannot import; given the library to import into. */
    onOpenImport: ((String) -> Unit)? = null,
    /**
     * The photos chosen on their way to a composition.
     *
     * The second argument drops the selection, and belongs to whoever receives it: while the
     * composition is not chosen nothing has happened yet, and closing the sheet without choosing
     * anything has to return the library exactly as it was.
     */
    onComposeSelection: (List<AssetUiModel>, onAdded: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    /** The photo open in the side pane, when there is one. On a narrow screen there is none. */
    selectedAssetId: String? = null,
    /** The photo we came from: the grid reappears centred on it instead of at the top. */
    focusAssetId: String? = null,
    onFocusConsumed: () -> Unit = {},
    /**
     * The view whoever navigated here asked for, or null to leave the library where it was.
     *
     * The bottom bar now lives outside the library, and from there "Albums" has to reach the albums
     * and not just the last place the grid was left. It is a one-off request — [onSectionConsumed]
     * clears it — so that switching views in here is not undone by it afterwards.
     */
    section: LibrarySection? = null,
    onSectionConsumed: () -> Unit = {},
    /** The map or a person's photos, asked for from the detail; one-off, like [section]. */
    request: LibraryRequest? = null,
    onRequestConsumed: () -> Unit = {},
    viewModel: LibraryViewModel = libraryViewModel(),
) {
    LaunchedEffect(section) {
        section?.let {
            viewModel.selectSection(it)
            onSectionConsumed()
        }
    }
    LaunchedEffect(request) {
        request?.let {
            viewModel.clearSelection()
            viewModel.handle(it)
            onRequestConsumed()
        }
    }
    var albumPick by remember { mutableStateOf<AlbumPick?>(null) }
    val remembered by viewModel.rememberedTransfer.collectAsStateWithLifecycle()
    val chooseTransfer = rememberFolderTransfer(remembered, viewModel::rememberTransfer)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Box(modifier) {
        LibraryHost(
            viewModel = viewModel,
            modifier = Modifier.fillMaxSize(),
            picker = null,
            selectedAssetId = selectedAssetId,
            focusAssetId = focusAssetId,
            onFocusConsumed = onFocusConsumed,
            onOpenAsset = onOpenAsset,
            onOpenRecipes = onOpenRecipes,
            onOpenComposer = onOpenComposer,
            onOpenSettings = onOpenSettings,
            onOpenTrash = onOpenTrash,
            onOpenImport = onOpenImport,
            onComposeSelection = { selected -> onComposeSelection(selected, viewModel::clearSelection) },
            albumEditing = AlbumEditing(
                onNewAlbum = { name, place -> albumPick = AlbumPick.New(name, place) },
                places = viewModel::newAlbumPlaces,
                onAddPhotos = { album -> albumPick = AlbumPick.Into(album) },
                onRename = viewModel::renameOpenAlbum,
                onDelete = viewModel::deleteOpenAlbum,
            ),
        )
        // A place opened from the map shows as an album; closing it comes back to the map.
        if (state.showingMap && state.selectedAlbum == null) {
            PhotoMapScreen(
                state = state,
                onBack = viewModel::closeMap,
                onOpenPlace = { viewModel.openPlace(it); viewModel.clearSelection() },
                onCameraChange = viewModel::mapMoved,
                onRetry = viewModel::loadMap,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Laid over the library and not in its place: the grid underneath keeps where it was.
        albumPick?.let { pick ->
            LibraryPickerRoute(
                title = when (pick) {
                    is AlbumPick.New -> pick.name
                    is AlbumPick.Into -> stringResource(Res.string.library_album_pick_title, pick.album.name)
                },
                subtitle = (pick as? AlbumPick.New)?.let { stringResource(Res.string.library_album_pick_new_subtitle) },
                confirmLabel = stringResource(if (pick is AlbumPick.New) Res.string.library_album_create else Res.string.library_add),
                onConfirm = { chosen ->
                    albumPick = null
                    when {
                        pick is AlbumPick.New && viewModel.isDeviceLibrary ->
                            chooseTransfer { transfer -> viewModel.createAlbum(pick.name, chosen, transfer, pick.place) }
                        pick is AlbumPick.New -> viewModel.createAlbum(pick.name, chosen)
                        pick is AlbumPick.Into && pick.album.isFolder ->
                            chooseTransfer { transfer -> viewModel.addToAlbum(pick.album, chosen, transfer) }
                        pick is AlbumPick.Into -> viewModel.addToAlbum(pick.album, chosen)
                    }
                },
                onCancel = { albumPick = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** What the photos being chosen are for: a new album, named already, or one that exists. */
private sealed interface AlbumPick {
    data class New(val name: String, val place: String?) : AlbumPick
    data class Into(val album: AlbumUiModel) : AlbumPick
}

/** What the library does to its albums. A picker only chooses, and has none. */
internal class AlbumEditing(
    val onNewAlbum: (name: String, place: String?) -> Unit,
    val onAddPhotos: (AlbumUiModel) -> Unit,
    val onRename: (name: String) -> Unit,
    val onDelete: () -> Unit,
    /** Where a new album can go, when there is a choice: the folders chosen on a computer. */
    val places: suspend () -> List<AlbumPlace> = { emptyList() },
)

/**
 * The key of the instance that serves the pickers.
 *
 * Without it the picker shared the `ViewModel` with the library — it is the same activity — and
 * inherited the album, the chip and the selection that were there. Worse: choosing here left photos
 * marked in the library when going back to it.
 */
private const val PICKER_KEY = "library-picker"

/**
 * The library serving as a picker for another screen.
 *
 * It is the same screen, and that is the point: whoever fetches photos for a composition has the
 * albums there, the chips, the search, the jump to a date and the year ruler — instead of the bare
 * three-column grid the composer used to have as a picker.
 */
@Composable
fun LibraryPickerRoute(
    title: String,
    onConfirm: (List<AssetUiModel>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** A page background does not accept videos; an element does. */
    allowsVideo: Boolean = true,
    /** Another app asking for videos only does not accept photos. */
    allowsPhotos: Boolean = true,
    /** With a single choice, tapping decides and closes: there is nothing to confirm afterwards. */
    multiple: Boolean = true,
    confirmLabel: String = stringResource(Res.string.library_add),
    viewModel: LibraryViewModel = libraryViewModel(key = PICKER_KEY),
) {
    // The selection starts empty every time the picker opens: what was left from last time says
    // nothing about this one, and the `ViewModel` survives the screen closing.
    LaunchedEffect(Unit) { viewModel.clearSelection() }
    LibraryHost(
        viewModel = viewModel,
        modifier = modifier,
        picker = PickerMode(
            title = title,
            subtitle = subtitle,
            allowsVideo = allowsVideo,
            allowsPhotos = allowsPhotos,
            multiple = multiple,
            confirmLabel = confirmLabel,
            onConfirm = { chosen ->
                viewModel.clearSelection()
                onConfirm(chosen)
            },
            onCancel = {
                viewModel.clearSelection()
                onCancel()
            },
        ),
        selectedAssetId = null,
        focusAssetId = null,
        onFocusConsumed = {},
        onOpenAsset = { _, _ -> },
        onOpenRecipes = {},
        onOpenComposer = {},
        onOpenSettings = {},
        onComposeSelection = {},
    )
}

/** What the picker needs to know about itself. */
internal data class PickerMode(
    val title: String,
    val subtitle: String?,
    val allowsVideo: Boolean,
    val allowsPhotos: Boolean = true,
    val multiple: Boolean,
    val confirmLabel: String,
    val onConfirm: (List<AssetUiModel>) -> Unit,
    val onCancel: () -> Unit,
)

/**
 * What connects the `ViewModel` to the screen, be it the library or a picker.
 *
 * A single definition because the connection is the same in both cases: what changes is [picker],
 * and it is what the screen reads to know whether it is browsing or choosing.
 */
@Composable
private fun LibraryHost(
    viewModel: LibraryViewModel,
    modifier: Modifier,
    picker: PickerMode?,
    selectedAssetId: String?,
    focusAssetId: String?,
    onFocusConsumed: () -> Unit,
    onOpenAsset: (AssetUiModel, List<AssetUiModel>) -> Unit,
    onOpenRecipes: () -> Unit,
    onOpenComposer: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Null where the library has no trash to show. */
    onOpenTrash: (() -> Unit)? = null,
    /** Null where this platform cannot import; given the library to import into. */
    onOpenImport: ((String) -> Unit)? = null,
    onComposeSelection: (List<AssetUiModel>) -> Unit,
    albumEditing: AlbumEditing? = null,
) {
    val sourceId by viewModel.selectedSource.collectAsStateWithLifecycle()
    val savedSourceState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val assetPages by viewModel.assets.collectAsStateWithLifecycle()
    val assets = key(assetPages) { assetPages.collectAsLazyPagingItems() }
    val filter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val mediaType by viewModel.activeMediaType.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val catalogSync by viewModel.catalogSync.collectAsStateWithLifecycle()
    var retriedDateNavigation by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.gridRevision) { if (uiState.gridRevision > 0) assets.refresh() }
    val hasTrash = remember(sourceId) { viewModel.hasTrash }

    LaunchedEffect(assets.loadState.refresh, assets.itemCount, uiState.isLoadingNavigation) {
        if (
            assets.loadState.refresh is LoadState.NotLoading &&
            assets.itemCount > 0 &&
            uiState.months.isEmpty() &&
            !uiState.isLoadingNavigation &&
            !retriedDateNavigation
        ) {
            retriedDateNavigation = true
            viewModel.refreshNavigation()
        }
    }

    savedSourceState.SaveableStateProvider(sourceId) {
        LibraryScreen(
            modifier = modifier,
            picker = picker,
            selectedAssetId = selectedAssetId,
            focusAssetId = focusAssetId,
            onFocusConsumed = onFocusConsumed,
            catalogSync = catalogSync,
            onResolveAssetIndex = viewModel::indexOfAsset,
            onResolveDateIndex = viewModel::indexOfDate,
            onRequestMonth = viewModel::loadMonthFor,
            assets = assets,
            filter = filter,
            mediaType = mediaType,
            uiState = uiState,
            // Changing the slice drops what was chosen — but only in the library, where still counting
            // photos the new view does not show could not be explained on screen. In a picker it is the
            // other way round: the chip and the album are how one looks for what is left to choose,
            // and losing the selection on every change kept it from gathering photos from different places.
            onFilterChange = { viewModel.selectFilter(it); if (picker == null) viewModel.clearSelection() },
            onMediaTypeChange = { viewModel.selectMediaType(it); if (picker == null) viewModel.clearSelection() },
            onShowPeople = { viewModel.showPeople(); if (picker == null) viewModel.clearSelection() },
            onOpenMemory = { viewModel.openMemory(it); viewModel.clearSelection() },
            onOpenPerson = { viewModel.openPerson(it); if (picker == null) viewModel.clearSelection() },
            onSectionChange = { viewModel.selectSection(it); if (picker == null) viewModel.clearSelection() },
            onSelectMonth = viewModel::selectMonth,
            onOpenAlbum = { viewModel.openAlbum(it); if (picker == null) viewModel.clearSelection() },
            onHideAlbumsFromGrid = viewModel::hideAlbumsFromGrid,
            onRevealHiddenAlbums = viewModel::revealHiddenAlbums,
            onCloseAlbum = { viewModel.closeAlbum(); if (picker == null) viewModel.clearSelection() },
            onOpenAsset = onOpenAsset,
            onOpenRecipes = onOpenRecipes,
            onOpenComposer = onOpenComposer,
            selectionBar = { selection, work -> LibrarySelectionBar(viewModel, selection, work, onComposeSelection) },
            // In the unified library a new album would have to be on one side or the other: it is made in that library.
            albumEditing = albumEditing?.takeIf { sourceId != eu.studio742.imago.core.model.UNIFIED_LIBRARY_ID },
            onToggleSelection = viewModel::toggleSelection,
            onClearSelection = viewModel::clearSelection,
            onToggleFavorite = viewModel::toggleFavorite,
            onOpenSearch = viewModel::openSearch,
            onCloseSearch = viewModel::closeSearch,
            onQueryChange = viewModel::updateQuery,
            onSearchModeChange = viewModel::selectSearchMode,
            onAddSearchPerson = viewModel::addSearchPerson,
            onRemoveSearchPerson = viewModel::removeSearchPerson,
            onJumpToDate = viewModel::jumpToDate,
            onConsumePendingScroll = viewModel::consumePendingScroll,
            onConsumeActionError = viewModel::consumeActionError,
            onUndoBatch = viewModel::undoBatch,
            onDismissBatchUndo = viewModel::dismissBatchUndo,
            onRefresh = {
                assets.refresh()
                viewModel.refreshNavigation()
                if (viewModel.uiState.value.showingPeople) viewModel.loadPeople()
                viewModel.loadMemories()
                // Pulling down asks the server what changed, and what changed in the timeline counts
                // too: without this, a new month only appeared on the next launch. The albums are
                // already being asked for just above.
                viewModel.syncCatalog(refreshAlbums = false)
            },
            onOpenSettings = onOpenSettings,
            onOpenTrash = onOpenTrash?.takeIf { hasTrash },
            // Into an Immich library or the device's own photos. The unified view is both, and says neither.
            onOpenImport = onOpenImport?.takeIf {
                sourceId != eu.studio742.imago.core.model.UNIFIED_LIBRARY_ID &&
                    (importToDeviceAvailable || sourceId != eu.studio742.imago.core.model.DEVICE_LIBRARY_ID)
            }
                ?.let { open -> { open(sourceId) } },
            onOpenMap = viewModel::showMap,
            onOpenArchive = { viewModel.openArchive(); viewModel.clearSelection() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryScreen(
    modifier: Modifier,
    /** Null when this is the library; filled in when it is a picker for another screen. */
    picker: PickerMode?,
    selectedAssetId: String?,
    focusAssetId: String?,
    onFocusConsumed: () -> Unit,
    catalogSync: CatalogSyncState,
    onResolveAssetIndex: suspend (String) -> Int?,
    onResolveDateIndex: suspend (LocalDate) -> Int?,
    onRequestMonth: (LocalDate) -> Unit,
    assets: LazyPagingItems<AssetUiModel>,
    filter: LibraryFilter,
    mediaType: MediaTypeFilter,
    uiState: LibraryUiState,
    onFilterChange: (LibraryFilter) -> Unit,
    onMediaTypeChange: (MediaTypeFilter) -> Unit,
    onShowPeople: () -> Unit,
    onOpenMemory: (MemoryUiModel) -> Unit,
    onOpenPerson: (PersonUiModel) -> Unit,
    onSectionChange: (LibrarySection) -> Unit,
    onSelectMonth: (String?) -> Unit,
    onOpenAlbum: (AlbumUiModel) -> Unit,
    /** Which albums the albums grid leaves out from now on. */
    onHideAlbumsFromGrid: (Set<String>) -> Unit,
    onRevealHiddenAlbums: () -> Unit,
    onCloseAlbum: () -> Unit,
    onOpenAsset: (AssetUiModel, List<AssetUiModel>) -> Unit,
    onOpenRecipes: () -> Unit,
    onOpenComposer: () -> Unit,
    /** The bar while photos are chosen; it lives with the view model, which does the work. */
    selectionBar: @Composable (selection: List<AssetUiModel>, work: UiText?) -> Unit,
    albumEditing: AlbumEditing?,
    onToggleSelection: (AssetUiModel) -> Unit,
    onClearSelection: () -> Unit,
    onToggleFavorite: (AssetUiModel) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchModeChange: (SearchMode) -> Unit,
    onAddSearchPerson: (PersonUiModel) -> Unit,
    onRemoveSearchPerson: (PersonUiModel) -> Unit,
    onJumpToDate: (LocalDate) -> Unit,
    onConsumePendingScroll: () -> Unit,
    onConsumeActionError: () -> Unit,
    onUndoBatch: () -> Unit = {},
    onDismissBatchUndo: () -> Unit = {},
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Null where the library has no trash to show. */
    onOpenTrash: (() -> Unit)? = null,
    /** Null where there is nothing to import into: the device's library, the unified one, or no import here. */
    onOpenImport: (() -> Unit)? = null,
    onOpenMap: (() -> Unit)? = null,
    onOpenArchive: (() -> Unit)? = null,
) {
    // The order is that of priorities, and it is the opposite of what it looks like: the dispatcher
    // calls what was registered last first. In a picker, leaving it is the last resort — before that
    // "back" closes the album, closes the search, drops whatever is chosen.
    picker?.let { BackHandler(onBack = it.onCancel) }
    BackHandler(enabled = uiState.selectedAlbum != null, onBack = onCloseAlbum)
    BackHandler(enabled = uiState.selectedAlbum == null && uiState.isSearching, onBack = onCloseSearch)
    val selecting = uiState.selection.isNotEmpty()
    BackHandler(enabled = selecting, onBack = onClearSelection)
    // In a multi-choice picker, the circles are on the tiles from the start: here choosing is the
    // reason the screen is open, and hiding the mark until the first tap would be hiding it.
    val selectionVisible = selecting || picker?.multiple == true
    var datePicker by remember { mutableStateOf(false) }
    val gridState = rememberLazyStaggeredGridState()
    val snackbarHostState = remember { SnackbarHostState() }
    // Jumping to a date is scrolling to its index, counted in SQL over the whole catalogue. It used
    // to be a scan of the loaded list, which only found the destination if it was already there —
    // and so the jump had to slice the grid by month to put it there.
    var requestedFor by remember { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(uiState.pendingScrollDate, assets.itemCount) {
        val target = uiState.pendingScrollDate ?: return@LaunchedEffect
        val index = onResolveDateIndex(target)
        if (index != null && index < assets.itemCount) {
            snapshotFlow { gridState.layoutInfo.viewportSize.height }.first { it > 0 }
            gridState.scrollToItem(index)
            onConsumePendingScroll()
            return@LaunchedEffect
        }
        // The date is outside what the catalogue already has. That month is requested — one request —
        // and the effect runs again on its own when the rows come in.
        if (requestedFor != target) {
            requestedFor = target
            onRequestMonth(target)
            delay(MONTH_LOAD_TIMEOUT_MS)
        }
        // Either the month had nothing, or it did not arrive in time: giving up is better than leaving
        // the request pending to fire later, in the middle of another scroll.
        onConsumePendingScroll()
    }
    // Coming back from the detail puts the grid where it was. The scroll position does not survive —
    // on a narrow screen the library leaves the composition while the photo is open — but the paged
    // catalogue does, and that is where the photo we came from is looked up.
    LaunchedEffect(focusAssetId) {
        val target = focusAssetId ?: return@LaunchedEffect
        // The index comes from a count over the catalogue, not from a search in the loaded list. With
        // the whole timeline in Room, the photo we came from is almost always outside the window
        // paging has at hand — looking for it there almost never found it.
        val index = onResolveAssetIndex(target)
            ?: (0 until assets.itemCount).firstOrNull { assets.peek(it)?.id == target }
        if (index == null) {
            onFocusConsumed()
            return@LaunchedEffect
        }
        // The grid may not have been measured yet; without a measurement there is no centre to bring anything to.
        snapshotFlow { gridState.layoutInfo.viewportSize.height }.first { it > 0 }
        gridState.centreOn(index)
        onFocusConsumed()
    }
    LaunchedEffect(uiState.actionError, uiState.actionMessage) {
        val message = uiState.actionError ?: uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.resolveNow())
        onConsumeActionError()
    }
    val undoLabel = stringResource(Res.string.library_batch_undo)
    LaunchedEffect(uiState.batchUndo) {
        val undo = uiState.batchUndo ?: return@LaunchedEffect
        // Long enough to look at a few of the photos before deciding: undoing has no other way in.
        val result = snackbarHostState.showSnackbar(undo.message.resolveNow(), actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) onUndoBatch() else onDismissBatchUndo()
    }
    val inAlbum = uiState.selectedAlbum != null
    // The months the server counts describe the whole library — but they only describe *this* grid
    // when it is not sliced. In an album, a chip or a search the map does not serve, and fast
    // scrolling goes back to measuring itself by what is loaded.
    val describesTheGrid = filter == LibraryFilter.ALL &&
        uiState.query.isBlank() &&
        uiState.searchPeople.isEmpty() &&
        uiState.selectedAlbum == null
    val timeline = remember(uiState.months, describesTheGrid) {
        LibraryTimeline(if (describesTheGrid) uiState.months else emptyList())
    }
    Scaffold(
        modifier = modifier,
        containerColor = ImagoUi.colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(Modifier.background(ImagoUi.colors.background.copy(alpha = 0.22f)).statusBarsPadding()) {
                if (picker != null) {
                    PickerTopBar(
                        picker = picker,
                        searchesContent = uiState.contentSearchAvailable && uiState.searchMode == SearchMode.CONTENT,
                        album = uiState.selectedAlbum,
                        selected = uiState.selection.size,
                        section = uiState.section,
                        isSearching = uiState.isSearching,
                        query = uiState.query,
                        onQueryChange = onQueryChange,
                        onOpenSearch = onOpenSearch,
                        onCloseSearch = onCloseSearch,
                        onOpenDatePicker = { datePicker = true },
                        onSectionChange = onSectionChange,
                        onCloseAlbum = onCloseAlbum,
                        onClearSelection = onClearSelection,
                    )
                } else if (selecting) {
                    SelectionTopBar(count = uiState.selection.size, onClear = onClearSelection)
                } else if (inAlbum) {
                    AlbumTopBar(album = uiState.selectedAlbum, onBack = onCloseAlbum, editing = albumEditing)
                } else {
                    LibraryTopBar(
                        searchesAlbums = uiState.section == LibrarySection.ALBUMS,
                        searchesPeople = uiState.showingPeople && uiState.section == LibrarySection.TIMELINE,
                        searchesContent = uiState.contentSearchAvailable && uiState.searchMode == SearchMode.CONTENT,
                        isSearching = uiState.isSearching,
                        query = uiState.query,
                        onQueryChange = onQueryChange,
                        onOpenSearch = onOpenSearch,
                        onCloseSearch = onCloseSearch,
                        onOpenDatePicker = { datePicker = true },
                        onOpenMap = onOpenMap?.takeIf { uiState.hasMap },
                    )
                }
                // Searching a server: by what is in the photo, or by the file's name. The album list
                // searches album names, and has neither.
                val searchesPhotos = uiState.isSearching && uiState.contentSearchAvailable &&
                    !((uiState.section == LibrarySection.ALBUMS || uiState.showingPeople) && !inAlbum)
                if (searchesPhotos && !selecting) {
                    ImagoChipRow(
                        options = SearchMode.entries,
                        selected = uiState.searchMode,
                        label = {
                            stringResource(if (it == SearchMode.CONTENT) Res.string.library_search_content else Res.string.library_search_file_name)
                        },
                        onSelect = onSearchModeChange,
                        modifier = Modifier.padding(bottom = ImagoSpacing.Sm),
                    )
                    if (uiState.searchMode == SearchMode.CONTENT && uiState.hasPeople) {
                        SearchPeople(
                            chosen = uiState.searchPeople,
                            suggestions = remember(uiState.people, uiState.query, uiState.searchPeople) {
                                personSuggestions(uiState.people, uiState.query, uiState.searchPeople)
                            },
                            onAdd = onAddSearchPerson,
                            onRemove = onRemoveSearchPerson,
                        )
                    }
                }
                // The chips slice the timeline, and an album the same way. The album list has nothing
                // to act on, and neither has an album that is not a list of photos of its own — a
                // place, the archive; in the middle of a selection neither, because switching the
                // slice is what undoes it.
                val album = uiState.selectedAlbum
                val albumTakesChips = album != null && album.placeAssetIds == null && !album.isArchive
                if ((!selecting || picker != null) && (albumTakesChips || (!inAlbum && uiState.section == LibrarySection.TIMELINE))) {
                    val chips = TimelineChip.entries.filter {
                        (it != TimelineChip.PEOPLE || (uiState.hasPeople && !inAlbum)) &&
                            (it != TimelineChip.TYPE || !uiState.showingPeople || inAlbum)
                    }
                    val chipSelected = if (uiState.showingPeople && !inAlbum) TimelineChip.PEOPLE else TimelineChip.of(filter)
                    // The Type chip opens the row of types under it. It stays open while one is chosen, so that
                    // the chip's own label is not the only thing saying why the grid is short.
                    var typesOpen by rememberSaveable { mutableStateOf(false) }
                    val typesShown = typesOpen || mediaType != MediaTypeFilter.ANY
                    ImagoChipRow(
                        options = chips,
                        selected = chipSelected,
                        isActive = { if (it == TimelineChip.TYPE) mediaType != MediaTypeFilter.ANY else it == chipSelected },
                        label = { if (it == TimelineChip.TYPE) typeChipLabel(mediaType) else it.label() },
                        icon = { if (it == TimelineChip.PEOPLE) Icons.Outlined.Person else null },
                        onSelect = { chip ->
                            when {
                                chip == TimelineChip.TYPE -> {
                                    // Closing it with a type chosen takes the type off: a hidden filter is the worst kind.
                                    if (typesShown && mediaType != MediaTypeFilter.ANY) onMediaTypeChange(MediaTypeFilter.ANY)
                                    typesOpen = !typesShown
                                }
                                chip.filter != null -> onFilterChange(chip.filter)
                                else -> onShowPeople()
                            }
                        },
                        modifier = Modifier.padding(bottom = if (typesShown) ImagoSpacing.Sm else ImagoSpacing.Md),
                    )
                    if (typesShown) {
                        ImagoChipRow(
                            options = MediaTypeFilter.entries.filter { it != MediaTypeFilter.ANY },
                            selected = mediaType,
                            label = { it.label() },
                            // Choosing the lit one again lets go of it, so that "all types" needs no chip of its own.
                            onSelect = { onMediaTypeChange(if (it == mediaType) MediaTypeFilter.ANY else it) },
                            modifier = Modifier.padding(bottom = ImagoSpacing.Md),
                        )
                    }
                }
                uiState.selectedMonth?.takeIf { !inAlbum && !selecting }?.let { month ->
                    SelectedMonthChip(month = month, onClear = { onSelectMonth(null) })
                }
                if (catalogSync.syncing) {
                    CatalogSyncBar(catalogSync)
                } else if (inAlbum && assets.itemCount > 0 && assets.loadState.mediator?.refresh is LoadState.Loading) {
                    // The album shows what the catalogue had while the server is asked: this says the
                    // grid may still change. Empty, the grid's own spinner already says it.
                    CatalogSyncBar(CatalogSyncState(syncing = true), label = stringResource(Res.string.library_refreshing_album))
                }
            }
        },
        bottomBar = {
            // With photos chosen, the bar stops navigating and becomes what is done with them — also
            // inside an album, which is where the normal bar does not appear.
            if (picker != null) {
                // Choosing a single one is decided on the tap: a bar saying "confirm" would be a
                // second tap confirming what the first had left no doubt about.
                if (picker.multiple) {
                    PickerConfirmBar(
                        label = picker.confirmLabel,
                        count = uiState.selection.size,
                        onConfirm = { picker.onConfirm(uiState.selection.values.toList()) },
                    )
                }
            } else if (selecting || uiState.selectionWork != null) {
                selectionBar(uiState.selection.values.toList(), uiState.selectionWork)
            } else if (!inAlbum) {
                LibraryNavBar(
                    selected = when (uiState.section) {
                        LibrarySection.TIMELINE -> LibraryNavDestination.TIMELINE
                        LibrarySection.ALBUMS -> LibraryNavDestination.ALBUMS
                    },
                    onSelect = { destination ->
                        when (destination) {
                            LibraryNavDestination.TIMELINE -> onSectionChange(LibrarySection.TIMELINE)
                            LibraryNavDestination.ALBUMS -> onSectionChange(LibrarySection.ALBUMS)
                            LibraryNavDestination.RECIPES -> onOpenRecipes()
                            LibraryNavDestination.COMPOSER -> onOpenComposer()
                        }
                    },
                    onOpenSettings = onOpenSettings,
                    onRefresh = onRefresh,
                    onOpenTrash = onOpenTrash,
                    onOpenImport = onOpenImport,
                    onOpenArchive = onOpenArchive?.takeIf { uiState.canArchive },
                )
            }
        },
    ) { padding ->
        val isRefreshing = assets.loadState.refresh is LoadState.Loading && assets.itemCount > 0 ||
            uiState.isLoadingNavigation && uiState.albums.isNotEmpty()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (uiState.section == LibrarySection.ALBUMS && uiState.selectedAlbum == null) {
                AlbumBrowser(
                    state = uiState,
                    onOpenAlbum = onOpenAlbum,
                    onHideFromGrid = onHideAlbumsFromGrid,
                    onRevealHidden = onRevealHiddenAlbums,
                    onRetry = onRefresh,
                    editing = albumEditing,
                )
            } else if (uiState.showingPeople && uiState.selectedAlbum == null) {
                PeopleBrowser(state = uiState, onOpenPerson = onOpenPerson, onRetry = onRefresh)
            } else {
                PhotoBrowser(
                    selectedAssetId = selectedAssetId,
                    picker = picker,
                    selection = uiState.selection.keys,
                    selectionVisible = selectionVisible,
                    selecting = selecting,
                    onToggleSelection = onToggleSelection,
                    assets = assets,
                    filter = filter,
                    query = uiState.query,
                    gridState = gridState,
                    // While the catalogue is filling up, the map speaks of a library larger than the
                    // grid: the ruler would keep pointing at years that are not there yet.
                    timeline = if (catalogSync.syncing) LibraryTimeline(emptyList()) else timeline,
                    onOpenAsset = onOpenAsset,
                    onToggleFavorite = onToggleFavorite,
                    // Over the whole timeline only: inside a slice, an album or a picker they say nothing.
                    memories = uiState.memories.takeIf {
                        picker == null && describesTheGrid && uiState.selectedMonth == null && uiState.section == LibrarySection.TIMELINE
                    }.orEmpty(),
                    onOpenMemory = onOpenMemory,
                )
            }
        }
    }
    if (datePicker) {
        JumpToDateDialog(
            onDismiss = { datePicker = false },
            onSelect = {
                datePicker = false
                onJumpToDate(it)
            },
        )
    }
}

/**
 * Choosing a date and jumping to it.
 *
 * Any past date will do, and that is the point. Before, only dates within the range the local
 * catalogue already covered could be chosen, which turned the tool inside out: jumping to a date was
 * only possible once one had already scrolled there, and in that case there was no need to jump. The
 * jump chooses the month, the month is a slice Immich knows how to make, and the mediator fetches it
 * from the server even if it was never cached.
 *
 * The future stays out: there are no photos there to jump to.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JumpToDateDialog(
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = remember(today) {
            today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        },
        yearRange = FIRST_PHOTOGRAPH_YEAR..today.year,
        selectableDates = remember(today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)

                override fun isSelectableYear(year: Int) = year <= today.year
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let {
                        // O DatePicker devolve meia-noite UTC; ler noutro fuso deslocava o dia.
                        onSelect(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
            ) { Text(stringResource(Res.string.library_jump)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.library_cancel)) } },
    ) {
        DatePicker(state = state, title = { Text(stringResource(Res.string.library_jump_to_date), Modifier.padding(ImagoSpacing.Xxl)) })
    }
}

@Composable
private fun LibraryFilter.label() = when (this) {
    LibraryFilter.ALL -> stringResource(Res.string.library_filter_all)
    LibraryFilter.RECENT -> stringResource(Res.string.library_filter_recent)
    LibraryFilter.FAVORITES -> stringResource(Res.string.library_filter_favorites)
    LibraryFilter.EDITED -> stringResource(Res.string.library_filter_edited)
}

/** The chips over the timeline: its slices, and then the people in it, where the library knows them. */
internal enum class TimelineChip(val filter: LibraryFilter?) {
    ALL(LibraryFilter.ALL), RECENT(LibraryFilter.RECENT), FAVORITES(LibraryFilter.FAVORITES), EDITED(LibraryFilter.EDITED), TYPE(null), PEOPLE(null);

    companion object {
        fun of(filter: LibraryFilter) = entries.first { it.filter == filter }
    }
}

@Composable
private fun TimelineChip.label() = when (this) {
    TimelineChip.TYPE -> stringResource(Res.string.library_filter_type)
    TimelineChip.PEOPLE -> stringResource(Res.string.library_people)
    else -> filter!!.label()
}

@Composable
private fun MediaTypeFilter.label() = when (this) {
    MediaTypeFilter.ANY -> stringResource(Res.string.library_filter_type)
    MediaTypeFilter.PHOTO -> stringResource(Res.string.library_type_photo)
    MediaTypeFilter.VIDEO -> stringResource(Res.string.library_type_video)
    MediaTypeFilter.RAW -> stringResource(Res.string.library_type_raw)
}

/** "Type", or "Type: Video" once one is chosen. */
@Composable
private fun typeChipLabel(mediaType: MediaTypeFilter) =
    if (mediaType == MediaTypeFilter.ANY) stringResource(Res.string.library_filter_type)
    else stringResource(Res.string.library_filter_type_chosen, mediaType.label())

/**
 * The library bar: wordmark, search and menu.
 *
 * The wordmark comes from the official file and not from a `Text` with letter spacing — the brand
 * guidelines forbid composing the wordmark with live text.
 */
@Composable
private fun LibraryTopBar(
    /** In the album list the search is by album name, and there is no date to jump to. */
    searchesAlbums: Boolean,
    /** Among the faces, by the person's name. */
    searchesPeople: Boolean,
    searchesContent: Boolean,
    isSearching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenDatePicker: () -> Unit,
    /** Null where the library cannot put its photos on a map. */
    onOpenMap: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = ImagoSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSearching) {
            LibrarySearchField(
                query = query,
                onQueryChange = onQueryChange,
                onOpenDatePicker = onOpenDatePicker.takeUnless { searchesAlbums || searchesPeople },
                onCloseSearch = onCloseSearch,
                searchesAlbums = searchesAlbums,
                searchesPeople = searchesPeople,
                searchesContent = searchesContent,
            )
        } else {
            ImagoBrandMark(ImagoBrand.Wordmark, contentDescription = "IMAGO", modifier = Modifier.height(17.dp))
            eu.studio742.imago.core.designsystem.SyncIndicator(Modifier.padding(start = ImagoSpacing.Sm))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSearch) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = stringResource(Res.string.library_search),
                    tint = ImagoUi.colors.text,
                )
            }
            // Next to the magnifier, and not inside the menu: searching by name and jumping to a date
            // are the same intention — reaching a specific photo — and the second was hidden behind
            // two taps while the first was in plain view.
            IconButton(onClick = onOpenDatePicker) {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = stringResource(Res.string.library_jump_to_date),
                    tint = ImagoUi.colors.text,
                )
            }
            // Beside the calendar: the other way of reaching a photo, by where instead of when.
            onOpenMap?.let {
                IconButton(onClick = it) {
                    Icon(Icons.Outlined.Map, contentDescription = stringResource(Res.string.library_map), tint = ImagoUi.colors.text)
                }
            }
            LibrarySourceButton()
            // Settings, import, trash, archive and refresh are in the bar's «More» below: one menu, not two.
        }
    }
}

/**
 * The bar while photos are being chosen.
 *
 * It takes the place of the library's bar — and the album's — because what was there no longer
 * applies: searching or jumping to a date in the middle of a selection would undo it.
 */
@Composable
private fun SelectionTopBar(count: Int, onClear: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = ImagoSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClear) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = stringResource(Res.string.library_end_selection),
                tint = ImagoUi.colors.text,
            )
        }
        Text(
            text = pluralStringResource(Res.plurals.library_selected, count, count),
            style = MaterialTheme.typography.titleMedium,
            color = ImagoUi.colors.text,
            modifier = Modifier.padding(start = ImagoSpacing.Xs),
        )
    }
}

/**
 * The search box, with the jump to a date next to it.
 *
 * A single definition for the two bars that show it — the library's and the picker's — because
 * searching by name and reaching a date are the same intention in both.
 */
@Composable
private fun RowScope.LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    /** Null where there is no date to reach: the album list. */
    onOpenDatePicker: (() -> Unit)?,
    onCloseSearch: () -> Unit,
    searchesAlbums: Boolean = false,
    searchesPeople: Boolean = false,
    /** A server searching by what is in the photo: the box says so. */
    searchesContent: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
            Text(
                stringResource(
                    when {
                        searchesAlbums -> Res.string.library_album_name
                        searchesPeople -> Res.string.library_person_name
                        searchesContent -> Res.string.library_search_content_hint
                        else -> Res.string.library_file_name
                    },
                ),
                color = ImagoUi.colors.tertiaryText,
            )
        },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            Row {
                if (onOpenDatePicker != null) {
                    IconButton(onClick = onOpenDatePicker) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(Res.string.library_jump_to_date))
                    }
                }
                LibrarySourceButton()
                IconButton(onClick = onCloseSearch) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(Res.string.library_close_search))
                }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = ImagoUi.colors.text,
            unfocusedTextColor = ImagoUi.colors.text,
            cursorColor = ImagoUi.colors.emphasis,
            focusedLeadingIconColor = ImagoUi.colors.secondaryText,
            unfocusedLeadingIconColor = ImagoUi.colors.secondaryText,
            focusedTrailingIconColor = ImagoUi.colors.secondaryText,
            unfocusedTrailingIconColor = ImagoUi.colors.secondaryText,
        ),
        modifier = Modifier.weight(1f).focusRequester(focusRequester),
    )
}

/**
 * The library's bar when it is serving as a picker.
 *
 * It says where what is chosen will go and how many are already in, and keeps the three ways of
 * searching the library has: the magnifier, the calendar and the albums. The "more" menu stays out —
 * refreshing the library or disconnecting the server are not things to do in the middle of a
 * selection.
 */
@Composable
private fun PickerTopBar(
    picker: PickerMode,
    searchesContent: Boolean,
    album: AlbumUiModel?,
    selected: Int,
    section: LibrarySection,
    isSearching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onSectionChange: (LibrarySection) -> Unit,
    onCloseAlbum: () -> Unit,
    onClearSelection: () -> Unit,
) {
    val inAlbum = album != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = ImagoSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The arrow undoes one layer at a time — first the album, and only then the picker — so that
        // entering an album by mistake does not cost the selection already made.
        IconButton(onClick = if (inAlbum) onCloseAlbum else picker.onCancel) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = if (inAlbum) stringResource(Res.string.library_back_to_albums) else stringResource(Res.string.library_cancel),
                tint = ImagoUi.colors.text,
            )
        }
        if (isSearching) {
            val searchesAlbums = section == LibrarySection.ALBUMS && !inAlbum
            LibrarySearchField(
                query = query,
                onQueryChange = onQueryChange,
                onOpenDatePicker = onOpenDatePicker.takeUnless { searchesAlbums },
                onCloseSearch = onCloseSearch,
                searchesAlbums = searchesAlbums,
                searchesContent = searchesContent && !searchesAlbums,
            )
            return@Row
        }
        Column(Modifier.weight(1f).padding(start = ImagoSpacing.Xs)) {
            Text(
                text = album?.name ?: picker.title,
                style = MaterialTheme.typography.titleMedium,
                color = ImagoUi.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val caption = when {
                selected > 0 -> pluralStringResource(Res.plurals.library_selected, selected, selected)
                else -> picker.subtitle
            }
            caption?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = ImagoUi.colors.tertiaryText,
                )
            }
        }
        if (selected > 0) {
            IconButton(onClick = onClearSelection) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(Res.string.library_clear_selection),
                    tint = ImagoUi.colors.text,
                )
            }
        }
        IconButton(onClick = onOpenSearch) {
            Icon(Icons.Outlined.Search, contentDescription = stringResource(Res.string.library_search), tint = ImagoUi.colors.text)
        }
        IconButton(onClick = onOpenDatePicker) {
            Icon(
                Icons.Outlined.CalendarMonth,
                contentDescription = stringResource(Res.string.library_jump_to_date),
                tint = ImagoUi.colors.text,
            )
        }
        LibrarySourceButton()
        // Without the bottom bar navigating, the albums needed a door: this is the button the
        // library's bar does not have because there they are a navigation destination.
        if (!inAlbum) {
            val onAlbums = section == LibrarySection.ALBUMS
            IconButton(
                onClick = {
                    onSectionChange(if (onAlbums) LibrarySection.TIMELINE else LibrarySection.ALBUMS)
                },
            ) {
                Icon(
                    if (onAlbums) Icons.Filled.Photo else Icons.Outlined.Collections,
                    contentDescription = if (onAlbums) stringResource(Res.string.library_show_timeline) else stringResource(Res.string.library_show_albums),
                    tint = if (onAlbums) ImagoUi.colors.emphasis else ImagoUi.colors.text,
                )
            }
        }
    }
}

/**
 * The button that closes the selection.
 *
 * It stays disabled while nothing is chosen, instead of disappearing: a bar that appears and goes as
 * tiles are tapped makes the grid jump in height on every tap.
 */
@Composable
private fun PickerConfirmBar(label: String, count: Int, onConfirm: () -> Unit) {
    ImagoNavBarSurface {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ImagoSizes.TouchTarget + ImagoSpacing.Xl)
                .padding(horizontal = ImagoSpacing.Lg),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val enabled = count > 0
            val tint = if (enabled) ImagoUi.colors.emphasis else ImagoUi.colors.disabledText
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(ImagoRadii.Pill))
                    .clickable(enabled = enabled, role = Role.Button, onClick = onConfirm)
                    .sizeIn(minHeight = ImagoSizes.TouchTarget)
                    .padding(horizontal = ImagoSpacing.Xl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(ImagoSizes.IconDefault),
                )
                Text(
                    text = if (enabled) "$label ($count)" else label,
                    style = MaterialTheme.typography.titleSmall,
                    color = tint,
                    modifier = Modifier.padding(start = ImagoSpacing.Sm),
                )
            }
        }
    }
}

@Composable
private fun AlbumTopBar(album: AlbumUiModel?, onBack: () -> Unit, editing: AlbumEditing?) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = ImagoSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(
                    when {
                        album?.isArchive == true -> Res.string.library_archive_close
                        album?.isPerson == true -> Res.string.library_back_to_people
                        album?.placeAssetIds != null -> Res.string.library_back_to_map
                        else -> Res.string.library_back_to_albums
                    },
                ),
                tint = ImagoUi.colors.text,
            )
        }
        Column(Modifier.weight(1f).padding(start = ImagoSpacing.Xs)) {
            Text(
                text = album?.name?.takeUnless { it.isBlank() && (album.isPerson || album.placeAssetIds != null || album.isArchive) }
                    ?: stringResource(
                        when {
                            album?.isArchive == true -> Res.string.library_archive
                            album?.placeAssetIds != null -> Res.string.library_map_place
                            else -> Res.string.library_person_unnamed
                        },
                    ),
                style = MaterialTheme.typography.titleMedium,
                color = ImagoUi.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            album?.takeUnless { it.isPerson || it.isArchive }?.let {
                Text(
                    text = pluralStringResource(Res.plurals.library_items, it.assetCount.toInt(), it.assetCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = ImagoUi.colors.tertiaryText,
                )
            }
        }
        if (album != null && editing != null && album.canEditContent) {
            IconButton(onClick = { editing.onAddPhotos(album) }) {
                Icon(Icons.Outlined.AddPhotoAlternate, stringResource(Res.string.library_album_add_photos), tint = ImagoUi.colors.text)
            }
        }
        if (album != null && editing != null && album.isOwned) {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, stringResource(Res.string.library_album_more), tint = ImagoUi.colors.text)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.library_album_rename)) },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = { menu = false; renaming = true },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.library_album_delete)) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                        onClick = { menu = false; deleting = true },
                    )
                }
            }
        }
    }
    if (renaming && album != null && editing != null) {
        AlbumNameDialog(
            title = stringResource(Res.string.library_album_rename),
            initial = album.name,
            confirmLabel = stringResource(Res.string.library_album_save),
            onConfirm = { name, _ -> renaming = false; if (name != album.name) editing.onRename(name) },
            onDismiss = { renaming = false },
        )
    }
    if (deleting && album != null && editing != null) {
        AlbumDeleteDialog(album, onConfirm = { deleting = false; editing.onDelete() }, onDismiss = { deleting = false })
    }
}

/** The active month, when there is one: without this the filter becomes invisible once the dialog closes. */
@Composable
private fun SelectedMonthChip(month: String, onClear: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = ImagoSpacing.Lg, bottom = ImagoSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(ImagoRadii.Pill))
                .background(ImagoUi.colors.choiceSurface)
                .clickable(onClick = onClear)
                .padding(start = ImagoSpacing.Lg, end = ImagoSpacing.Md, top = ImagoSpacing.Sm, bottom = ImagoSpacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatMonth(month),
                style = MaterialTheme.typography.titleSmall,
                color = ImagoUi.colors.secondaryText,
            )
            Icon(
                Icons.Outlined.Close,
                contentDescription = stringResource(Res.string.library_clear_date_filter),
                tint = ImagoUi.colors.tertiaryText,
                modifier = Modifier.padding(start = ImagoSpacing.Xs).size(ImagoSizes.IconSmall),
            )
        }
    }
}

@Composable
private fun PhotoBrowser(
    selectedAssetId: String?,
    picker: PickerMode?,
    selection: Set<String>,
    selectionVisible: Boolean,
    selecting: Boolean,
    onToggleSelection: (AssetUiModel) -> Unit,
    assets: LazyPagingItems<AssetUiModel>,
    filter: LibraryFilter,
    query: String,
    gridState: LazyStaggeredGridState,
    timeline: LibraryTimeline,
    onOpenAsset: (AssetUiModel, List<AssetUiModel>) -> Unit,
    onToggleFavorite: (AssetUiModel) -> Unit,
    memories: List<MemoryUiModel> = emptyList(),
    onOpenMemory: (MemoryUiModel) -> Unit = {},
) {
    when {
        assets.loadState.refresh is LoadState.Loading && assets.itemCount == 0 -> LoadingState()
        assets.loadState.refresh is LoadState.Error && assets.itemCount == 0 -> {
            val message = (assets.loadState.refresh as LoadState.Error).error.toUiText(Res.string.library_load_failed).resolve()
            ErrorState(message = message, onRetry = assets::retry)
        }
        assets.itemCount == 0 && assets.loadState.refresh is LoadState.NotLoading ->
            EmptyState(filter = filter, query = query)
        else -> Column(Modifier.fillMaxSize()) {
            (assets.loadState.refresh as? LoadState.Error)?.let { failure ->
                LoadErrorBanner(failure.error.toUiText(Res.string.library_load_failed), assets::retry)
            }
            // Above the grid and not in it: the grid's indices are the photos', which the fast scroll,
            // the jump to a date and the way back to a photo count on. It folds away once the grid
            // leaves the top, and comes back with it.
            val atTop by remember(gridState) {
                derivedStateOf { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = memories.isNotEmpty() && atTop,
                enter = androidx.compose.animation.expandVertically(),
                exit = androidx.compose.animation.shrinkVertically(),
            ) {
                OnThisDayStrip(memories, onOpenMemory)
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
            AssetGrid(
                assets = assets,
                gridState = gridState,
                selectedAssetId = selectedAssetId,
                picker = picker,
                selection = selection,
                selectionVisible = selectionVisible,
                selecting = selecting,
                onToggleSelection = onToggleSelection,
                onOpenAsset = onOpenAsset,
                onToggleFavorite = onToggleFavorite,
            )
            LibraryFastScroll(
                assets = assets,
                gridState = gridState,
                timeline = timeline,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
            }
        }
    }
}

/**
 * Brings the grid to show this tile in the middle of the screen.
 *
 * If it is already fully in view, it does nothing: with the detail beside it the open photo is
 * usually visible, and re-centring it would be a jump nobody asked for.
 *
 * There are two scrolls because the first is what reveals the measurement: `scrollToItem` puts the
 * tile at the top of the viewport, and only after it is placed is its height known to bring it down
 * to the middle — in a staggered grid every tile has its own.
 */
private suspend fun LazyStaggeredGridState.centreOn(index: Int) {
    val info = layoutInfo
    val alreadyVisible = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (alreadyVisible != null &&
        alreadyVisible.offset.y >= info.viewportStartOffset &&
        alreadyVisible.offset.y + alreadyVisible.size.height <= info.viewportEndOffset
    ) {
        return
    }
    scrollToItem(index)
    val placed = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val viewport = layoutInfo.viewportSize.height -
        layoutInfo.beforeContentPadding - layoutInfo.afterContentPadding
    val centre = ((viewport - placed.size.height) / 2).coerceAtLeast(0)
    scrollBy((placed.offset.y - layoutInfo.viewportStartOffset - centre).toFloat())
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AssetGrid(
    assets: LazyPagingItems<AssetUiModel>,
    gridState: LazyStaggeredGridState,
    selectedAssetId: String?,
    picker: PickerMode?,
    selection: Set<String>,
    selectionVisible: Boolean,
    selecting: Boolean,
    onToggleSelection: (AssetUiModel) -> Unit,
    onOpenAsset: (AssetUiModel, List<AssetUiModel>) -> Unit,
    onToggleFavorite: (AssetUiModel) -> Unit,
) {
    LazyVerticalStaggeredGrid(
        state = gridState,
        columns = StaggeredGridCells.Fixed(gridColumns()),
        modifier = Modifier.fillMaxSize().padding(horizontal = GRID_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(GRID_GUTTER),
        verticalItemSpacing = GRID_GUTTER,
    ) {
        items(
            count = assets.itemCount,
            key = { index: Int -> assets.peek(index)?.id ?: "placeholder-$index" },
        ) { index: Int ->
            val asset = assets[index]
            if (asset == null) {
                // The catalogue knows this photo exists before its page leaves Room. The empty tile
                // holds its place during that instant; without it, the grid shrank and grew again on
                // every fast scroll.
                PlaceholderTile()
            } else {
                AssetTile(
                    asset = asset,
                    selected = asset.id == selectedAssetId,
                    checked = asset.id in selection,
                    showsSelection = selectionVisible,
                    // A video stays in view where it cannot be chosen — dimmed, and not responding to
                    // taps. Hiding it would make the picker's grid not match the library it came from.
                    enabled = picker == null || (if (asset.isVideo) picker.allowsVideo else picker.allowsPhotos),
                    // In the middle of a selection, tapping is choosing: opening the photo would force
                    // leaving and starting over because of a tap on the wrong thumbnail.
                    onClick = {
                        when {
                            picker?.multiple == false -> picker.onConfirm(listOf(asset))
                            picker != null || selecting -> onToggleSelection(asset)
                            else -> onOpenAsset(asset, assets.itemSnapshotList.items)
                        }
                    },
                    onLongClick = { if (picker?.multiple != false) onToggleSelection(asset) },
                    onToggleFavorite = { onToggleFavorite(asset) },
                )
            }
        }
        // The grid's footer is what says whether there is more library below.
        //
        // Before, only the `Loading` state got through here: when an APPEND failed — the network
        // dropping in the middle of a long scroll is enough — nothing was drawn and the grid looked
        // exactly like a library that had ended. Worse, Paging does not retry a failed APPEND on its
        // own, so scrolling to the end again did not unblock it either: the library stayed stuck at
        // that point until the app was restarted.
        when (val append = assets.loadState.append) {
            is LoadState.Loading -> item(span = StaggeredGridItemSpan.FullLine) { AppendLoading() }
            is LoadState.Error -> item(span = StaggeredGridItemSpan.FullLine) {
                AppendError(message = append.error.toUiText(Res.string.library_load_more_failed).resolve(), onRetry = assets::retry)
            }
            is LoadState.NotLoading -> Unit
        }
    }
}

@Composable
private fun AppendLoading() = Box(
    modifier = Modifier.fillMaxWidth().padding(vertical = ImagoSpacing.Xxl),
    contentAlignment = Alignment.Center,
) {
    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(ImagoSizes.IconLarge))
}

/**
 * The end of the scroll when it was not the end of the library.
 *
 * It says what failed and gives the button that unblocks it — without it, the only way out was
 * reopening the app.
 */
@Composable
private fun AppendError(message: String?, onRetry: () -> Unit) = Column(
    modifier = Modifier.fillMaxWidth().padding(ImagoSpacing.Xl),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
) {
    Text(
        text = message ?: stringResource(Res.string.library_load_more_failed),
        style = MaterialTheme.typography.bodySmall,
        color = ImagoUi.colors.secondaryText,
        textAlign = TextAlign.Center,
    )
    TextButton(onClick = onRetry) { Text(stringResource(Res.string.library_try_again)) }
}

@Composable
private fun AlbumBrowser(
    state: LibraryUiState,
    onOpenAlbum: (AlbumUiModel) -> Unit,
    onHideFromGrid: (Set<String>) -> Unit,
    onRevealHidden: () -> Unit,
    onRetry: () -> Unit,
    /** Null where albums are not created from here: a picker, the unified library. */
    editing: AlbumEditing?,
) {
    val onNewAlbum = editing?.onNewAlbum
    var naming by remember { mutableStateOf(false) }
    val hidden = state.albumsHiddenFromGrid
    val revealed = state.revealingHiddenAlbums
    val shown = remember(state.albums, hidden, state.query, revealed) { albumsInGrid(state.albums, hidden, state.query, revealed) }
    val hiddenCount = remember(state.albums, hidden) { state.albums.count { it.id in hidden } }
    BrowserWithRefreshError(state.navigationError, state.albums.isNotEmpty(), onRetry) {
        when {
            state.isLoadingNavigation && state.albums.isEmpty() -> LoadingState()
            state.navigationError != null && state.albums.isEmpty() -> ErrorState(state.navigationError.resolve(), onRetry)
            state.albums.isEmpty() && onNewAlbum == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.library_no_albums), color = ImagoUi.colors.secondaryText)
            }
            state.query.isNotBlank() && shown.isEmpty() ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.library_no_album_match, state.query.trim()), color = ImagoUi.colors.secondaryText)
                }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                modifier = Modifier.fillMaxSize().padding(horizontal = ImagoSpacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Lg),
            ) {
                // While searching, the tile would answer a question nobody asked.
                if (onNewAlbum != null && state.query.isBlank()) {
                    item(key = "new-album") { NewAlbumTile(onClick = { naming = true }) }
                }
                gridItems(shown, key = AlbumUiModel::id) { album ->
                    val isHidden = album.id in hidden
                    AlbumTile(
                        album,
                        onClick = { onOpenAlbum(album) },
                        gridChoice = if (isHidden) Res.string.library_album_unhide else Res.string.library_album_hide,
                        onGridChoice = { onHideFromGrid(if (isHidden) hidden - album.id else hidden + album.id) },
                    )
                }
                // Last, so the albums keep their places. Once tapped the hidden ones are in the grid like
                // the rest, and the tile has nothing left to show.
                if (state.query.isBlank() && hiddenCount > 0 && !revealed) {
                    item(key = "show-all-albums") { ShowAllAlbumsTile(hiddenCount = hiddenCount, onClick = onRevealHidden) }
                }
            }
        }
    }
    if (naming && onNewAlbum != null) {
        val places by produceState(emptyList<AlbumPlace>()) { value = editing.places() }
        AlbumNameDialog(
            title = stringResource(Res.string.library_album_new),
            initial = "",
            confirmLabel = stringResource(Res.string.library_album_choose_photos),
            places = places,
            onConfirm = { name, place -> naming = false; onNewAlbum(name, place) },
            onDismiss = { naming = false },
        )
    }
}

/**
 * The people in a content search: the ones already added, as chips with their face, and under them
 * the ones the word being typed could be, so that "Andreia and Paulo at the beach" is a name, a
 * name and a few words.
 */
@Composable
private fun SearchPeople(
    chosen: List<PersonUiModel>,
    suggestions: List<PersonUiModel>,
    onAdd: (PersonUiModel) -> Unit,
    onRemove: (PersonUiModel) -> Unit,
) {
    if (chosen.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ImagoSpacing.Lg)
                .padding(bottom = ImagoSpacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
        ) {
            chosen.forEach { person ->
                val remove = stringResource(Res.string.library_search_person_remove, person.name)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ImagoUi.colors.elevated)
                        .clickable(role = Role.Button, onClickLabel = remove) { onRemove(person) }
                        .padding(start = ImagoSpacing.Xs, end = ImagoSpacing.Md, top = ImagoSpacing.Xs, bottom = ImagoSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PersonFace(person, Modifier.size(28.dp))
                    Text(
                        person.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = ImagoUi.colors.text,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = ImagoSpacing.Sm),
                    )
                    Icon(Icons.Outlined.Close, contentDescription = null, tint = ImagoUi.colors.secondaryText, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
    suggestions.forEach { person ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = person.name) { onAdd(person) }
                .padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PersonFace(person, Modifier.size(40.dp))
            Text(
                person.name,
                style = MaterialTheme.typography.bodyLarge,
                color = ImagoUi.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = ImagoSpacing.Md),
            )
        }
    }
}

@Composable
private fun PersonFace(person: PersonUiModel, modifier: Modifier = Modifier) {
    AsyncImage(
        model = ImageRequest.Builder(LocalPlatformContext.current).data(person.thumbnailUrl).libraryAuth(person.apiKey).crossfade(true).build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(CircleShape).background(ImagoUi.colors.elevated),
    )
}

/**
 * The faces the server recognises, the named ones first, as in its own app. The search box narrows
 * them by name.
 */
@Composable
private fun PeopleBrowser(state: LibraryUiState, onOpenPerson: (PersonUiModel) -> Unit, onRetry: () -> Unit) {
    val shown = remember(state.people, state.query) { peopleMatching(state.people, state.query) }
    BrowserWithRefreshError(state.peopleError, state.people.isNotEmpty(), onRetry) {
        when {
            state.isLoadingPeople && state.people.isEmpty() -> LoadingState()
            state.peopleError != null && state.people.isEmpty() -> ErrorState(state.peopleError.resolve(), onRetry)
            state.people.isEmpty() -> Box(Modifier.fillMaxSize().padding(ImagoSpacing.Xxxl), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.library_people_none), color = ImagoUi.colors.secondaryText)
            }
            shown.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.library_no_person_match, state.query.trim()), color = ImagoUi.colors.secondaryText)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                modifier = Modifier.fillMaxSize().padding(horizontal = ImagoSpacing.Md),
                horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(ImagoSpacing.Lg),
            ) {
                gridItems(shown, key = PersonUiModel::id) { person -> PersonTile(person, onClick = { onOpenPerson(person) }) }
            }
        }
    }
}

@Composable
private fun PersonTile(person: PersonUiModel, onClick: () -> Unit) {
    val context = LocalPlatformContext.current
    val name = person.name.ifBlank { stringResource(Res.string.library_person_unnamed) }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .clickable(role = Role.Button, onClickLabel = name, onClick = onClick)
            .padding(vertical = ImagoSpacing.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(person.thumbnailUrl).libraryAuth(person.apiKey).crossfade(true).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(ImagoUi.colors.elevated),
        )
        // A face without a name has no line under it, as in Immich: the tile still says it to a screen reader.
        Text(
            person.name,
            style = MaterialTheme.typography.bodySmall,
            color = ImagoUi.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = ImagoSpacing.Xs),
        )
    }
}

/** The first tile of the albums: same shape as an album, so it reads as "one more here". */
@Composable
private fun NewAlbumTile(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(bottom = ImagoSpacing.Sm),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.18f)
                .clip(RoundedCornerShape(ImagoRadii.Small))
                .border(1.dp, ImagoUi.colors.subtleBorder, RoundedCornerShape(ImagoRadii.Small)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = ImagoUi.colors.emphasis, modifier = Modifier.size(ImagoSizes.IconDefault))
        }
        Text(
            text = stringResource(Res.string.library_album_new),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            modifier = Modifier.padding(top = ImagoSpacing.Sm),
        )
    }
}

/** The last tile of the albums, shaped like the first: it brings the hidden ones into the grid for now. */
@Composable
private fun ShowAllAlbumsTile(hiddenCount: Int, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(bottom = ImagoSpacing.Sm),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.18f)
                .clip(RoundedCornerShape(ImagoRadii.Small))
                .border(1.dp, ImagoUi.colors.subtleBorder, RoundedCornerShape(ImagoRadii.Small)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = ImagoUi.colors.emphasis, modifier = Modifier.size(ImagoSizes.IconDefault))
        }
        Text(
            text = stringResource(Res.string.library_all_albums_show_all),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            modifier = Modifier.padding(top = ImagoSpacing.Sm),
        )
        Text(
            text = pluralStringResource(Res.plurals.library_albums_hidden, hiddenCount, hiddenCount),
            style = MaterialTheme.typography.bodySmall,
            color = ImagoUi.colors.tertiaryText,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumTile(
    album: AlbumUiModel,
    onClick: () -> Unit,
    /** What the long press offers: hiding the album from the grid, or showing it again. */
    gridChoice: org.jetbrains.compose.resources.StringResource,
    onGridChoice: () -> Unit,
) {
    val context = LocalPlatformContext.current
    var menu by remember { mutableStateOf(false) }
    val choiceLabel = stringResource(gridChoice)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .combinedClickable(onClick = onClick, onLongClick = { menu = true }, onLongClickLabel = choiceLabel)
            .padding(bottom = ImagoSpacing.Sm),
    ) {
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(choiceLabel) },
                onClick = {
                    menu = false
                    onGridChoice()
                },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.18f)
                .clip(RoundedCornerShape(ImagoRadii.Small))
                .background(ImagoUi.colors.elevated),
            contentAlignment = Alignment.Center,
        ) {
            if (album.thumbnailUrl != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(album.thumbnailUrl)
                        .libraryAuth(album.apiKey)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(Res.string.library_open_album, album.name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Outlined.Collections, contentDescription = null, tint = ImagoUi.colors.tertiaryText)
            }
            if (album.shared) {
                PhotoOverlayIcon(
                    size = ImagoSizes.IconSmall,
                    modifier = Modifier.align(Alignment.TopEnd).padding(ImagoSpacing.Sm),
                ) {
                    Icon(
                        Icons.Outlined.Group,
                        contentDescription = stringResource(Res.string.library_shared_album),
                        tint = ImagoUi.colors.onImage,
                    )
                }
            }
        }
        Text(
            text = album.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = ImagoSpacing.Sm),
        )
        Text(
            text = pluralStringResource(Res.plurals.library_items, album.assetCount.toInt(), album.assetCount),
            style = MaterialTheme.typography.bodySmall,
            color = ImagoUi.colors.tertiaryText,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AssetTile(
    asset: AssetUiModel,
    selected: Boolean,
    checked: Boolean,
    /** Whether the tile shows the selection mark — and therefore hides the heart. */
    showsSelection: Boolean,
    /** False where the selection does not accept this media: it stays in view, dimmed and mute. */
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val haptics = LocalHapticFeedback.current
    // The recipe may rotate or crop: the box has to reserve the shape of the result, or the tile
    // opens with the original's shape and the edited thumbnail comes in cut off.
    val editedRatio = asset.recipe?.editedAspectRatio(asset.width ?: 0L, asset.height ?: 0L)
    val sourceRatio = if (asset.width != null && asset.height != null && asset.height > 0L) {
        asset.width.toFloat() / asset.height.toFloat()
    } else {
        1f
    }
    val aspectRatio = (editedRatio ?: sourceRatio).coerceIn(0.72f, 1.35f)
    // Semantics blocks are not composition: the texts are read here, before them.
    val selectedDescription = stringResource(Res.string.library_asset_selected, asset.fileName)
    val selectDescription = stringResource(Res.string.library_select_asset, asset.fileName)
    val openDescription = stringResource(Res.string.library_asset_open, asset.fileName)
    val favoriteDescription = stringResource(if (asset.isFavorite) Res.string.library_unfavorite else Res.string.library_favorite)
    val editDescription = stringResource(if (asset.hasLocalRecipe) Res.string.library_has_local_edit else Res.string.library_edited_in_immich)
    // A mouse or a trackpad — a tablet's keyboard cover has one — knows where it is before clicking,
    // and the tile responds to that. On a touch-only screen none of this lights up.
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(TILE_RADIUS))
            .background(ImagoUi.colors.elevated)
            // With the detail beside it, the grid stops being just a way in and becomes a list with
            // an active row: without this mark there is no telling which thumbnail is the one open in
            // the pane. The pointer highlight is weaker on purpose — it says "this is where you
            // click", not "this is the one that is open".
            .then(
                when {
                    checked -> Modifier.border(3.dp, ImagoUi.colors.emphasis, RoundedCornerShape(TILE_RADIUS))
                    selected -> Modifier.border(2.dp, ImagoUi.colors.emphasis, RoundedCornerShape(TILE_RADIUS))
                    hovered -> Modifier.border(1.dp, ImagoUi.colors.strongBorder, RoundedCornerShape(TILE_RADIUS))
                    else -> Modifier
                }
            )
            .alpha(if (enabled) 1f else DISABLED_TILE_ALPHA)
            .hoverable(pointer)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = {
                    // The vibration is what separates a long press from a tap that took a while: without
                    // it, the selection opens with nothing saying it was the resting finger that opened it.
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .semantics {
                if (showsSelection) {
                    contentDescription = if (checked) selectedDescription else selectDescription
                } else if (selected) {
                    contentDescription = openDescription
                }
            },
    ) {
        // A RAW from the phone is developed one at a time, and a grid of them would stay blank until
        // each one's turn. The phone already keeps a small look of it: it goes underneath, and the
        // developed photo fades in over it when it is ready.
        // An edited RAW of the server shows its develop when one is kept, and the approximation otherwise:
        // the grid never downloads an original.
        val serverRawEdit = asset.isRaw && asset.apiKey.isNotBlank() && asset.recipe != null
        val kept by LibraryRawEdits.kept.collectAsState()
        if (asset.isRaw && asset.thumbnailUrl.startsWith("content:")) {
            val quickRequest = remember(context, asset.thumbnailUrl) {
                ImageRequest.Builder(context).rawQuickPreview(asset.thumbnailUrl).build()
            }
            AsyncImage(
                model = quickRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(asset.thumbnailUrl)
                .libraryAuth(asset.apiKey)
                .crossfade(true)
                .withRecipe(asset.recipe)
                .apply {
                    when {
                        serverRawEdit -> developedLibraryRaw(asset.id, asset.checksum, kept = kept)
                        asset.isRaw -> developedRawTile()
                    }
                }
                .build(),
            // The tile's description becomes the selection's while it lasts; two in a row would make
            // the screen reader say "open" for a thumbnail that no longer opens anything.
            contentDescription = when {
                showsSelection -> null
                asset.isVideo -> stringResource(Res.string.library_play_asset, asset.fileName)
                else -> stringResource(Res.string.library_open_asset, asset.fileName)
            },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // The chosen one darkens: the frame alone gets lost against a light photo, and the veil does
        // the same job as the disc behind the check mark.
        if (checked) {
            Box(Modifier.fillMaxSize().background(ImagoUi.colors.imageShade.copy(alpha = 0.38f)))
        }
        if (asset.isVideo || asset.stackCount != null || asset.isRaw || asset.motionUrl != null) {
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(ImagoSpacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Xs),
            ) {
                if (asset.isRaw) RawBadge()
                if (asset.motionUrl != null) MotionBadge()
                asset.stackCount?.let { StackBadge(it) }
                if (asset.isVideo) VideoBadge(durationMs = asset.durationMs)
            }
        }
        // In the unified library: this one is on the server too, or only there.
        if (asset.isOnServer) {
            PhotoOverlayIcon(
                size = ImagoSizes.IconSmall,
                modifier = Modifier.align(Alignment.BottomEnd).padding(ImagoSpacing.Sm),
            ) {
                Icon(Icons.Outlined.CloudQueue, contentDescription = stringResource(Res.string.library_on_server), tint = ImagoUi.colors.onImage)
            }
        }
        if (showsSelection) {
            Icon(
                imageVector = if (checked) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (checked) ImagoUi.colors.emphasis else ImagoUi.colors.onImage,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(ImagoSpacing.Sm)
                    .size(ImagoSizes.IconLarge)
                    .shadow(elevation = 4.dp, shape = CircleShape),
            )
        }
        // The heart is on every tile, filled or hollow, and is a target itself: marking a favourite
        // should not require opening the photo. It goes away while photos are being chosen: there the
        // whole tile has a single meaning, and a second target on top of it would only give
        // favourites by mistake.
        if (!showsSelection) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(ImagoSizes.TouchTarget)
                    .clip(CircleShape)
                    .clickable(
                        onClick = onToggleFavorite,
                        role = Role.Checkbox,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = ImagoSizes.TouchTarget / 2),
                    )
                    .semantics {
                        contentDescription = favoriteDescription
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (asset.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = ImagoUi.colors.onImage,
                    // The shadow does the same job as PhotoOverlayIcon's dark disc without covering the
                    // photo: the icon appears on every tile, not only on favourites.
                    modifier = Modifier.size(ImagoSizes.IconLarge).shadow(elevation = 4.dp, shape = CircleShape),
                )
            }
        }
        // Videos do not go through the editor, so they never have the dot: what it promises is an
        // edit that can be opened.
        if (!asset.isVideo && (asset.isEdited || asset.hasLocalRecipe)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(ImagoSpacing.Md)
                    .size(EDIT_DOT_SIZE)
                    .clip(CircleShape)
                    .background(ImagoUi.colors.accent)
                    .border(1.dp, ImagoUi.colors.imageShade.copy(alpha = 0.35f), CircleShape)
                    .semantics {
                        contentDescription = editDescription
                    },
            )
        }
    }
}

@Composable
private fun PlaceholderTile() {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(TILE_RADIUS))
            .background(ImagoUi.colors.elevated),
    )
}

/**
 * The notice that the timeline is still arriving.
 *
 * It counts months because that is the unit of the work, and disappears when it ends. It blocks
 * nothing: the library works anyway while it runs, it just does not reach every year yet.
 */
@Composable
private fun CatalogSyncBar(state: CatalogSyncState, label: String? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ImagoSpacing.Lg, vertical = ImagoSpacing.Sm),
    ) {
        Text(
            text = label ?: if (state.total == 0) stringResource(Res.string.library_refreshing) else stringResource(Res.string.library_syncing_timeline, state.done, state.total),
            style = MaterialTheme.typography.labelSmall,
            color = ImagoUi.colors.tertiaryText,
        )
        val barModifier = Modifier
            .fillMaxWidth()
            .padding(top = ImagoSpacing.Xs)
            .height(2.dp)
        // Without a count there is no fraction to show: the bar moves instead of sitting empty.
        if (state.total == 0) {
            LinearProgressIndicator(color = ImagoUi.colors.emphasis, trackColor = ImagoUi.colors.subtleBorder, modifier = barModifier)
        } else {
            LinearProgressIndicator(
                progress = { state.done.toFloat() / state.total },
                color = ImagoUi.colors.emphasis,
                trackColor = ImagoUi.colors.subtleBorder,
                modifier = barModifier,
            )
        }
    }
}

/**
 * The cover of a stack: the photos under it are not in the grid, and this says how many there are.
 * It has the video badge's look because it sits beside it, in the same corner.
 */
/** A camera RAW: developed when opened, so slower than a JPEG, and with what only a RAW has. */
@Composable
private fun RawBadge(modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.library_raw_description)
    Text(
        text = stringResource(Res.string.library_raw),
        style = MaterialTheme.typography.labelSmall,
        color = ImagoUi.colors.onImage,
        modifier = modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .background(ImagoUi.colors.imageShade.copy(alpha = 0.55f))
            .padding(horizontal = ImagoSpacing.Xs, vertical = 2.dp)
            .semantics { contentDescription = description },
    )
}

@Composable
private fun StackBadge(count: Int, modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.library_stack_count, count)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .background(ImagoUi.colors.imageShade.copy(alpha = 0.55f))
            .padding(horizontal = ImagoSpacing.Xs, vertical = 2.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Layers,
            contentDescription = null,
            tint = ImagoUi.colors.onImage,
            modifier = Modifier.size(ImagoSizes.IconSmall),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = ImagoUi.colors.onImage,
            modifier = Modifier.padding(start = 2.dp),
        )
    }
}

/** A photo with a movement — a Live Photo or a Motion Photo — which the detail plays while held. */
@Composable
private fun MotionBadge(modifier: Modifier = Modifier) {
    Icon(
        Icons.Outlined.MotionPhotosOn,
        contentDescription = null,
        tint = ImagoUi.colors.onImage,
        modifier = modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .background(ImagoUi.colors.imageShade.copy(alpha = 0.55f))
            .padding(horizontal = ImagoSpacing.Xs, vertical = 2.dp)
            .size(ImagoSizes.IconSmall),
    )
}

/**
 * What tells a video apart from a photo in the grid.
 *
 * The duration comes with the triangle because it is the information that decides whether it is
 * worth opening; without it the tile only says there is a video, not which.
 */
@Composable
private fun VideoBadge(durationMs: Long?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(ImagoRadii.Small))
            .background(ImagoUi.colors.imageShade.copy(alpha = 0.55f))
            .padding(horizontal = ImagoSpacing.Xs, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = ImagoUi.colors.onImage,
            modifier = Modifier.size(ImagoSizes.IconSmall),
        )
        formatDuration(durationMs)?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = ImagoUi.colors.onImage,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}

/** `1:07`, or `1:02:30` past the hour. Without a known duration none is invented. */
internal fun formatDuration(durationMs: Long?): String? {
    val total = durationMs?.takeIf { it > 0L }?.div(1000) ?: return null
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(Locale.getDefault(), hours, minutes, seconds)
    } else {
        "%d:%02d".format(Locale.getDefault(), minutes, seconds)
    }
}

/**
 * The skeleton has to have the same grid as the result, or the library jumps in layout as soon as
 * the first thumbnails arrive. The proportions alternate so it does not look like a table.
 */
@Composable
private fun LoadingState() {
    val ratios = listOf(1f, 0.82f, 1.15f, 0.94f, 1.28f, 0.78f)
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(gridColumns()),
        modifier = Modifier.fillMaxSize().padding(horizontal = GRID_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(GRID_GUTTER),
        verticalItemSpacing = GRID_GUTTER,
        userScrollEnabled = false,
    ) {
        items(36) { index ->
            Box(
                Modifier
                    .aspectRatio(ratios[index % ratios.size])
                    .clip(RoundedCornerShape(TILE_RADIUS))
                    .background(ImagoUi.colors.elevated),
            )
        }
    }
}

@Composable
private fun BrowserWithRefreshError(error: UiText?, hasContent: Boolean, onRetry: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        if (error != null && hasContent) LoadErrorBanner(error, onRetry)
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
    }
}

@Composable
private fun LoadErrorBanner(message: UiText, onRetry: () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().background(ImagoUi.colors.elevated)
        .semantics { liveRegion = LiveRegionMode.Polite }
        .padding(horizontal = ImagoSpacing.Md, vertical = ImagoSpacing.Sm),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(ImagoSpacing.Sm),
) {
    Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = ImagoUi.colors.secondaryText)
    Text(message.resolve(), modifier = Modifier.weight(1f), color = ImagoUi.colors.text, style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = onRetry) { Text(stringResource(Res.string.library_retry)) }
}

@Composable
private fun ErrorState(message: String?, onRetry: () -> Unit) = Column(
    modifier = Modifier.fillMaxSize().padding(ImagoSpacing.Xxxl),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
) {
    Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = ImagoUi.colors.tertiaryText)
    Text(
        message ?: stringResource(Res.string.library_load_failed),
        color = ImagoUi.colors.secondaryText,
        modifier = Modifier.padding(vertical = ImagoSpacing.Md),
    )
    TextButton(onClick = onRetry) { Text(stringResource(Res.string.library_retry)) }
}

@Composable
private fun EmptyState(filter: LibraryFilter, query: String) = Box(
    Modifier.fillMaxSize().padding(ImagoSpacing.Xxxl),
    contentAlignment = Alignment.Center,
) {
    Text(
        text = when {
            query.isNotBlank() -> stringResource(Res.string.library_no_match, query)
            filter == LibraryFilter.FAVORITES -> stringResource(Res.string.library_no_favorites)
            filter == LibraryFilter.EDITED -> stringResource(Res.string.library_no_edits)
            filter == LibraryFilter.RECENT -> stringResource(Res.string.library_no_recent)
            else -> stringResource(Res.string.library_empty_view)
        },
        color = ImagoUi.colors.secondaryText,
        textAlign = TextAlign.Center,
    )
}

private fun formatMonth(value: String): String = runCatching {
    LocalDate.parse(value).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
}.getOrDefault(value)

/**
 * The selection bar wired to the library: the dialogs it opens, and the platform for sharing and for
 * sending to Immich.
 */
@Composable
private fun LibrarySelectionBar(
    viewModel: LibraryViewModel,
    selection: List<AssetUiModel>,
    work: UiText?,
    onComposeSelection: (List<AssetUiModel>) -> Unit,
) {
    val share = rememberSelectionShare()
    val sendToImmich = rememberSendToImmich()
    var confirmDelete by remember { mutableStateOf(false) }
    // The copies on the other side, when some of the chosen photos are on both: then it asks where.
    var deleteCounterparts by remember { mutableStateOf<Map<String, String>?>(null) }
    var askWhich by remember { mutableStateOf(false) }
    var askShareWhich by remember { mutableStateOf(false) }
    var pickAlbum by remember { mutableStateOf(false) }
    var pickRecipe by remember { mutableStateOf(false) }
    var copyParts by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val copiedEdit by viewModel.copiedEdit.collectAsStateWithLifecycle()
    val canEdit = viewModel.canEditSelection(selection)
    val openAlbum = viewModel.uiState.collectAsStateWithLifecycle().value.selectedAlbum
    SelectionActionsBar(
        canPaste = canEdit && copiedEdit != null,
        onPaste = { viewModel.applyToSelection(BatchRecipe.Copied) },
        canApplyRecipe = canEdit,
        onApplyRecipe = { pickRecipe = true },
        canCopyRecipe = viewModel.canCopyRecipeFrom(selection),
        onCopyRecipe = { copyParts = true },
        canExportToImmich = viewModel.canExportToImmich(selection),
        onExport = { exporting = true },
        selection = selection,
        work = work,
        albumSlot = albumSlotFor(selection, openAlbum),
        canSaveToDevice = viewModel.canSaveSelectionToDevice(selection),
        canSendToImmich = sendToImmich != null && viewModel.canSendToImmich(selection),
        canRotate = viewModel.canRotateSelection(selection),
        onRotate = viewModel::rotateSelection,
        canStack = viewModel.canStackSelection(selection),
        onStack = viewModel::stackSelection,
        archive = when {
            !viewModel.uiState.collectAsStateWithLifecycle().value.canArchive -> null
            openAlbum?.isArchive == true -> false
            else -> true
        },
        onArchive = viewModel::archiveSelection,
        onShare = { if (viewModel.shareAsksWhich(selection)) askShareWhich = true else viewModel.shareSelection(share) },
        onFavorite = viewModel::favoriteSelection,
        onCompose = { onComposeSelection(selection) },
        onAddToAlbum = { pickAlbum = true },
        onRemoveFromAlbum = viewModel::removeSelectionFromAlbum,
        onRequestDelete = {
            viewModel.requestDeleteSelection { counterparts ->
                if (counterparts.isEmpty()) confirmDelete = true else deleteCounterparts = counterparts
            }
        },
        onSaveToDevice = {
            if (deviceCopyNeedsChoice(selection)) askWhich = true else viewModel.saveSelectionToDevice(edited = true)
        },
        onSendToImmich = {
            sendToImmich?.invoke(viewModel.deviceAssetsIn(selection), sharedMimeType(selection.filter { it.isOnDevice() }))
            viewModel.selectionHandedOver()
        },
    )
    if (confirmDelete) {
        SelectionDeleteDialog(
            selection = selection,
            onConfirm = { confirmDelete = false; viewModel.deleteSelection() },
            onDismiss = { confirmDelete = false },
        )
    }
    deleteCounterparts?.let { counterparts ->
        DeleteWhereDialog(
            count = counterparts.size,
            onChoose = { where -> deleteCounterparts = null; viewModel.deleteSelection(counterparts, where) },
            onDismiss = { deleteCounterparts = null },
        )
    }
    if (askWhich) {
        SelectionWhichDialog(
            sharing = false,
            onChoose = { edited -> askWhich = false; viewModel.saveSelectionToDevice(edited) },
            onDismiss = { askWhich = false },
        )
    }
    if (askShareWhich) {
        SelectionWhichDialog(
            sharing = true,
            onChoose = { edited -> askShareWhich = false; viewModel.shareSelection(share, edited) },
            onDismiss = { askShareWhich = false },
        )
    }
    if (exporting) {
        val canSave = viewModel.canSaveSelectionToDevice(selection)
        SelectionExportDialog(
            canSaveToDevice = canSave,
            canExportToImmich = viewModel.canExportToImmich(selection),
            count = selection.size,
            unedited = viewModel.uneditedInSelection(selection),
            // All from one library: that library is where their edits stack.
            originId = selection.map { eu.studio742.imago.core.model.AssetReference.parse(it.id).libraryId }.distinct().singleOrNull(),
            onSaveToDevice = {
                exporting = false
                if (deviceCopyNeedsChoice(selection)) askWhich = true else viewModel.saveSelectionToDevice(edited = true)
            },
            onExportToImmich = { libraryId -> exporting = false; viewModel.exportSelectionToImmich(libraryId) },
            onDismiss = { exporting = false },
        )
    }
    val editing = viewModel.batchEditing
    // The previews are of the first photo chosen that a recipe can go on: what the batch will do to it.
    val previewPhoto = batchTargets(selection).firstOrNull()
    if (pickRecipe && editing != null && previewPhoto != null) {
        editing.RecipePicker(
            photo = previewPhoto,
            onPick = { recipe -> pickRecipe = false; viewModel.applyToSelection(recipe) },
            onDismiss = { pickRecipe = false },
        )
    }
    if (copyParts && editing != null) {
        val initial = remember { editing.rememberedParts() }
        editing.CopyPartsDialog(
            initial = initial,
            onDismiss = { copyParts = false },
            onCopy = { parts -> copyParts = false; viewModel.copyRecipeFromSelection(parts) },
        )
    }
    if (pickAlbum) {
        AddToAlbumSheet(
            assetIds = selection.map { it.id },
            onFinished = { message, failed -> pickAlbum = false; viewModel.selectionAddedToAlbum(message, failed) },
            onDismiss = { pickAlbum = false },
        )
    }
}
