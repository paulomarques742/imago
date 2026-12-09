package eu.studio742.imago.core.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A file as a camera, a card or a disk lists it. */
@Serializable
data class ImportSourceFile(
    /** What the source needs to open the file again: a document id, an object handle, a path. */
    val key: String,
    val fileName: String,
    val mimeType: String,
    val size: Long,
    /** When the photo was taken, ISO-8601. */
    val capturedAt: String,
    /** When the file last changed at the source, ISO-8601. */
    val modifiedAt: String,
)

/** Where an import reads from. Each kind of source — folder, camera over USB — implements it. */
interface ImportSource {
    /** The same for the same card, disk or camera from one connection to the next. */
    val id: String

    suspend fun isAvailable(): Boolean

    suspend fun list(): List<ImportSourceFile>

    /**
     * The same list, telling [onFound] how many photos and videos it has found so far, while it walks.
     * A large card over USB takes a while, and the count shows it is moving.
     */
    suspend fun list(onFound: (Int) -> Unit): List<ImportSourceFile> = list()

    /** Opens [file] for reading. Throws an [IOException] when the source is gone. */
    fun open(file: ImportSourceFile): InputStream

    /**
     * What the image loader takes to show [file] small, or null to show an icon instead. Only for
     * what is cheap to decode: a RAW or a video would be read whole, over USB, for a tile.
     */
    fun thumbnailModel(file: ImportSourceFile): Any? = null
}

@Serializable
enum class ImportMode {
    /** Everything is copied to the device first, so the source can be unplugged early. */
    COPY_FIRST,

    /** Read from the source while uploading: no space used, but the source stays plugged in. */
    DIRECT,
}

@Serializable
enum class ImportState {
    /** Chosen and not yet read. */
    PENDING,

    /** The SHA-1 is known; in [ImportMode.COPY_FIRST] the copy is on the device. */
    HASHED,

    /** Was being sent when the manifest was last written. A pass that finds it asks the server again. */
    UPLOADING,

    /** The server took it; waiting for the server to confirm it by checksum. */
    SENT,

    /** Too large for the address in use; waits for one that takes it. */
    WAITING_DIRECT_ROUTE,

    /** The source is not connected. */
    WAITING_SOURCE,

    /** Failed, and is tried again on the next pass. */
    FAILED_RETRYING,

    /** The server has it, but in its trash. Waits for the person to restore it. */
    IN_SERVER_TRASH,

    /** The server already had it before this import sent it. */
    ALREADY_ON_SERVER,

    /** Sent by this import and confirmed by checksum. */
    CONFIRMED,

    /** The server does not take this format. */
    UNSUPPORTED,
    ;

    val isOnServer: Boolean get() = this == CONFIRMED || this == ALREADY_ON_SERVER

    /** Nothing more for the import to do with it. */
    val isSettled: Boolean get() = isOnServer || this == UNSUPPORTED
}

@Serializable
data class ImportItem(
    val file: ImportSourceFile,
    val state: ImportState = ImportState.PENDING,
    /** The SHA-1, in lowercase hexadecimal, once read. */
    val sha1: String? = null,
    /** The name of the copy inside the import's folder, in [ImportMode.COPY_FIRST]. */
    val localCopy: String? = null,
    /** The asset on the server, once it is there. */
    val assetId: String? = null,
    /** Failed passes, to space out the next ones. */
    val attempts: Int = 0,
    /** The addresses that answered 413 to this file; it is not sent through them again. */
    val refusedBy: List<String> = emptyList(),
    /** Already put in the import's album. */
    val inAlbum: Boolean = false,
    /** A RAW or a JPEG of a pair, already stacked with the other. */
    val stacked: Boolean = false,
)

/** Where the files of an import go, besides the library. */
@Serializable
sealed interface ImportDestination {
    /** Only the library's timeline. */
    @Serializable
    @kotlinx.serialization.SerialName("library")
    data object Library : ImportDestination

    @Serializable
    @kotlinx.serialization.SerialName("album")
    data class Album(val albumId: String) : ImportDestination

    /** An album the import creates with its first files; [albumId] once it exists. */
    @Serializable
    @kotlinx.serialization.SerialName("new-album")
    data class NewAlbum(val name: String, val albumId: String? = null) : ImportDestination
}

/** Why the files of an import could not all go into its album. They are in the library regardless. */
@Serializable
enum class ImportAlbumProblem { MISSING_PERMISSION, ALBUM_GONE, FAILED }

/** Why the RAW and JPEG pairs of an import were not all stacked. The files are on the server regardless. */
@Serializable
enum class ImportStackProblem { MISSING_PERMISSION, FAILED }

