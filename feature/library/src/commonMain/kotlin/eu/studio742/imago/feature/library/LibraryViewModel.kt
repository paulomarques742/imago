package eu.studio742.imago.feature.library

import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.designsystem.i18n.toUiText
import eu.studio742.imago.core.model.RecipePart
import eu.studio742.imago.core.designsystem.i18n.uiPlural
import eu.studio742.imago.core.designsystem.i18n.uiText
import eu.studio742.imago.core.model.isRawOriginal
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.FolderTransfer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import java.io.File
import eu.studio742.imago.feature.library.resources.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.map
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import eu.studio742.imago.core.data.activeSource
import eu.studio742.imago.core.data.CatalogSyncState
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.LibraryRepository
import eu.studio742.imago.core.data.RecipeRepository
import eu.studio742.imago.core.model.AssetType
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.ImmichAlbum
import eu.studio742.imago.core.model.ImmichAsset
import eu.studio742.imago.core.model.LibraryFilter
import eu.studio742.imago.core.model.MediaTypeFilter
import eu.studio742.imago.core.render.changesTheImage
import java.time.LocalDate

data class AssetUiModel(
    val id: String,
    val checksum: String,
    val fileName: String,
    val date: String,
    val fileCreatedAt: String,
    val width: Long?,
    val height: Long?,
    val isFavorite: Boolean,
    val isEdited: Boolean,
    val hasLocalRecipe: Boolean,
    val thumbnailUrl: String,
    val previewUrl: String,
    val apiKey: String,
    val isVideo: Boolean = false,
    val durationMs: Long? = null,
    /** The stream URL, only for videos; for photos there is nothing to play. */
    val videoUrl: String? = null,
    /**
     * The local recipe, when it changes anything.
     *
     * It travels with the photo from the grid because the thumbnail and the preview come out of it —
     * Immich always serves the original, and without this the library showed a photo that is no
     * longer the one the user left in the editor.
     */
    val recipe: EditRecipe? = null,
    /** In the unified library: also on the server, or only there. The tile shows a small cloud. */
    val isOnServer: Boolean = false,
    /** In the archive: out of the timeline, not deleted. */
    val isArchived: Boolean = false,
    /** The cover of an Immich stack of this many photos; null for a photo on its own. */
    val stackCount: Int? = null,
    /** A camera RAW: it takes longer to open, and the tile says why ([isRawOriginal]). */
    val isRaw: Boolean = false,
    /**
     * The stream of a Live Photo's or Motion Photo's movement, and the key of the library it lives
     * in — in the unified library a phone copy plays its server copy's. Null for a photo without one
     * and for videos.
     */
    val motionUrl: String? = null,
    val motionApiKey: String = "",
)

data class AlbumUiModel(
    val id: String,
    val name: String,
    val description: String,
    val thumbnailUrl: String?,
    val assetCount: Int,
    val startDate: String?,
    val endDate: String?,
    val shared: Boolean,
    val apiKey: String,
    /** Photos can be added and taken out here. */
    val canEditContent: Boolean = false,
    /** Renaming and deleting are the owner's. */
    val isOwned: Boolean = false,
    /** A folder of the device: photos are moved or copied into it, never taken out. */
    val isFolder: Boolean = false,
    /** Not an album: a person the server recognises, open with the photos they are in. */
    val isPerson: Boolean = false,
    /** Not an album either: a place on the map, with the photos taken there. */
    val placeAssetIds: List<String>? = null,
    /** The archive of the open library, opened from the menu like the trash. */
    val isArchive: Boolean = false,
)

/** Someone the server recognises; [name] is empty while nobody named them. */
data class PersonUiModel(val id: String, val name: String, val thumbnailUrl: String, val apiKey: String)

/**
 * A photo of [library] as the screens show it: the grid, the detail, the editor's strip. [recipe] is
 * its local recipe, when it changes the image. The ids are the routed library's references.
 */
fun ImmichAsset.toAssetUiModel(library: LibraryRepository, recipe: EditRecipe?): AssetUiModel {
    val isVideo = type == AssetType.VIDEO
    return AssetUiModel(
        id = id,
        checksum = checksum,
        fileName = originalFileName,
        date = localDateTime.ifBlank { fileCreatedAt },
        fileCreatedAt = fileCreatedAt,
        width = width,
        height = height,
        isFavorite = isFavorite,
        isEdited = isEdited,
        hasLocalRecipe = hasLocalRecipe,
        thumbnailUrl = library.thumbnailUrl(id),
        previewUrl = library.previewUrl(id),
        apiKey = library.apiKey(id),
        isVideo = isVideo,
        durationMs = durationMs,
        videoUrl = if (isVideo) library.videoPlaybackUrl(id) else null,
        recipe = recipe,
        isOnServer = isOnServer,
        isArchived = isArchived,
        stackCount = stackCount?.takeIf { stackId != null && it > 1 },
        isRaw = !isVideo && isRawOriginal(mimeType, originalFileName),
        // The photo's own id for every image; the movement's only to play it. Its thumbnail is never
        // asked for: Immich does not make one for a hidden asset.
        motionUrl = livePhotoVideoId?.takeIf { !isVideo }?.let { runCatching { library.videoPlaybackUrl(it) }.getOrNull() },
        motionApiKey = livePhotoVideoId?.takeIf { !isVideo }?.let { runCatching { library.apiKey(it) }.getOrNull() }.orEmpty(),
    )
}

data class MonthUiModel(val value: String, val assetCount: Int)

enum class LibrarySection { TIMELINE, ALBUMS }

/** What the search box looks for in a server's library: what is in the photo, or the file's name. */
enum class SearchMode { CONTENT, FILE_NAME }

/**
 * The album the grid asks the library for. One left open from another library has nothing to show
 * here; the unified library holds the phone's albums and the server's, each with its own reference.
 */
/** This day in [year]; the 29th of February of a year without one is the 28th. */
internal fun memoryDate(today: LocalDate, year: Int): LocalDate = today.withYear(year)

internal fun gridAlbumId(album: AlbumUiModel, selectedLibraryId: String): String? {
    // A person, a place on the map and the archive open like albums but are read by their own photos.
    if (album.isPerson || album.placeAssetIds != null || album.isArchive) return null
    val libraryId = runCatching { eu.studio742.imago.core.model.AssetReference.parse(album.id).libraryId }.getOrNull() ?: return null
    return album.id.takeIf { selectedLibraryId == eu.studio742.imago.core.model.UNIFIED_LIBRARY_ID || libraryId == selectedLibraryId }
}

