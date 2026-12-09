package eu.studio742.imago.feature.library

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.studio742.imago.core.data.DesktopDataGraph
import eu.studio742.imago.core.data.FolderImportSource
import eu.studio742.imago.core.data.ImportHistory
import eu.studio742.imago.core.data.ImportQueue
import eu.studio742.imago.core.data.ImportRun
import eu.studio742.imago.core.data.importScanner
import eu.studio742.imago.core.data.ImportSource
import eu.studio742.imago.core.data.ImportState
import eu.studio742.imago.core.data.LocalDesktopDataGraph
import eu.studio742.imago.core.data.mediaImporter
import eu.studio742.imago.core.data.importUploadLimit
import eu.studio742.imago.core.designsystem.ImagoRadii
import eu.studio742.imago.core.designsystem.ImagoSpacing
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.NativeDialogs
import eu.studio742.imago.feature.library.resources.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

actual val importAvailable: Boolean = true

/** On the computer, imports go to a server; copying a card to a folder is what the file manager does. */
actual val importToDeviceAvailable: Boolean = false

/**
 * The imports of this computer, run while the app is open: there is no WorkManager here. The same
 * passes as on Android, with the same waits — growing ones when the network or the server fails, a
 * long one when large files wait for an address that takes them. Closing the app stops them; opening
 * it again resumes them from their manifests.
 */
class DesktopImports private constructor(private val graph: DesktopDataGraph) {
    val root: File = graph.root.resolve("imports").toFile()
    val importer = graph.mediaImporter()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = ConcurrentHashMap<String, Job>()

    /** Starts or resumes the import in [directory]; a paused one is resumed. */
    fun start(directory: File) {
        ImportQueue.open(directory)?.resume()
        launch(directory)
    }

    fun pause(directory: File) {
        ImportQueue.open(directory)?.pause()
        running.remove(directory.absolutePath)?.cancel()
    }

    /** Stops the import in [directory], waits for its pass to let go, and forgets it. */
    suspend fun cancel(directory: File) {
        ImportQueue.open(directory)?.pause() ?: return
        running.remove(directory.absolutePath)?.cancelAndJoin()
        ImportQueue.open(directory)?.let { ImportHistory(root).archive(it) } ?: directory.deleteRecursively()
    }

    /** At start-up: every import with files left that the person did not pause. */
    fun resumeAll() {
        root.listFiles().orEmpty()
            .filter { directory -> ImportQueue.open(directory)?.let { it.summary.unsettled > 0 && !it.isPaused } == true }
            .forEach(::launch)
    }

    private fun launch(directory: File) {
        val key = directory.absolutePath
        if (running[key]?.isActive == true) return
        running[key] = scope.launch {
            try {
                work(directory)
            } finally {
                running.remove(key, coroutineContext[Job])
            }
        }
    }

    private suspend fun work(directory: File) {
        var attempt = 0
        while (scope.isActive) {
            val queue = ImportQueue.open(directory) ?: return
            if (queue.isPaused || queue.summary.unsettled == 0) return
            val run = importer.run(queue, FolderImportSource.fromId(queue.batch.sourceId))
            if (run !is ImportRun.Unfinished) return
            val summary = run.summary
            val retrying = run.cause != null ||
                listOf(ImportState.FAILED_RETRYING, ImportState.HASHED, ImportState.SENT).any { summary.count(it) > 0 }
            when {
                retrying -> {
                    delay(RETRY_FIRST_MS shl attempt.coerceAtMost(RETRY_DOUBLINGS))
                    attempt++
                }
                // The home network may answer later: asked again now and then.
                summary.count(ImportState.WAITING_DIRECT_ROUTE) > 0 -> delay(DIRECT_ROUTE_WAIT_MS)
                // Waiting for the card or for space: plugging it back or opening the import resumes it.
                else -> return
            }
        }
    }

    companion object {
        private const val RETRY_FIRST_MS = 60_000L
        private const val RETRY_DOUBLINGS = 6
        private const val DIRECT_ROUTE_WAIT_MS = 15 * 60_000L

        private val instances = ConcurrentHashMap<String, DesktopImports>()

        fun of(graph: DesktopDataGraph): DesktopImports = instances.getOrPut(graph.root.toString()) { DesktopImports(graph) }
    }
}