@Serializable
data class ImportBatch(
    val libraryId: String,
    val sourceId: String,
    val mode: ImportMode,
    val items: List<ImportItem>,
    val destination: ImportDestination = ImportDestination.Library,
    val albumProblem: ImportAlbumProblem? = null,
    val stackProblem: ImportStackProblem? = null,
)

/** What a running pass is doing now, step by step: what the screen and the notification show. */
@Serializable
enum class ImportPhase {
    /** Copying from the source into the import's folder, or into the device's photos. */
    COPYING,

    /** Reading from the source for the SHA-1, in [ImportMode.DIRECT]. */
    READING,

    /** Asking the server which files it already has. */
    CHECKING,

    SENDING,

    /** Asking the server, by checksum, whether what was sent arrived. */
    CONFIRMING,

    /** The album and the RAW+JPEG stacks. */
    FINISHING,
}

/**
 * The step a running pass is at: [done] of the [total] files of this step, and how far into the file
 * at hand. [total] is zero for steps that are a single request.
 */
@Serializable
data class ImportActivity(
    val phase: ImportPhase,
    val done: Int = 0,
    val total: Int = 0,
    val fileBytes: Long = 0,
    val fileSize: Long = 0,
) {
    /** How far this step is, from 0 to 1; null when it cannot be told. */
    val fraction: Float?
        get() {
            if (total <= 0) return null
            val file = if (fileSize > 0) (fileBytes.toDouble() / fileSize).coerceIn(0.0, 1.0) else 0.0
            return ((done + file) / total).toFloat().coerceIn(0f, 1f)
        }
}

data class ImportSummary(
    val counts: Map<ImportState, Int>,
    val albumProblem: ImportAlbumProblem? = null,
    val stackProblem: ImportStackProblem? = null,
    /** The person paused it: nothing runs until they resume it. */
    val paused: Boolean = false,
    /** What a pass is doing now; null when none is running. */
    val activity: ImportActivity? = null,
) {
    val total: Int get() = counts.values.sum()
    fun count(state: ImportState): Int = counts[state] ?: 0
    val onServer: Int get() = count(ImportState.CONFIRMED) + count(ImportState.ALREADY_ON_SERVER)
    val unsettled: Int get() = counts.filterKeys { !it.isSettled }.values.sum()

    /**
     * Every file of the import is on the server. Only then may anyone be told the card can be
     * formatted: a file the server refused as a format is not on it either.
     */
    val safeToFormat: Boolean get() = total > 0 && onServer == total
}

/**
 * An import from a camera, a card or a disk, halfway or not yet started.
 *
 * It lives in a folder of its own: the manifest and, in [ImportMode.COPY_FIRST], the copies. The
 * manifest is rewritten on every change of state, so a process killed at any point loses nothing: a
 * file leaves the import only when the server has it, refuses its format, or the person takes it out.
 */
class ImportQueue private constructor(val directory: File, batch: ImportBatch, activity: ImportActivity? = null) {
    var batch: ImportBatch = batch
        private set

    val items: List<ImportItem> get() = batch.items

    /**
     * What the pass running on this import is doing. Kept beside the manifest, and not in it, so the
     * screen — which opens the import afresh every second — sees it while the background work runs.
     */
    var activity: ImportActivity? = activity
        private set

    private var activityWritten = 0L

    val summary: ImportSummary
        get() = ImportSummary(
            batch.items.groupingBy { it.state }.eachCount(), batch.albumProblem, batch.stackProblem, isPaused,
            activity.takeUnless { isPaused },
        )

    /**
     * The pass says what it is doing. Written at most every so often while only the bytes of a file
     * move; at once when the step or the file changes. Null when the pass ends.
     */
    fun report(activity: ImportActivity?) {
        val previous = this.activity
        this.activity = activity
        val file = File(directory, ACTIVITY)
        if (activity == null) {
            file.delete()
            return
        }
        val now = System.currentTimeMillis()
        val onlyBytes = previous != null && previous.copy(fileBytes = activity.fileBytes) == activity
        if (onlyBytes && now - activityWritten < ACTIVITY_INTERVAL_MS) return
        activityWritten = now
        // A report that cannot be written loses only what the screen shows; the import goes on.
        runCatching { writeAtomically(directory, ACTIVITY, json.encodeToString(ImportActivity.serializer(), activity)) }
    }

    /**
     * Paused by the person. A mark beside the manifest and not in it: the background work rewrites the
     * manifest from what it holds, and would write a pause made meanwhile away.
     */
    val isPaused: Boolean get() = File(directory, PAUSED).exists()

