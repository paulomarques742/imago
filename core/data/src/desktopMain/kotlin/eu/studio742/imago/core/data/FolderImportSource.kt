package eu.studio742.imago.core.data

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.ptr.IntByReference
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A folder of the computer, a card in a reader or a disk. A folder on a volume is known by the
 * volume's serial number and its path inside it, so the same card is found again under another drive
 * letter, and another card in the same reader is not taken for it.
 */
class FolderImportSource(private val folder: File) : ImportSource {
    override val id: String = idOf(folder)

    /** What the screen calls it: the card's label and its drive, or the folder's name. */
    val name: String = nameOf(folder)

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) { folder.isDirectory }

    override suspend fun list(): List<ImportSourceFile> = list {}

    override suspend fun list(onFound: (Int) -> Unit): List<ImportSourceFile> = withContext(Dispatchers.IO) {
        walkImportSource(ROOT, onFound) { key ->
            val directory = if (key == ROOT) folder else File(folder, key)
            directory.listFiles().orEmpty().map { file ->
                val childKey = if (key == ROOT) file.name else "$key/${file.name}"
                SourceEntry(
                    key = childKey,
                    name = file.name,
                    mimeType = if (file.isDirectory) null else mimeTypeOf(file.name),
                    size = if (file.isDirectory) 0 else file.length(),
                    lastModifiedMillis = file.lastModified(),
                    isDirectory = file.isDirectory,
                )
            }
        }
    }

    override fun open(file: ImportSourceFile): InputStream {
        val target = File(folder, file.key)
        if (!target.isFile) throw FileNotFoundException("The file is no longer at the source.")
        return FileInputStream(target)
    }

    /** Only what is cheap to decode: a RAW or a video would be read whole for a tile. */
    override fun thumbnailModel(file: ImportSourceFile): Any? =
        File(folder, file.key).takeIf { file.fileName.substringAfterLast('.', "").lowercase() in THUMBNAIL_EXTENSIONS }

    companion object {
        private const val ROOT = ""
        private const val VOLUME_PREFIX = "volume:"
        private const val FOLDER_PREFIX = "folder:"

        fun idOf(folder: File): String {
            val absolute = folder.absoluteFile.toPath().normalize()
            val root = absolute.root ?: return FOLDER_PREFIX + absolute
            val serial = volumeSerial(root.toFile()) ?: return FOLDER_PREFIX + absolute
            val inside = root.relativize(absolute).joinToString("/")
            return VOLUME_PREFIX + "%08x".format(serial) + "/" + inside
        }

        /** The folder with [id], wherever its volume is mounted now; null when it is not there. */
        fun fromId(id: String): FolderImportSource? = when {
            id.startsWith(VOLUME_PREFIX) -> {
                val rest = id.removePrefix(VOLUME_PREFIX)
                val serial = rest.substringBefore('/').toLongOrNull(16)?.toInt()
                val inside = rest.substringAfter('/', "")
                File.listRoots().orEmpty()
                    .firstOrNull { serial != null && volumeSerial(it) == serial }
                    ?.let { root -> if (inside.isEmpty()) root else File(root, inside) }
                    ?.takeIf { it.isDirectory }
                    ?.let(::FolderImportSource)
            }
            id.startsWith(FOLDER_PREFIX) -> File(id.removePrefix(FOLDER_PREFIX)).takeIf { it.isDirectory }?.let(::FolderImportSource)
            else -> null
        }

        /**
         * Cards and disks plugged in now that hold a camera's `DCIM` folder. The system drive is left
         * out: a `DCIM` there is not a card.
         */
        fun cameraCards(): List<File> {
            val system = System.getenv("SystemDrive")?.let { File("$it\\").absolutePath }
            return File.listRoots().orEmpty().filter { root ->
                root.absolutePath != system && runCatching { File(root, "DCIM").isDirectory }.getOrDefault(false)
            }
        }

        fun nameOf(folder: File): String {
            val absolute = folder.absoluteFile
            if (absolute.parentFile != null) return absolute.name
            val drive = absolute.path.trimEnd('\\', '/')
            val label = volumeLabel(absolute)
            return if (label.isNullOrBlank()) drive else "$label ($drive)"
        }

        private fun volumeSerial(root: File): Int? = runCatching {
            val serial = IntByReference()
            val ok = Kernel32.INSTANCE.GetVolumeInformation(root.absolutePath, null, 0, serial, null, null, null, 0)
            if (ok) serial.value else null
        }.getOrNull()

        private fun volumeLabel(root: File): String? = runCatching {
            val label = CharArray(MAX_LABEL)
            val ok = Kernel32.INSTANCE.GetVolumeInformation(root.absolutePath, label, label.size, null, null, null, null, 0)
            if (ok) String(label).substringBefore('\u0000').trim() else null
        }.getOrNull()

        private const val MAX_LABEL = 261

        private fun mimeTypeOf(name: String): String? = when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "heic", "hif" -> "image/heic"
            "heif" -> "image/heif"
            "tif", "tiff" -> "image/tiff"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            else -> null
        }

        private val THUMBNAIL_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif")
    }
}