data class LibraryUiState(
    val section: LibrarySection = LibrarySection.TIMELINE,
    val selectedMonth: String? = null,
    val selectedAlbum: AlbumUiModel? = null,
    val albums: List<AlbumUiModel> = emptyList(),
    val months: List<MonthUiModel> = emptyList(),
    val isLoadingNavigation: Boolean = false,
    val navigationError: UiText? = null,
    val query: String = "",
    /** The people added to the content search: only photos where all of them are. */
    val searchPeople: List<PersonUiModel> = emptyList(),
    val isSearching: Boolean = false,
    val searchMode: SearchMode = SearchMode.CONTENT,
    /** The open library searches by content: a server with it on. Until it says, by name. */
    val contentSearchAvailable: Boolean = false,
    val actionError: UiText? = null,
    /**
     * The date the grid has to jump to as soon as it has content.
     *
     * Filtering by month is immediate, but the position within it is only known once the page
     * arrives — so the request stays here until the UI can carry it out.
     */
    val pendingScrollDate: LocalDate? = null,
    /**
     * The photos chosen with the long press, in the order they were chosen.
     *
     * They are kept whole, and not just their ids, because the selection survives scrolling: what was
     * chosen at the start of last year has already left the paging window when the button is pressed,
     * and without the model at hand there was no way to send it to the composition.
     */
    val selection: Map<String, AssetUiModel> = emptyMap(),
    /** What is being done with the selection right now, with its progress; null when nothing is. */
    val selectionWork: UiText? = null,
    /** A sentence to show once that is not an error: how many copies were saved. */
    val actionMessage: UiText? = null,
    /** The last batch of recipes, which the message that reports it can undo; null once it is gone. */
    val batchUndo: BatchUndo? = null,
    /**
     * Raised when an album changed under the open grid. An album is read straight from the server,
     * without the catalogue in between, so nothing else would tell the grid to read it again.
     */
    val gridRevision: Int = 0,
    /** The open library knows who is in its photos: a server does. */
    val hasPeople: Boolean = false,
    /** The people chip is on: the grid gives way to the faces. */
    val showingPeople: Boolean = false,
    val people: List<PersonUiModel> = emptyList(),
    val isLoadingPeople: Boolean = false,
    val peopleError: UiText? = null,
    /** The open library can put its photos on a map. */
    val hasMap: Boolean = false,
    /** The map is open, over the library; a place opened from it shows as an album above it. */
    val showingMap: Boolean = false,
    val map: eu.studio742.imago.core.model.MapContents? = null,
    val mapError: UiText? = null,
    /** Where the map was left; null fits every photo. */
    val mapCamera: MapCamera? = null,
    /** "On this day": a memory per earlier year, over the timeline, when Settings say so. */
    val memories: List<MemoryUiModel> = emptyList(),
    /** The open library has an archive: a server's, or this device's own. */
    val canArchive: Boolean = false,
    /** The open library's albums left out of its albums grid, on this device. */
    val albumsHiddenFromGrid: Set<String> = emptySet(),
    /** "Show all" was tapped: the hidden albums are in the grid until the section is left. */
    val revealingHiddenAlbums: Boolean = false,
)

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
open class LibraryViewModel(
    private val library: LibraryRepository,
    private val recipes: RecipeRepository,
    private val configuration: ConfigurationRepository,
    private val device: eu.studio742.imago.core.data.DeviceLibrary,
    private val deviceCopies: DeviceCopies? = null,
    private val rotation: PhotoRotation? = null,
    /** Pasting and applying recipes on the selection; null where nothing edits photos. */
    val batchEditing: BatchEditing? = null,
) : ViewModel() {
    val selectedSource = configuration.selectedLibraryId
    val filter = MutableStateFlow(LibraryFilter.ALL)

    /**
     * The chip chosen inside an album. It is not the timeline's: an album opens with everything in it,
     * and leaving it brings the timeline back as it was.
     */
    private val albumFilter = MutableStateFlow(LibraryFilter.ALL)

    /** The "Type" chip, which slices on top of the chip above: Favorites and Video is a thing. Same split as the chip's. */
    val mediaType = MutableStateFlow(MediaTypeFilter.ANY)
    private val albumMediaType = MutableStateFlow(MediaTypeFilter.ANY)
    val uiState = MutableStateFlow(LibraryUiState())

    /** The chip the screen shows lit: the album's while one is open, the timeline's otherwise. */
    val activeFilter: StateFlow<LibraryFilter> = combine(
        filter,
        albumFilter,
        uiState.map { it.selectedAlbum != null }.distinctUntilChanged(),
    ) { timeline, inAlbum, albumOpen -> if (albumOpen) inAlbum else timeline }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LibraryFilter.ALL)

    val activeMediaType: StateFlow<MediaTypeFilter> = combine(
        mediaType,
        albumMediaType,
        uiState.map { it.selectedAlbum != null }.distinctUntilChanged(),
    ) { timeline, inAlbum, albumOpen -> if (albumOpen) inAlbum else timeline }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MediaTypeFilter.ANY)

    /**
     * What slices the grid.
     *
     * The search comes in with a delay: every key would change the paging key and force a trip to the
     * server per character typed.
     */
    private data class AssetQuery(
        val filter: LibraryFilter,
        val mediaType: MediaTypeFilter,
        val month: String?,
        val album: AlbumUiModel?,
        val query: String,
        val source: eu.studio742.imago.core.model.LibrarySource,
        val byContent: Boolean,
        val personIds: List<String>,
    )

    val assets: StateFlow<Flow<PagingData<AssetUiModel>>> = combine(
        combine(
            combine(filter, albumFilter, mediaType, albumMediaType) { timeline, inAlbum, timelineType, albumType ->
                (timeline to timelineType) to (inAlbum to albumType)
            },
            configuration.activeSource(),
        ) { slices, source -> Triple(slices.first, slices.second, source) },
        uiState.map { it.selectedMonth },
        uiState.map { it.selectedAlbum }.distinctAlbumContents(),
        uiState.map { it.query.trim() }.distinctUntilChanged().debounce { if (it.isEmpty()) 0 else SEARCH_DEBOUNCE_MS },
        uiState.map { state ->
            (state.contentSearchAvailable && state.searchMode == SearchMode.CONTENT) to state.searchPeople.map(PersonUiModel::id)
        }.distinctUntilChanged(),
    ) { chips, month, album, query, (byContent, personIds) ->
        // Only the chip of the view being shown reaches the query, so choosing one in an album does
        // not reload the timeline behind it, and the reverse.
        val (activeFilter, activeType) = if (album != null) chips.second else chips.first
        AssetQuery(activeFilter, activeType, month, album, query, chips.third, byContent, personIds)
    }
        .distinctUntilChanged()
        .pagingForEachQuery(viewModelScope) { (activeFilter, activeType, month, album, query, source, byContent, personIds) ->
            val albumId = album?.let { gridAlbumId(it, source.id) }
            val pages = if (album?.isPerson == true) {
                library.personAssets(album.id, activeFilter)
            } else if (album?.placeAssetIds != null) {
                library.assetsWithIds(album.placeAssetIds)
            } else if (album?.isArchive == true) {
                library.archivedAssets()
            } else if (byContent && (query.isNotEmpty() || personIds.isNotEmpty())) {
                library.searchByContent(query, activeFilter, month.takeIf { album == null }, albumId, personIds)
            } else {
                library.assets(
                    filter = activeFilter,
                    month = month.takeIf { album == null },
                    albumId = albumId,
                    query = query.takeIf(String::isNotEmpty),
                    mediaType = activeType,
                )
            }
            pages.map { pagingData ->
                pagingData.map { asset -> asset.toAssetUiModel(library, asset.localRecipe()) }.withoutRepeats(AssetUiModel::id)
            }
        }

    /** How the timeline sync is going, so the bar can say. */
    val catalogSync: StateFlow<CatalogSyncState> = library.catalogSync

    private var navigationJob: kotlinx.coroutines.Job? = null
    private val navigationStates = mutableMapOf<String, Pair<LibraryFilter, LibraryUiState>>()
    init {
        viewModelScope.launch {
            var previous: String? = null
            configuration.activeSource().distinctUntilChanged().collect { source ->
                val id = source.id
                previous?.let { navigationStates[it] = filter.value to uiState.value.copy(selection = emptyMap(), isLoadingNavigation = false) }
                navigationJob?.cancel()
                val restored = navigationStates[id]
                filter.value = restored?.first ?: LibraryFilter.ALL
                mediaType.value = MediaTypeFilter.ANY
                uiState.value = (restored?.second ?: LibraryUiState()).copy(revealingHiddenAlbums = false)
                previous = id
                uiState.update {
                    it.copy(
                        hasPeople = library.hasPeople,
                        hasMap = library.hasMap,
                        canArchive = library.canArchive,
                        albumsHiddenFromGrid = configuration.albumsHiddenFromGrid.value[id].orEmpty(),
                    )
                }
                loadMemories()
                if (uiState.value.showingMap) loadMap()
                if (uiState.value.showingPeople) loadPeople()
                showCachedMonths()
                refreshNavigation()
                // The albums are already on their way: the sync only brings months back.
                syncCatalog(refreshAlbums = false)
                // A server says whether it searches by content; the phone and the folders do not.
                launch {
                    val available = runCatching { library.contentSearchAvailable() }.getOrDefault(false)
                    if (configuration.selectedLibraryId.value == id) uiState.update { it.copy(contentSearchAvailable = available) }
                }
            }
        }
        viewModelScope.launch {
            configuration.showOnThisDay.drop(1).collect { loadMemories() }
        }
        viewModelScope.launch {
            configuration.albumsHiddenFromGrid.collect { byLibrary ->
                uiState.update { it.copy(albumsHiddenFromGrid = byLibrary[configuration.selectedLibraryId.value].orEmpty()) }
            }
        }
        viewModelScope.launch {
            device.accessRevision.collect {
                if (configuration.selectedLibraryId.value == eu.studio742.imago.core.model.DEVICE_LIBRARY_ID) syncCatalog()
            }
        }
    }

    /**
     * Brings the whole timeline into the local catalogue, in the background.
     *
     * Metadata only, and only the months that changed since last time — so the second time costs one
     * request. It is what gives the grid the library's true size, and fast scrolling somewhere to
     * land in any year.
     */
    fun syncCatalog(refreshAlbums: Boolean = true) {
        viewModelScope.launch {
            runCatching { library.syncCatalog() }.onFailure { error ->
                if (error !is kotlinx.coroutines.CancellationException) uiState.update { it.copy(actionError = error.toUiText(Res.string.library_refresh_failed)) }
            }
            // A sync changes the catalogue's months, never the albums: asking for those again was a
            // second trip to the server for the same list whenever the albums were already loading.
            if (refreshAlbums) refreshNavigation() else refreshMonths()
        }
    }

    /**
     * The months the catalogue already has, on screen before the server answers. Only while there are
     * none: once the server's list is in, the catalogue's would be a step back.
     */
    private fun showCachedMonths() {
        val sourceId = configuration.selectedLibraryId.value
        viewModelScope.launch {
            val cached = runCatching { library.cachedTimeBuckets() }.getOrNull().orEmpty()
            if (cached.isEmpty() || sourceId != configuration.selectedLibraryId.value) return@launch
            uiState.update { state ->
                if (state.months.isNotEmpty()) state else state.copy(months = cached.map { MonthUiModel(it.month, it.assetCount) })
            }
        }
    }

    private fun refreshMonths() {
        val sourceId = configuration.selectedLibraryId.value
        viewModelScope.launch {
            val months = runCatching { library.timeBuckets() }.getOrNull() ?: return@launch
            if (sourceId != configuration.selectedLibraryId.value) return@launch
            uiState.update { it.copy(months = months.map { month -> MonthUiModel(month.month, month.assetCount) }) }
        }
    }

    /**
     * The index of a photo in this view, for the grid to come back centred on it.
     *
     * In an album it returns null: that list has another source and another order, and the catalogue
     * count would point to the position the photo has in the timeline, not in the album.
     */
    suspend fun indexOfAsset(assetId: String): Int? {
        if (uiState.value.selectedAlbum != null) return null
        return runCatching {
            library.indexOfAsset(
                assetId = assetId,
                filter = filter.value,
                month = uiState.value.selectedMonth,
                query = uiState.value.query.trim().takeIf(String::isNotEmpty),
                mediaType = mediaType.value,
            )
        }.getOrNull()
    }

    /** The index of the first photo of this date or earlier, in this view. */
    suspend fun indexOfDate(date: LocalDate): Int? = runCatching {
        library.indexOfDate(
            date = date,
            filter = filter.value,
            month = uiState.value.selectedMonth,
            query = uiState.value.query.trim().takeIf(String::isNotEmpty),
            mediaType = mediaType.value,
        )
    }.getOrNull()

    /** Fetches the month of a date the catalogue does not have yet. */
    fun loadMonthFor(date: LocalDate) {
        viewModelScope.launch {
            runCatching { library.loadMonth(date.withDayOfMonth(1).toString()) }
        }
    }

    /**
     * The recipe to apply to this photo's thumbnail, if there is one that changes it.
     *
     * The catalogue flag avoids a trip to the database per tile; a neutral recipe is discarded because
     * processing it cost the same and returned the photo as it is.
     */
    private suspend fun ImmichAsset.localRecipe(): EditRecipe? {
        if (!hasLocalRecipe) return null
        return runCatching { recipes.get(id) }.getOrNull()?.takeIf(EditRecipe::changesTheImage)
    }

    /**
     * Adds this photo to the selection or takes it out.
     *
     * The long press is what opens the selection and taking the last one out is what closes it: a
     * selection mode with nothing selected has nothing to act on, and would stay covering the library
     * bar waiting for a tap nobody has a reason to make any more.
     */
    fun toggleSelection(asset: AssetUiModel) = uiState.update { state ->
        val selection = state.selection.toMutableMap()
        if (selection.remove(asset.id) == null) selection[asset.id] = asset
        state.copy(selection = selection)
    }

    fun clearSelection() = uiState.update { it.copy(selection = emptyMap()) }

    fun selectFilter(value: LibraryFilter) {
        if (uiState.value.selectedAlbum != null) {
            albumFilter.value = value
            return
        }
        filter.value = value
        // A chip is a view of the whole library; leaving the previous month applied underneath would
        // give an empty list with nothing on screen explaining why.
        uiState.update { it.copy(selectedMonth = null, selectedAlbum = null, showingPeople = false) }
    }

    fun selectMediaType(value: MediaTypeFilter) {
        if (uiState.value.selectedAlbum != null) {
            albumMediaType.value = value
            return
        }
        mediaType.value = value
        uiState.update { it.copy(selectedMonth = null, selectedAlbum = null, showingPeople = false) }
    }

    /** The people chip: the faces in place of the grid, read again each time it is chosen. */
    fun showPeople() {
        filter.value = LibraryFilter.ALL
        mediaType.value = MediaTypeFilter.ANY
        uiState.update { it.copy(showingPeople = true, selectedMonth = null, selectedAlbum = null) }
        loadPeople()
    }

    private var peopleJob: kotlinx.coroutines.Job? = null

    fun loadPeople() {
        val sourceId = configuration.selectedLibraryId.value
        peopleJob?.cancel()
        uiState.update { it.copy(isLoadingPeople = true, peopleError = null) }
        peopleJob = viewModelScope.launch {
            val result = runCatching {
                library.people().map { PersonUiModel(it.id, it.name, library.personThumbnailUrl(it.id), library.apiKey(it.id)) }
            }
            if (sourceId != configuration.selectedLibraryId.value) return@launch
            uiState.update { state ->
                result.fold(
                    onSuccess = { state.copy(people = it, isLoadingPeople = false) },
                    onFailure = { state.copy(peopleError = it.toUiText(Res.string.library_load_failed), isLoadingPeople = false) },
                )
            }
        }
    }

    private var memoriesJob: kotlinx.coroutines.Job? = null

    /**
     * The memories of today in the open library. They are a nicety: one that cannot be read — a key
     * without the permission, a server away — leaves the timeline as it was, without a word.
     */
    fun loadMemories() {
        val sourceId = configuration.selectedLibraryId.value
        memoriesJob?.cancel()
        if (!configuration.showOnThisDay.value) {
            uiState.update { it.copy(memories = emptyList()) }
            return
        }
        memoriesJob = viewModelScope.launch {
            val today = LocalDate.now()
            val memories = runCatching { library.onThisDay(today) }.getOrDefault(emptyList())
                .filter { it.assetIds.isNotEmpty() }
                .map { memory ->
                    val cover = memory.assetIds.first()
                    MemoryUiModel(memory.year, today.year - memory.year, memory.assetIds, library.thumbnailUrl(cover), library.apiKey(cover))
                }
            if (sourceId == configuration.selectedLibraryId.value) uiState.update { it.copy(memories = memories) }
        }
    }

    /**
     * The timeline, at this day of that year: a trip is more than its one day, and the days around it
     * are a scroll away.
     */
    fun openMemory(memory: MemoryUiModel) = jumpToDate(memoryDate(LocalDate.now(), memory.year))

    private var mapJob: kotlinx.coroutines.Job? = null

    /** The map of the open library, from where it was left. */
    fun showMap() {
        uiState.update { it.copy(showingMap = true, isSearching = false, query = "") }
        loadMap()
    }

    /** Again from the start: after the location permission, or after a failure. */
    fun loadMap() {
        val sourceId = configuration.selectedLibraryId.value
        mapJob?.cancel()
        uiState.update { it.copy(mapError = null) }
        mapJob = viewModelScope.launch {
            try {
                library.mapContents().collect { contents ->
                    if (sourceId == configuration.selectedLibraryId.value) uiState.update { it.copy(map = contents) }
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                if (sourceId == configuration.selectedLibraryId.value) uiState.update { it.copy(mapError = error.toUiText(Res.string.library_load_failed)) }
            }
        }
    }

    fun closeMap() {
        mapJob?.cancel()
        uiState.update { it.copy(showingMap = false) }
    }

    fun mapMoved(camera: MapCamera) = uiState.update { it.copy(mapCamera = camera) }

    /** What the detail asked for: the map at a photo's place, or the photos of someone in it. */
    fun handle(request: LibraryRequest) {
        when (request) {
            is LibraryRequest.ShowMap -> {
                uiState.update {
                    it.copy(
                        section = LibrarySection.TIMELINE,
                        selectedAlbum = null,
                        mapCamera = MapCamera(request.latitude, request.longitude, PLACE_ZOOM),
                    )
                }
                showMap()
            }
            is LibraryRequest.ShowPerson -> {
                uiState.update { it.copy(section = LibrarySection.TIMELINE, showingMap = false) }
                openPerson(request.person)
            }
        }
    }

    /** A place opens like an album, over the map, which is still there when it closes. */
    fun openPlace(place: MarkerCluster) = uiState.update {
        it.copy(
            selectedAlbum = AlbumUiModel(
                id = "place", name = place.city.orEmpty(), description = "", thumbnailUrl = null, assetCount = place.assetIds.size,
                startDate = null, endDate = null, shared = false, apiKey = "", placeAssetIds = place.assetIds,
            ),
        )
    }

    /** A person opens like an album: their photos, with the way back to the faces. */
    fun openPerson(person: PersonUiModel) = uiState.update {
        it.copy(
            selectedAlbum = AlbumUiModel(
                id = person.id, name = person.name, description = "", thumbnailUrl = person.thumbnailUrl, assetCount = 0,
                startDate = null, endDate = null, shared = false, apiKey = person.apiKey, isPerson = true,
            ),
            isSearching = false,
            query = "",
        )
    }

    fun updateQuery(value: String) = uiState.update { it.copy(query = value) }

    fun openSearch() {
        uiState.update { it.copy(isSearching = true) }
        // The faces the suggestions come from; read once, on the first search.
        val state = uiState.value
        if (state.hasPeople && state.people.isEmpty() && !state.isLoadingPeople) loadPeople()
    }

    /** Adds [person] to the content search, in place of the name being typed. */
    fun addSearchPerson(person: PersonUiModel) = uiState.update { state ->
        if (state.searchPeople.any { it.id == person.id }) state
        else state.copy(searchPeople = state.searchPeople + person, query = queryWithoutLastWord(state.query))
    }

    fun removeSearchPerson(person: PersonUiModel) = uiState.update { state ->
        state.copy(searchPeople = state.searchPeople.filterNot { it.id == person.id })
    }

    fun selectSearchMode(mode: SearchMode) = uiState.update { it.copy(searchMode = mode) }

    fun closeSearch() = uiState.update { it.copy(isSearching = false, query = "", searchPeople = emptyList()) }

    fun consumeActionError() = uiState.update { it.copy(actionError = null, actionMessage = null) }

    private val chosen: List<AssetUiModel> get() = uiState.value.selection.values.toList()

    /**
     * Runs one job over the selection, with the bar showing [label] meanwhile.
     *
     * The selection is dropped when the job ends well: what was chosen has been dealt with. When it
     * fails it stays, so the person can try again without choosing everything again. A system
     * confirmation the person refused is not a failure, and says nothing.
     */
    private fun runOnSelection(
        label: UiText,
        failure: StringResource,
        needsSelection: Boolean = true,
        block: suspend () -> UiText?,
    ) {
        if (uiState.value.selectionWork != null || (needsSelection && uiState.value.selection.isEmpty())) return
        uiState.update { it.copy(selectionWork = label) }
        viewModelScope.launch {
            try {
                val message = block()
                uiState.update { it.copy(selectionWork = null, selection = emptyMap(), actionMessage = message) }
            } catch (cancelled: CancellationException) {
                uiState.update { it.copy(selectionWork = null) }
                if (!currentCoroutineContext().isActive) throw cancelled
            } catch (error: Exception) {
                uiState.update { it.copy(selectionWork = null, actionError = error.toUiText(failure)) }
            }
        }
    }

    private fun progress(label: PluralStringResource, done: Int, total: Int) =
        uiState.update { it.copy(selectionWork = uiPlural(label, total, done, total)) }

    fun favoriteSelection() {
        val selection = chosen
        val target = favoriteTarget(selection)
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_favorite_failed) {
            library.setFavorites(selection.map { it.id }, target)
            null
        }
    }

    /**
     * Opens the confirmation only if every library in the selection lets its photos be deleted: a key
     * without the permission hears which one is missing before confirming something that will fail.
     */
    /**
     * [confirm] gets the copies on the other side of the photos that are on both — only in the
     * unified library; empty everywhere else — so the confirmation can ask where they go from.
     */
    fun requestDeleteSelection(confirm: (counterparts: Map<String, String>) -> Unit) {
        val selection = chosen
        viewModelScope.launch {
            runCatching {
                val counterparts = selection.mapNotNull { asset -> library.counterpartOf(asset.id)?.let { asset.id to it } }.toMap()
                (selection.map { it.id } + counterparts.values).groupBy { AssetReference.parse(it).libraryId }
                    .values.forEach { library.checkCanDelete(it.first()) }
                counterparts
            }
                .onSuccess { confirm(it) }
                .onFailure { error -> uiState.update { it.copy(actionError = error.toUiText(Res.string.library_selection_delete_failed)) } }
        }
    }

    fun deleteSelection(counterparts: Map<String, String> = emptyMap(), where: DeleteWhere = DeleteWhere.BOTH) {
        val selection = chosen
        runOnSelection(uiText(Res.string.library_selection_deleting), Res.string.library_selection_delete_failed) {
            library.deleteAssets(idsToDelete(selection.map { it.id }, counterparts, where))
            null
        }
    }

    /** Whether sharing this selection asks for originals or edits: some have edits, and they can be rendered here. */
    fun shareAsksWhich(selection: List<AssetUiModel>): Boolean = deviceCopies != null && shareNeedsChoice(selection)

    /**
     * The chosen photos, written to where [share] says and handed to it: as their edits rendered at full
     * resolution when [edited] and they have one, as the originals otherwise. It used to send the
     * originals always, whatever had been edited.
     */
    fun shareSelection(share: SelectionShare, edited: Boolean = false) {
        val selection = chosen
        val copies = deviceCopies
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_selection_share_failed) {
            val directory = share.prepare() ?: return@runOnSelection null
            val taken = mutableSetOf<String>()
            val files = selection.mapIndexed { index, asset ->
                progress(Res.plurals.library_selection_preparing, index + 1, selection.size)
                val recipe = asset.shareRecipe(edited)?.takeIf { copies != null }
                val fileName = if (recipe != null) asset.fileName.substringBeforeLast('.') + ".jpg" else asset.fileName
                val name = withContext(Dispatchers.IO) { uniqueFileName(fileName, directory, taken, "IMAGO-${index + 1}") }
                File(directory, name).also { file ->
                    if (recipe != null && copies != null) copies.renderEdited(asset, recipe, file) else library.downloadOriginal(asset.id, file)
                }
            }
            share.deliver(files, sharedMimeType(selection))
        }
    }

    /** Whether "Save to gallery" has anything to save in this selection. */
    fun canSaveSelectionToDevice(selection: List<AssetUiModel>): Boolean =
        deviceCopies != null && deviceCopyPlan(selection, edited = true).isNotEmpty()

    /**
     * One copy per photo, counted at the end, in the background: a selection of RAWs is minutes of work,
     * and it carries on, with its notice, when the app is left. The selection stays until it ends, so
     * the bar can show where it is.
     */
    fun saveSelectionToDevice(edited: Boolean) {
        val copies = deviceCopies ?: return
        val plan = deviceCopyPlan(chosen, edited)
        if (plan.isEmpty() || uiState.value.selectionWork != null) return
        uiState.update { it.copy(selectionWork = uiText(Res.string.library_selection_working)) }
        val started = copies.runInBackground(
            work = { onPhase ->
                saveDeviceCopies(plan, copies) { phase ->
                    onPhase(phase)
                    uiState.update { it.copy(selectionWork = phase) }
                }
            },
        ) { result ->
            val error = result.exceptionOrNull()
            uiState.update {
                it.copy(
                    selectionWork = null,
                    selection = if (error == null) emptyMap() else it.selection,
                    actionMessage = result.getOrNull(),
                    // Cancelled from the notification: the person knows, and nothing went wrong.
                    actionError = error?.takeUnless { e -> e is CancellationException }?.toUiText(Res.string.library_selection_save_failed),
                )
            }
        }
        if (!started) uiState.update { it.copy(selectionWork = null, actionError = uiText(Res.string.library_export_busy)) }
    }

    /** The edit copied in the editor or from the selection, which "Paste" writes over the selection. */
    val copiedEdit: StateFlow<CopiedEdit?> = CopiedEdits.edit

    /** Whether the selection has photos a recipe can go on; the editor works on still images only. */
    fun canEditSelection(selection: List<AssetUiModel>): Boolean = batchEditing != null && batchTargets(selection).isNotEmpty()

    /** A recipe is copied from one photo, as in the editor: with several there would be no telling which. */
    fun canCopyRecipeFrom(selection: List<AssetUiModel>): Boolean =
        batchEditing != null && selection.singleOrNull()?.let { !it.isVideo && it.recipe != null } == true

    /**
     * Writes [recipe] over every photo chosen, one at a time. A photo that fails does not stop the others,
     * and the selection stays: exporting what was just edited is the usual next step.
     */
    fun applyToSelection(recipe: BatchRecipe) {
        val editing = batchEditing ?: return
        val photos = batchTargets(chosen)
        if (photos.isEmpty() || uiState.value.selectionWork != null) return
        if (recipe == BatchRecipe.Copied && CopiedEdits.edit.value == null) return
        progress(Res.plurals.library_batch_applying, 0, photos.size)
        viewModelScope.launch {
            // The editor has already put why each photo failed into the diagnostics, as it does on screen.
            val (applied, failure) = applyEach(photos, { done -> progress(Res.plurals.library_batch_applying, done, photos.size) }) { asset ->
                editing.apply(asset, recipe)
            }
            if (applied.isNotEmpty()) runCatching { editing.recordUse(recipe) }
            refreshSelectionRecipes()
            val failed = photos.size - applied.size
            uiState.update {
                it.copy(
                    selectionWork = null,
                    // An album is read from the server, not the catalogue: it has to be told.
                    gridRevision = it.gridRevision + 1,
                    batchUndo = if (applied.isEmpty()) null else BatchUndo(
                        message = if (failed == 0) uiPlural(Res.plurals.library_batch_applied, applied.size, applied.size)
                        else uiPlural(Res.plurals.library_batch_applied_some, failed, applied.size, failed),
                        photos = applied,
                    ),
                    actionError = if (applied.isEmpty()) failure?.toUiText(Res.string.library_batch_failed) else null,
                )
            }
        }
    }

    /** Puts every photo of the last batch back as it was before it. */
    fun undoBatch() {
        val editing = batchEditing ?: return
        val undo = uiState.value.batchUndo ?: return
        if (uiState.value.selectionWork != null) return
        uiState.update { it.copy(batchUndo = null) }
        progress(Res.plurals.library_batch_restoring, 0, undo.photos.size)
        viewModelScope.launch {
            var restored = 0
            undo.photos.forEachIndexed { index, photo ->
                progress(Res.plurals.library_batch_restoring, index + 1, undo.photos.size)
                try {
                    editing.restore(photo.asset, photo.previous)
                    restored++
                } catch (cancelled: CancellationException) {
                    if (!currentCoroutineContext().isActive) throw cancelled
                } catch (_: Exception) {
                    // Recorded by the editor, as when applying.
                }
            }
            refreshSelectionRecipes()
            uiState.update {
                it.copy(
                    selectionWork = null,
                    gridRevision = it.gridRevision + 1,
                    actionMessage = if (restored == undo.photos.size) uiPlural(Res.plurals.library_batch_restored, restored, restored) else null,
                    actionError = if (restored < undo.photos.size) uiText(Res.string.library_batch_restore_failed) else null,
                )
            }
        }
    }

    /**
     * The chosen photos with the recipes they have now. The selection keeps the models it was made with,
     * and after a batch those say "not edited" of photos that are: exporting reads them.
     */
    private suspend fun refreshSelectionRecipes() {
        val fresh = uiState.value.selection.mapValues { (id, asset) ->
            if (asset.isVideo) asset else runCatching { recipes.get(id) }.getOrNull()?.let { asset.copy(recipe = it) } ?: asset
        }
        uiState.update { state -> state.copy(selection = state.selection.mapValues { (id, asset) -> fresh[id] ?: asset }) }
    }

    /** Whether "Export" can send edits to Immich: photos with edits, and an editor to render them. */
    fun canExportToImmich(selection: List<AssetUiModel>): Boolean = batchEditing != null && immichExportTargets(selection).isNotEmpty()

    /** The chosen photos that would stay out of an export to Immich: they have no edit to send. */
    fun uneditedInSelection(selection: List<AssetUiModel>): Int = batchTargets(selection).size - immichExportTargets(selection).size

    /**
     * Sends the edits of the chosen photos to the Immich library [libraryId], one at a time, in the
     * background. The selection stays until it ends, so the bar can show where it is.
     */
    fun exportSelectionToImmich(libraryId: String) {
        val editing = batchEditing ?: return
        val photos = immichExportTargets(chosen)
        if (photos.isEmpty() || uiState.value.selectionWork != null) return
        uiState.update { it.copy(selectionWork = uiText(Res.string.library_selection_working)) }
        val started = editing.exportToImmich(
            photos,
            libraryId,
            onProgress = { phase -> uiState.update { it.copy(selectionWork = phase) } },
        ) { result ->
            val error = result.exceptionOrNull()
            uiState.update {
                it.copy(
                    selectionWork = null,
                    selection = if (error == null) emptyMap() else it.selection,
                    gridRevision = it.gridRevision + 1,
                    actionMessage = result.getOrNull(),
                    // Cancelled from the notification: the person knows, and nothing went wrong.
                    actionError = error?.takeUnless { e -> e is CancellationException }?.toUiText(Res.string.library_export_failed),
                )
            }
        }
        if (!started) uiState.update { it.copy(selectionWork = null, actionError = uiText(Res.string.library_export_busy)) }
    }

    /** The message with "Undo" was dismissed: the batch can no longer be undone from here. */
    fun dismissBatchUndo() = uiState.update { it.copy(batchUndo = null) }

    /** Copies the one photo's recipe with [parts], as "Copy recipe" in the editor does. */
    fun copyRecipeFromSelection(parts: Set<RecipePart>) {
        val editing = batchEditing ?: return
        val asset = chosen.singleOrNull()?.takeUnless { it.isVideo } ?: return
        if (uiState.value.selectionWork != null) return
        uiState.update { it.copy(selectionWork = uiText(Res.string.library_batch_copying)) }
        viewModelScope.launch {
            val result = try {
                editing.copy(asset, parts)
                null
            } catch (cancelled: CancellationException) {
                if (!currentCoroutineContext().isActive) throw cancelled
                cancelled
            } catch (error: Exception) {
                error
            }
            uiState.update {
                if (result == null) it.copy(selectionWork = null, actionMessage = uiText(Res.string.library_batch_copied))
                else it.copy(selectionWork = null, actionError = result.toUiText(Res.string.library_batch_copy_failed))
            }
        }
    }

    /** Whether the selection has photos to turn here; videos never turn. */
    fun canRotateSelection(selection: List<AssetUiModel>): Boolean = rotation != null && selection.any { !it.isVideo }

    /**
     * A quarter turn clockwise for every photo chosen. The selection stays: turning twice is common,
     * and choosing them all again for it would not be.
     */
    fun rotateSelection() {
        val turn = rotation ?: return
        val photos = chosen.filterNot { it.isVideo }
        if (photos.isEmpty() || uiState.value.selectionWork != null) return
        uiState.update { it.copy(selectionWork = uiText(Res.string.library_selection_working)) }
        viewModelScope.launch {
            var failure: Throwable? = null
            photos.forEach { asset ->
                runCatching { turn.rotateClockwise(asset.id, asset.checksum) }.onFailure { failure = it }
            }
            uiState.update {
                it.copy(
                    selectionWork = null,
                    // An album is read from the server, not the catalogue: it has to be told.
                    gridRevision = it.gridRevision + 1,
                    actionError = failure?.toUiText(Res.string.library_selection_rotate_failed),
                )
            }
        }
    }

    /** The archive opens like an album, over the timeline. */
    fun openArchive() = uiState.update {
        it.copy(
            selectedAlbum = AlbumUiModel(
                id = "archive", name = "", description = "", thumbnailUrl = null, assetCount = 0,
                startDate = null, endDate = null, shared = false, apiKey = "", isArchive = true,
            ),
            showingPeople = false,
            isSearching = false,
            query = "",
        )
    }

    /**
     * Stacking takes two photos or more, all of one library — this device's, or one Immich's. A stack
     * never mixes the two: the phone's are kept by this app, Immich's on the server. In the unified
     * library a stack is made on each side with the photos that are there.
     */
    fun canStackSelection(selection: List<AssetUiModel>): Boolean {
        if (selection.size < 2 || !library.canStack) return false
        val libraries = selection.map { runCatching { AssetReference.parse(it.id).libraryId }.getOrNull() }.toSet()
        if (null in libraries || eu.studio742.imago.core.model.OPENED_LIBRARY_ID in libraries) return false
        // The unified library stacks on each side what is there; elsewhere a stack is of one library.
        return libraries.size == 1 || configuration.selectedLibraryId.value == eu.studio742.imago.core.model.UNIFIED_LIBRARY_ID
    }

    /** Stacks the chosen photos, the first one chosen as the cover, as in Immich. */
    fun stackSelection() {
        val selection = chosen
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_stack_failed) {
            library.stackTogether(selection.map { it.id })
            uiState.update { it.copy(gridRevision = it.gridRevision + 1) }
            uiPlural(Res.plurals.library_stacked, selection.size, selection.size)
        }
    }

    /** In the archive the chosen photos come back; anywhere else they go into it. */
    fun archiveSelection() {
        val selection = chosen
        val archiving = uiState.value.selectedAlbum?.isArchive != true
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_archive_failed) {
            library.setArchived(selection.map { it.id }, archiving)
            // The archive is read straight from its source: it has to be told.
            uiState.update { it.copy(gridRevision = it.gridRevision + 1) }
            refreshNavigation()
            uiPlural(if (archiving) Res.plurals.library_archived else Res.plurals.library_unarchived, selection.size, selection.size)
        }
    }

    /** The photos of this device in the selection, by their id in its library, for the upload to Immich. */
    fun deviceAssetsIn(selection: List<AssetUiModel>): List<String> =
        selection.filter { it.isOnDevice() }.map { AssetReference.parse(it.id).localId }

    /** Only with photos of this device and a server to send them to. */
    fun canSendToImmich(selection: List<AssetUiModel>): Boolean =
        selection.any { it.isOnDevice() } && configuration.libraries.value.any { !it.isDevice && it.isConnected }

    /** The upload takes the selection over; here it is done. */
    fun selectionHandedOver() = clearSelection()

    /** How photos of the device go into its albums when the person stopped being asked; null asks. */
    val rememberedTransfer: StateFlow<FolderTransfer?> get() = device.rememberedTransfer

    fun rememberTransfer(transfer: FolderTransfer?) = device.rememberTransfer(transfer)

    /** Whether the open library has a trash to show — a server's, the phone's; not the computer's folders. */
    val hasTrash: Boolean get() = library.hasTrash

    /** Whether the open library is this device's. */
    val isDeviceLibrary: Boolean get() = configuration.selectedLibraryId.value == eu.studio742.imago.core.model.DEVICE_LIBRARY_ID

    /** How adding the selection to an album went: done, it stops being chosen; failed, it stays. */
    fun selectionAddedToAlbum(message: UiText, failed: Boolean) {
        uiState.update {
            if (failed) it.copy(actionError = message) else it.copy(actionMessage = message, selection = emptyMap())
        }
        // The counts and the cover in the albums section changed.
        refreshNavigation()
    }

    /** Out of the open album, not out of the library. */
    fun removeSelectionFromAlbum() {
        val album = uiState.value.selectedAlbum ?: return
        val selection = chosen
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_album_failed) {
            val removed = library.removeFromAlbum(album.id, selection.map { it.id })
            albumChanged(album.copy(assetCount = (album.assetCount - removed).coerceAtLeast(0)))
            uiPlural(Res.plurals.library_album_removed, removed, removed, album.name)
        }
    }

    /** What was chosen in the picker opened from inside [album]; [transfer] for a folder album. */
    fun addToAlbum(album: AlbumUiModel, assets: List<AssetUiModel>, transfer: FolderTransfer? = null) {
        if (assets.isEmpty()) return
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_album_failed, needsSelection = false) {
            val ids = assets.map { it.id }
            val result = if (transfer != null) library.fileIntoAlbum(album.id, ids, transfer) else library.addToAlbum(album.id, ids)
            albumChanged(album.copy(assetCount = album.assetCount + result.added))
            albumAdditionOutcome(result, album.name, transfer).message
        }
    }

    /** Where a new album of the open library can go; only this device's folders give a choice. */
    suspend fun newAlbumPlaces(): List<eu.studio742.imago.core.model.AlbumPlace> =
        if (isDeviceLibrary) runCatching { library.albumPlaces(emptyList()) }.getOrDefault(emptyList()) else emptyList()

    /**
     * A new album with what was chosen, opened straight away; [transfer] makes it a folder of the
     * device, in [place] when there was one to choose.
     */
    fun createAlbum(name: String, assets: List<AssetUiModel>, transfer: FolderTransfer? = null, place: String? = null) {
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_album_failed, needsSelection = false) {
            val ids = assets.map { it.id }
            val created = if (transfer != null) library.createFolderAlbum(name, ids, transfer, place) else library.createAlbum(name, ids)
            val album = created.toUiModel()
            albumFilter.value = LibraryFilter.ALL
            albumMediaType.value = MediaTypeFilter.ANY
            uiState.update { it.copy(section = LibrarySection.ALBUMS, selectedAlbum = album, selectedMonth = null) }
            albumChanged(album)
            uiPlural(Res.plurals.library_album_created, assets.size, album.name, assets.size)
        }
    }

    fun renameOpenAlbum(name: String) {
        val album = uiState.value.selectedAlbum ?: return
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_album_failed, needsSelection = false) {
            // A folder's id is where it is, and changes with the name.
            val id = library.renameAlbum(album.id, name)
            uiState.update { it.copy(selectedAlbum = album.copy(id = id, name = name)) }
            refreshNavigation()
            null
        }
    }

    /** The album goes and the grid goes back to the albums; the photos stay in the library. */
    fun deleteOpenAlbum() {
        val album = uiState.value.selectedAlbum ?: return
        runOnSelection(uiText(Res.string.library_selection_working), Res.string.library_album_failed, needsSelection = false) {
            library.deleteAlbum(album.id)
            uiState.update { it.copy(selectedAlbum = null, albums = it.albums.filterNot { other -> other.id == album.id }) }
            refreshNavigation()
            null
        }
    }

    private fun albumChanged(album: AlbumUiModel) {
        uiState.update {
            it.copy(
                selectedAlbum = album.takeIf { _ -> it.selectedAlbum?.id == album.id } ?: it.selectedAlbum,
                gridRevision = it.gridRevision + 1,
            )
        }
        refreshNavigation()
    }

    /**
     * Toggles the favourite.
     *
     * `AssetDao` is updated inside the repository and paging re-emits on its own, so there is no
     * optimistic state to keep here — what there is, is the error to show if Immich refuses.
     */
    fun toggleFavorite(asset: AssetUiModel) {
        viewModelScope.launch {
            runCatching { library.setFavorite(asset.id, !asset.isFavorite) }
                .onFailure { error ->
                    uiState.update {
                        it.copy(actionError = error.toUiText(Res.string.library_favorite_failed))
                    }
                }
        }
    }

    fun selectSection(section: LibrarySection) {
        uiState.update {
            // The timeline searches file names and the albums search album names: a query does
            // not carry from one to the other.
            it.copy(
                section = section,
                revealingHiddenAlbums = false,
                selectedAlbum = null,
                navigationError = null,
                isSearching = if (section == it.section) it.isSearching else false,
                query = if (section == it.section) it.query else "",
            )
        }
        if (
            (section == LibrarySection.ALBUMS && uiState.value.albums.isEmpty()) ||
            (section == LibrarySection.TIMELINE && uiState.value.months.isEmpty())
        ) {
            refreshNavigation()
        }
    }

    fun selectMonth(month: String?) = uiState.update {
        it.copy(
            section = LibrarySection.TIMELINE,
            selectedMonth = month,
            selectedAlbum = null,
            pendingScrollDate = null,
        )
    }

    /**
     * Jumps to a date.
     *
     * The month is the slice Immich knows how to make; within it, the UI scrolls to the first photo
     * of that date or earlier. A date without photos lands on the closest one before it, which is what
     * is expected from a jump in a descending timeline.
     */
    fun jumpToDate(date: LocalDate) {
        filter.value = LibraryFilter.ALL
        mediaType.value = MediaTypeFilter.ANY
        uiState.update {
            it.copy(
                section = LibrarySection.TIMELINE,
                // The month is no longer a slice. With the whole timeline in the catalogue, jumping to
                // a date is scrolling to its index — and the grid stays the whole library, instead of
                // being stuck in a month with a chip explaining it.
                selectedMonth = null,
                selectedAlbum = null,
                showingPeople = false,
                isSearching = false,
                query = "",
                pendingScrollDate = date,
            )
        }
    }

    fun consumePendingScroll() = uiState.update { it.copy(pendingScrollDate = null) }

    /**
     * The search that found the album ends here: it was by album name, and kept open it would go on
     * slicing the photos inside by file name — the album "Beach" searched as "beach" opened empty.
     */
    fun openAlbum(album: AlbumUiModel) {
        albumFilter.value = LibraryFilter.ALL
        albumMediaType.value = MediaTypeFilter.ANY
        openAlbumState(album)
    }

    private fun openAlbumState(album: AlbumUiModel) = uiState.update {
        it.copy(section = LibrarySection.ALBUMS, selectedAlbum = album, selectedMonth = null, isSearching = false, query = "")
    }

    fun closeAlbum() = uiState.update { it.copy(selectedAlbum = null) }

    /** Puts the hidden albums in the grid for now; leaving the albums takes them out again. */
    fun revealHiddenAlbums() = uiState.update { it.copy(revealingHiddenAlbums = true) }

    /** Which of the open library's albums its albums grid leaves out, from now on. */
    fun hideAlbumsFromGrid(albumIds: Set<String>) {
        runCatching { configuration.setAlbumsHiddenFromGrid(configuration.selectedLibraryId.value, albumIds) }
            .onFailure { error -> uiState.update { it.copy(actionError = error.toUiText()) } }
    }

    fun refreshNavigation() {
        if (uiState.value.isLoadingNavigation) return
        uiState.update { it.copy(isLoadingNavigation = true, navigationError = null) }
        val sourceId = configuration.selectedLibraryId.value
        navigationJob = viewModelScope.launch {
            // Side by side: neither waits for the other, and the slower one sets the pace alone.
            val albumsRequest = async { runCatching { library.albums() } }
            val monthsRequest = async { runCatching { library.timeBuckets() } }
            val albums = albumsRequest.await()
            val months = monthsRequest.await()
            if (sourceId != configuration.selectedLibraryId.value) return@launch
            val refreshed = albums.getOrNull()?.map { it.toUiModel() }?.sortedWith(
                compareByDescending<AlbumUiModel> { it.endDate.orEmpty() }.thenBy { it.name.lowercase() },
            )
            uiState.update { current ->
                current.copy(
                    albums = refreshed ?: current.albums,
                    // The open album follows the list: photos moved out of it from the selection left
                    // its header counting them. One no longer listed has nothing left in it.
                    selectedAlbum = current.selectedAlbum?.let { open ->
                        if (refreshed == null || open.isPerson || open.placeAssetIds != null || open.isArchive) open
                        else refreshed.firstOrNull { it.id == open.id } ?: open.copy(assetCount = 0)
                    },
                    months = months.getOrNull()?.map { MonthUiModel(it.month, it.assetCount) } ?: current.months,
                    isLoadingNavigation = false,
                    // Albums first: a key without album.read has the timeline, and the albums section is
                    // where it has to say which permission is missing.
                    navigationError = (albums.exceptionOrNull() ?: months.exceptionOrNull())?.toUiText(Res.string.library_load_failed),
                )
            }
        }
    }

    fun disconnect() { viewModelScope.launch { configuration.clear() } }

    private companion object { const val SEARCH_DEBOUNCE_MS = 350L }

    private fun ImmichAlbum.toUiModel() = AlbumUiModel(
        id = id,
        name = name,
        description = description,
        thumbnailUrl = thumbnailAssetId?.let(library::thumbnailUrl),
        assetCount = assetCount,
        startDate = startDate,
        endDate = endDate,
        shared = shared,
        apiKey = thumbnailAssetId?.let(library::apiKey).orEmpty(),
        canEditContent = canEditContent,
        isOwned = isOwned,
        isFolder = isFolder,
    )
}

/** How close the map comes to a single photo's place. */
private const val PLACE_ZOOM = 15.0
