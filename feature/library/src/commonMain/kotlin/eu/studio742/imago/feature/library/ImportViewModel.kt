package eu.studio742.imago.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.ImportDestination
import eu.studio742.imago.core.data.ImportHistory
import eu.studio742.imago.core.data.ImportMode
import eu.studio742.imago.core.data.ImportQueue
import eu.studio742.imago.core.data.ImportScanner
import eu.studio742.imago.core.data.ImportSource
import eu.studio742.imago.core.data.ImportSourceFile
import eu.studio742.imago.core.data.ImportSummary
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.designsystem.i18n.toUiText
import eu.studio742.imago.core.data.LibraryRepository
import eu.studio742.imago.core.model.ImmichAlbum
import eu.studio742.imago.feature.library.resources.*
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What each platform does for an import: where imports live, how one starts, and the space left. */
interface ImportHost {
    val root: File

    /** Hands the import in [directory] to the background work; from here on it is its owner. A paused one resumes. */
    fun start(directory: File)

    /** Stops the import in [directory] until [start]: nothing resumes it by itself, not even the app starting. */
    fun pause(directory: File)

    /**
     * Stops the import in [directory] for good once its pass has let go of it, and forgets it: what is
     * on the server stays there and counts for the marks of the next choice; the copies go.
     */
    suspend fun cancel(directory: File)

    /** Takes out of the server's trash the files the import in [directory] found there; how many. */
    suspend fun restoreTrashed(directory: File): Int

    /** The space left where imports copy their files. */
    fun freeSpace(): Long

    /** The source an open import came from, when it can be reached now. */
    fun sourceFor(id: String): ImportSource?
}

/** One file of the source, as the choice shows it. */
data class ImportFileUi(
    val file: ImportSourceFile,
    val day: LocalDate,
    /** The server has it: an earlier import confirmed it, or the scan found it by SHA-1. */
    val onServer: Boolean,
    val selected: Boolean,
)

/** An import that is not closed yet: running, waiting, or finished with its summary unseen. */
data class OpenImport(val directory: File, val summary: ImportSummary, val libraryName: String, val toDevice: Boolean = false)

sealed interface ImportStage {
    /** The imports not yet closed, and choosing a source for a new one. */
    data object Start : ImportStage
    data object Listing : ImportStage
    data object Choosing : ImportStage
}

sealed interface DestinationChoice {
    data object Library : DestinationChoice
    data class Album(val album: ImmichAlbum) : DestinationChoice
    data class NewAlbum(val name: String) : DestinationChoice
}

data class ImportUiState(
    val libraryId: String = "",
    val libraryName: String = "",
    val stage: ImportStage = ImportStage.Start,
    val open: List<OpenImport> = emptyList(),
    val files: List<ImportFileUi> = emptyList(),
    /** Photos and videos found so far while the source is listed. */
    val found: Int = 0,
    /** The grid shows the latest day first. */
    val newestFirst: Boolean = false,
    /** Files read so far for the marks, out of all of them. */
    val scanned: Int = 0,
    val scanning: Boolean = false,
    val destination: DestinationChoice = DestinationChoice.Library,
    val albums: List<ImmichAlbum> = emptyList(),
    val mode: ImportMode = ImportMode.COPY_FIRST,
    /** The person chose the mode; the proposal from the free space no longer moves it. */
    val modeChosen: Boolean = false,
    val freeSpace: Long = 0,
    /** How many of the chosen files are too large for every address of the library known now. */
    val largeForAddresses: Int = 0,
    val error: UiText? = null,
) {
    /** Into this device's own photos, not to a server: nothing to compare by SHA-1, and no mode to choose. */
    val toDevice: Boolean get() = libraryId == eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
    val selected: List<ImportFileUi> get() = files.filter { it.selected }
    val selectedBytes: Long get() = selected.sumOf { it.file.size }
    val newCount: Int get() = files.count { !it.onServer }
    val copyFits: Boolean get() = selectedBytes + COPY_RESERVE <= freeSpace

    companion object {
        /** The same room the import leaves free on the device. */
        const val COPY_RESERVE = 512L * 1024 * 1024
    }
}

/**
 * The import screen: the imports not yet closed, choosing a source, choosing its files, and where and
 * how they go. The import itself runs in the background ([ImportHost.start]); this only follows it.
 */