    fun pause() {
        File(directory, PAUSED).createNewFile()
    }

    fun resume() {
        File(directory, PAUSED).delete()
    }

    fun copyOf(item: ImportItem): File? = item.localCopy?.let { File(copies, it) }

    internal fun update(index: Int, change: (ImportItem) -> ImportItem) {
        val before = batch.items[index]
        val after = change(before)
        // The copy goes only once the server has the file or will never take it.
        val dropCopy = after.state.isSettled && after.localCopy != null
        batch = batch.copy(items = batch.items.toMutableList().also { it[index] = if (dropCopy) after.copy(localCopy = null) else after })
        write(directory, batch)
        if (dropCopy) File(copies, after.localCopy!!).delete()
    }

    /**
     * Forgets which addresses refused files as too large, for when the person raised the limit of
     * their proxy: the next pass tries them again.
     */
    fun forgetRefusals() {
        batch = batch.copy(items = batch.items.map { it.copy(refusedBy = emptyList()) })
        write(directory, batch)
    }

    internal fun updateBatch(change: (ImportBatch) -> ImportBatch) {
        batch = change(batch)
        write(directory, batch)
    }

    /** The person takes a file out of the import; its copy goes with it. */
    fun withdraw(index: Int) {
        val item = batch.items[index]
        batch = batch.copy(items = batch.items.filterIndexed { i, _ -> i != index })
        write(directory, batch)
        item.localCopy?.let { File(copies, it).delete() }
    }

    fun discard() {
        directory.deleteRecursively()
    }

    internal val copies: File get() = File(directory, COPIES).apply { mkdirs() }

    companion object {
        const val MANIFEST = "import.json"
        private const val COPIES = "copies"
        private const val PAUSED = "paused"
        private const val ACTIVITY = "activity.json"
        private const val ACTIVITY_INTERVAL_MS = 400L

        /**
         * A report older than this is from a pass that is no longer running: the process was killed
         * before it could take it away. A running pass rewrites it far more often.
         */
        private const val ACTIVITY_STALE_MS = 60_000L
        private val json = Json { ignoreUnknownKeys = true }

        fun create(directory: File, batch: ImportBatch): ImportQueue {
            directory.mkdirs()
            write(directory, batch)
            return ImportQueue(directory, batch)
        }

        /**
         * A new import of [files] in a folder of its own under [root]. A file already read for the
         * marks of the choice ([scanned]) does not need reading again for its SHA-1 when it is sent
         * from the source; a copy is read anyway, and its SHA-1 taken as it is copied.
         */
        fun begin(
            root: File,
            libraryId: String,
            sourceId: String,
            mode: ImportMode,
            destination: ImportDestination,
            files: List<ImportSourceFile>,
            scanned: Map<String, ScannedFile> = emptyMap(),
        ): ImportQueue {
            val items = files.map { file ->
                val sha1 = scanned[file.key]?.sha1?.takeIf { mode == ImportMode.DIRECT }
                if (sha1 != null) ImportItem(file, state = ImportState.HASHED, sha1 = sha1) else ImportItem(file)
            }
            return create(File(root, java.util.UUID.randomUUID().toString()), ImportBatch(libraryId, sourceId, mode, items, destination))
        }

        /** Null if the folder no longer exists or the manifest cannot be read. */
        fun open(directory: File): ImportQueue? {
            val manifest = File(directory, MANIFEST).takeIf { it.isFile } ?: return null
            val batch = runCatching { json.decodeFromString<ImportBatch>(manifest.readText()) }.getOrNull() ?: return null
            return ImportQueue(directory, batch, readActivity(directory))
        }

        private fun readActivity(directory: File): ImportActivity? {
            val file = File(directory, ACTIVITY).takeIf { it.isFile } ?: return null
            if (System.currentTimeMillis() - file.lastModified() > ACTIVITY_STALE_MS) return null
            return runCatching { json.decodeFromString<ImportActivity>(file.readText()) }.getOrNull()
        }

        private fun write(directory: File, batch: ImportBatch) =
            writeAtomically(directory, MANIFEST, json.encodeToString(ImportBatch.serializer(), batch))

        private fun writeAtomically(directory: File, name: String, text: String) {
            // Written alongside and swapped: a process killed halfway does not leave a cut file.
            val temporary = File(directory, "$name.tmp")
            temporary.writeText(text)
            // Replaced in one step: deleting first would leave a moment with no file at all.
            java.nio.file.Files.move(
                temporary.toPath(),
                File(directory, name).toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            )
        }
    }
}