private class DesktopImportHost(private val imports: DesktopImports) : ImportHost {
    override val root: File get() = imports.root
    override fun start(directory: File) = imports.start(directory)
    override fun pause(directory: File) = imports.pause(directory)
    override suspend fun cancel(directory: File) = imports.cancel(directory)
    override fun freeSpace(): Long = root.apply { mkdirs() }.usableSpace
    override fun sourceFor(id: String): ImportSource? = FolderImportSource.fromId(id)
    override suspend fun restoreTrashed(directory: File): Int =
        ImportQueue.open(directory)?.let { imports.importer.restoreTrashed(it) } ?: 0
}

@Composable
actual fun importViewModel(): ImportViewModel {
    val graph = LocalDesktopDataGraph.current
    return viewModel {
        ImportViewModel(
            graph.configuration,
            graph.library,
            graph.importScanner(),
            DesktopImportHost(DesktopImports.of(graph)),
            ::importUploadLimit,
        )
    }
}

/** The Windows folder dialog: a card in a reader, a disk, or any folder. */
@Composable
actual fun rememberImportSourcePicker(onPicked: (ImportSource) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return {
        scope.launch {
            val folder = NativeDialogs.pickFolder() ?: return@launch
            picked(withContext(Dispatchers.IO) { FolderImportSource(folder.toFile()) })
        }
    }
}

/** On the computer, the cards plugged in with a camera's `DCIM` folder, offered as cameras are on Android. */
@Composable
actual fun rememberImportCameras(onOpened: (ImportSource) -> Unit, onFailed: () -> Unit): ImportCameras {
    val cards = rememberCameraCards()
    val opened by rememberUpdatedState(onOpened)
    val failed by rememberUpdatedState(onFailed)
    val scope = rememberCoroutineScope()
    return ImportCameras(cards.map { ImportCamera(it.absolutePath, FolderImportSource.nameOf(it)) }) { camera ->
        scope.launch {
            val source = withContext(Dispatchers.IO) { File(camera.id).takeIf { it.isDirectory }?.let(::FolderImportSource) }
            if (source != null) opened(source) else failed()
        }
    }
}

/** The cards plugged in now, looked at every few seconds: Windows tells a window of a new drive only through its message loop. */
@Composable
private fun rememberCameraCards(): List<File> {
    var cards by remember { mutableStateOf(emptyList<File>()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            cards = withContext(Dispatchers.IO) { FolderImportSource.cameraCards() }
            delay(CARD_POLL_MS)
        }
    }
    return cards
}

private const val CARD_POLL_MS = 2_000L

/**
 * Offers the import when a card with photos is put in while the app is open. Only a card that arrives:
 * one already in when the app opened is not offered again, and a refused one not until it comes back.
 */
@Composable
fun ImportCardOffer(modifier: Modifier = Modifier, onImport: (ImportSource) -> Unit) {
    var known by remember { mutableStateOf<Set<String>?>(null) }
    var offered by remember { mutableStateOf<File?>(null) }
    val import by rememberUpdatedState(onImport)
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (isActive) {
            val now = withContext(Dispatchers.IO) { FolderImportSource.cameraCards() }
            val paths = now.map { it.absolutePath }.toSet()
            val before = known
            if (before != null) {
                now.firstOrNull { it.absolutePath !in before }?.let { offered = it }
            }
            if (offered != null && offered!!.absolutePath !in paths) offered = null
            known = paths
            delay(CARD_POLL_MS)
        }
    }
    val card = offered ?: return
    Row(
        modifier.padding(ImagoSpacing.Lg).widthIn(max = 420.dp)
            .clip(RoundedCornerShape(ImagoRadii.Small)).background(ImagoUi.colors.elevated)
            .padding(ImagoSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.SdCard, contentDescription = null, tint = ImagoUi.colors.emphasis)
        Column(Modifier.weight(1f).padding(horizontal = ImagoSpacing.Md)) {
            Text(
                stringResource(Res.string.library_import_card_inserted, FolderImportSource.nameOf(card)),
                color = ImagoUi.colors.text,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        TextButton(onClick = { offered = null }) {
            Text(stringResource(Res.string.library_import_not_now), color = ImagoUi.colors.secondaryText)
        }
        TextButton(onClick = {
            offered = null
            scope.launch { import(withContext(Dispatchers.IO) { FolderImportSource(card) }) }
        }) {
            Text(stringResource(Res.string.library_import), color = ImagoUi.colors.emphasis)
        }
    }
}