open class ImportViewModel(
    private val configuration: ConfigurationRepository,
    private val library: LibraryRepository,
    private val scanner: ImportScanner,
    private val host: ImportHost,
    /** The largest file an address takes, when something in front of it limits that. */
    private val uploadLimit: (String) -> Long?,
) : ViewModel() {
    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    private var source: ImportSource? = null
    private var scan: Job? = null
    private val scannedFiles = mutableMapOf<String, eu.studio742.imago.core.data.ScannedFile>()
    private var watching: Job? = null

    fun open(libraryId: String) {
        val library = configuration.source(libraryId)
        _state.update { it.copy(libraryId = libraryId, libraryName = library.name) }
        watchOpenImports()
    }

    /** Follows the open imports of this library from their manifests, which the background work writes. */
    private fun watchOpenImports() {
        watching?.cancel()
        watching = viewModelScope.launch {
            while (isActive) {
                val libraryId = _state.value.libraryId
                val open = withContext(Dispatchers.IO) {
                    host.root.listFiles().orEmpty()
                        .mapNotNull { ImportQueue.open(it) }
                        .filter { it.batch.libraryId == libraryId }
                        .sortedBy { it.directory.lastModified() }
                        .map { OpenImport(it.directory, it.summary, _state.value.libraryName, _state.value.toDevice) }
                }
                _state.update { it.copy(open = open) }
                delay(WATCH_INTERVAL_MS)
            }
        }
    }

    /** Resumes an open import: after plugging the source back, or once the network is back. */
    fun resume(import: OpenImport) = host.start(import.directory)

    /** The files the import found in the server's trash come back, and the import goes on with them. */
    fun restoreTrashed(import: OpenImport) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { host.restoreTrashed(import.directory) }
                host.start(import.directory)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(error = error.toUiText(
                        Res.string.library_import_restore_failed,
                        eu.studio742.imago.core.model.diagnostics.DiagnosticArea.IMPORT,
                        eu.studio742.imago.core.model.diagnostics.DiagnosticOperation.IMPORT_RESTORE,
                    ))
                }
            }
        }
    }

    fun pause(import: OpenImport) {
        viewModelScope.launch(Dispatchers.IO) { host.pause(import.directory) }
    }

    /** The person gave the import up; it leaves the list once its work has stopped. */
    fun cancel(import: OpenImport) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { host.cancel(import.directory) }
            _state.update { state -> state.copy(open = state.open.filterNot { it.directory == import.directory }) }
        }
    }

    /** Closes an import's summary; what it put on the server is kept for the marks of the next choice. */
    fun close(import: OpenImport) {
        viewModelScope.launch(Dispatchers.IO) {
            ImportQueue.open(import.directory)?.let { ImportHistory(host.root).archive(it) }
            _state.update { state -> state.copy(open = state.open.filterNot { it.directory == import.directory }) }
        }
    }

    /** A source was chosen: its files are listed, marked from earlier imports, and read for better marks. */
    fun choose(picked: ImportSource) {
        scan?.cancel()
        scannedFiles.clear()
        source = picked
        _state.update { it.copy(stage = ImportStage.Listing, error = null, files = emptyList(), scanned = 0, found = 0) }
        viewModelScope.launch {
            val listed = try {
                withContext(Dispatchers.IO) { picked.list { found -> _state.update { it.copy(found = found) } } }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(stage = ImportStage.Start, error = error.toUiText(
                    Res.string.library_import_list_failed,
                    eu.studio742.imago.core.model.diagnostics.DiagnosticArea.IMPORT,
                    eu.studio742.imago.core.model.diagnostics.DiagnosticOperation.IMPORT_READ,
                )) }
                return@launch
            }
            val known = withContext(Dispatchers.IO) { ImportHistory(host.root).knownOnServer(_state.value.libraryId, picked.id, listed) }
            val zone = ZoneId.systemDefault()
            val files = listed.map { file ->
                val onServer = file.key in known
                ImportFileUi(file, dayOf(file, zone), onServer = onServer, selected = !onServer)
            }
            _state.update { it.copy(stage = ImportStage.Choosing, files = files, freeSpace = host.freeSpace()) }
            refresh()
            loadAlbums()
            // On the device there is no server to ask; what earlier imports put there marks the choice.
            if (!_state.value.toDevice) startScan(picked, listed.filterNot { it.key in known })
        }
    }

    private fun startScan(picked: ImportSource, files: List<ImportSourceFile>) {
        if (files.isEmpty()) return
        _state.update { it.copy(scanning = true) }
        scan = viewModelScope.launch {
            try {
                scanner.scan(_state.value.libraryId, picked, files) { batch ->
                    scannedFiles += batch
                    val onServer = batch.filterValues { it.onServer }.keys
                    _state.update { state ->
                        state.copy(
                            scanned = state.scanned + batch.size,
                            // A file the scan found on the server leaves the choice; the person may put it back.
                            files = state.files.map { if (it.file.key in onServer) it.copy(onServer = true, selected = false) else it },
                        )
                    }
                    refresh()
                }
            } finally {
                _state.update { it.copy(scanning = false) }
            }
        }
    }

    private fun loadAlbums() {
        viewModelScope.launch {
            val albums = runCatching {
                library.albumsOf(_state.value.libraryId).filter { it.canEditContent }.sortedBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
            _state.update { it.copy(albums = albums) }
        }
    }

    fun toggle(key: String) = select { files -> files.map { if (it.file.key == key) it.copy(selected = !it.selected) else it } }

    /** A day's files all chosen, or all left out if they already were. */
    fun toggleDay(day: LocalDate) = select { files ->
        val all = files.filter { it.day == day }.all { it.selected }
        files.map { if (it.day == day) it.copy(selected = !all) else it }
    }

    /** Everything new chosen, and only that: what an import is usually for. */
    fun selectNew() = select { files -> files.map { it.copy(selected = !it.onServer) } }

    fun selectNone() = select { files -> files.map { it.copy(selected = false) } }

    private fun select(change: (List<ImportFileUi>) -> List<ImportFileUi>) {
        _state.update { it.copy(files = change(it.files)) }
        refresh()
    }

    fun setNewestFirst(newestFirst: Boolean) = _state.update { it.copy(newestFirst = newestFirst) }

    fun setDestination(destination: DestinationChoice) = _state.update { it.copy(destination = destination) }

    fun setMode(mode: ImportMode) = _state.update { it.copy(mode = mode, modeChosen = true) }

    /** The mode the free space allows, unless the person chose; and the files no address takes now. */
    private fun refresh() {
        val library = configuration.source(_state.value.libraryId)
        _state.update { state ->
            val limits = library.serverUrls.map(uploadLimit)
            // Only when every address is limited: one without a limit takes anything once it answers.
            val ceiling = if (limits.isNotEmpty() && limits.all { it != null }) limits.maxOf { it!! } else null
            state.copy(
                // Into the device the copy is the import itself, read once from the source.
                mode = when {
                    state.toDevice -> ImportMode.DIRECT
                    state.modeChosen -> state.mode
                    state.copyFits -> ImportMode.COPY_FIRST
                    else -> ImportMode.DIRECT
                },
                largeForAddresses = ceiling?.let { limit -> state.selected.count { it.file.size > limit } } ?: 0,
            )
        }
    }

    /** Starts the import of what is chosen; the screen goes back to the list of open imports. */
    fun start() {
        val state = _state.value
        val picked = source ?: return
        if (state.selected.isEmpty()) return
        scan?.cancel()
        viewModelScope.launch {
            val destination = when (val choice = state.destination) {
                DestinationChoice.Library -> ImportDestination.Library
                // The album list names albums for the whole app; the import speaks to the library itself.
                is DestinationChoice.Album -> ImportDestination.Album(localAlbumId(choice.album.id))
                is DestinationChoice.NewAlbum -> ImportDestination.NewAlbum(choice.name.trim().ifEmpty { newAlbumName(state.selected) })
            }
            val queue = withContext(Dispatchers.IO) {
                ImportQueue.begin(host.root, state.libraryId, picked.id, state.mode, destination, state.selected.map { it.file }, scannedFiles.toMap())
            }
            host.start(queue.directory)
            source = null
            _state.update { it.copy(stage = ImportStage.Start, files = emptyList(), scanned = 0, destination = DestinationChoice.Library, modeChosen = false) }
            watchOpenImports()
        }
    }

    /** Back from the choice to the list of imports, without starting anything. */
    fun cancelChoice() {
        scan?.cancel()
        source = null
        _state.update { it.copy(stage = ImportStage.Start, files = emptyList(), scanned = 0) }
    }

    /** A camera plugged in that could not be opened: refused, or held by another app. */
    fun cameraUnavailable() = _state.update {
        it.copy(error = eu.studio742.imago.core.designsystem.i18n.uiText(Res.string.library_import_camera_failed))
    }

    fun consumeError() = _state.update { it.copy(error = null) }

    /** What the grid shows small for [file], or null for an icon. */
    fun thumbnailOf(file: ImportSourceFile): Any? = source?.thumbnailModel(file)

    override fun onCleared() {
        scan?.cancel()
        watching?.cancel()
    }

    companion object {
        private const val WATCH_INTERVAL_MS = 1_000L

        fun dayOf(file: ImportSourceFile, zone: ZoneId): LocalDate =
            runCatching { Instant.parse(file.capturedAt).atZone(zone).toLocalDate() }.getOrDefault(LocalDate.MIN)

        /** The library's own id of an album, as the album list gives it: with its library or without. */
        internal fun localAlbumId(id: String): String =
            runCatching { eu.studio742.imago.core.model.AssetReference.parse(id).localId }.getOrDefault(id)

        /** The days of the chosen files, as the proposed name of a new album: one day, or the first and last. */
        fun newAlbumName(files: List<ImportFileUi>): String {
            val days = files.map { it.day }.filter { it != LocalDate.MIN }
            if (days.isEmpty()) return ""
            val first = days.min()
            val last = days.max()
            return if (first == last) first.toString() else "$first – $last"
        }
    }
}
