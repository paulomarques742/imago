package eu.studio742.imago.core.data

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.mtp.MtpConstants
import android.mtp.MtpDevice
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A camera plugged in by cable, read over PTP or MTP. Nothing is written to it.
 *
 * One camera is opened once per process: the screen, the background scan and the import all read
 * through the same session, because a camera takes one session at a time.
 */
class CameraImportSource private constructor(
    private val usb: UsbManager,
    private val device: UsbDevice,
    private val mtp: MtpDevice,
    override val id: String,
) : ImportSource {
    /** What the camera calls itself, for the screen. */
    val name: String = nameOf(device)

    /** Each file's object handle by its path; handles are only good for this session. */
    private val handles = ConcurrentHashMap<String, Int>()
    private val folders = ConcurrentHashMap<String, Pair<Int, Int>>()
    @Volatile private var listed = false

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) { attached() }

    private fun attached(): Boolean =
        usb.deviceList.values.any { it.deviceName == device.deviceName } && runCatching { mtp.deviceInfo != null }.getOrDefault(false)

    override suspend fun list(): List<ImportSourceFile> = list {}

    override suspend fun list(onFound: (Int) -> Unit): List<ImportSourceFile> = withContext(Dispatchers.IO) { listNow(onFound) }

    @Synchronized
    private fun listNow(onFound: (Int) -> Unit = {}): List<ImportSourceFile> {
        val storages = mtp.storageIds ?: throw IOException("The camera did not list its storage.")
        handles.clear()
        folders.clear()
        // Paths, not handles, are the keys: a camera may number its files anew on every connection.
        var before = 0
        val files = storages.flatMap { storage ->
            val root = "%08x/".format(storage)
            folders[root] = storage to ROOT
            // A camera with two cards counts on from the first.
            walkImportSource(root, { onFound(before + it) }) { folder -> children(folder) }.also { before += it.size }
        }
        listed = true
        return files.sortedWith(compareBy<ImportSourceFile> { it.modifiedAt }.thenBy { it.fileName })
    }

    private fun children(folder: String): List<SourceEntry> {
        val (storage, parent) = folders[folder] ?: return emptyList()
        val found = mtp.getObjectHandles(storage, 0, parent) ?: throw IOException("The camera did not list a folder.")
        return found.toList().mapNotNull { handle ->
            val info = mtp.getObjectInfo(handle) ?: return@mapNotNull null
            val name = info.name?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val directory = info.format == MtpConstants.FORMAT_ASSOCIATION
            val key = if (directory) "$folder$name/" else "$folder$name"
            if (directory) folders[key] = storage to handle else handles[key] = handle
            // The time the camera wrote the photo, when it gives one; MTP times are local to the camera.
            val time = info.dateCreated.takeIf { it > 0 } ?: info.dateModified
            SourceEntry(
                key = key,
                name = name,
                mimeType = if (directory) null else mimeTypeOf(name),
                size = info.compressedSizeLong,
                lastModifiedMillis = time,
                isDirectory = directory,
            )
        }
    }

    private fun handleOf(key: String): Int? {
        if (!listed) runCatching { listNow() }
        return handles[key]
    }

    /**
     * The camera sends the file into a pipe while the import reads the other end, so it is never copied
     * whole first. A transfer cut short reaches the reader as an error, never as a shorter file.
     */
    override fun open(file: ImportSourceFile): InputStream {
        if (!attached()) throw IOException("The camera is no longer connected.")
        val handle = handleOf(file.key) ?: throw FileNotFoundException("The file is no longer on the camera.")
        val (read, write) = ParcelFileDescriptor.createReliablePipe()
        thread(name = "camera-read", isDaemon = true) {
            val sent = runCatching { mtp.importFile(handle, write) }.getOrDefault(false)
            if (sent) {
                runCatching { write.close() }
            } else {
                runCatching { write.closeWithError("The camera stopped sending the file.") }
            }
        }
        return ParcelFileDescriptor.AutoCloseInputStream(read)
    }

    /** Cameras keep a small JPEG of each photo and most videos; RAW files included. */
    override fun thumbnailModel(file: ImportSourceFile): Any? {
        val handle = handles[file.key] ?: return null
        return CameraThumbnail(id, file.key) { if (attached()) mtp.getThumbnail(handle) else null }
    }

    private fun close() {
        runCatching { mtp.close() }
    }

    companion object {
        private const val ROOT = -1

        /** Sessions open in this process, by the device's USB path. */
        private val sessions = ConcurrentHashMap<String, CameraImportSource>()

        /** A camera or a phone in PTP mode: the still image class, on the device or on one of its interfaces. */
        fun isCamera(device: UsbDevice): Boolean =
            device.deviceClass == UsbConstants.USB_CLASS_STILL_IMAGE ||
                (0 until device.interfaceCount).any { device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE }

        fun nameOf(device: UsbDevice): String {
            val maker = device.manufacturerName?.trim().orEmpty()
            val product = device.productName?.trim().orEmpty()
            // Most cameras repeat the maker in the product name.
            return when {
                product.isEmpty() -> maker
                maker.isEmpty() || product.startsWith(maker, ignoreCase = true) -> product
                else -> "$maker $product"
            }
        }

        /** The cameras plugged in now. */
        fun attached(context: Context): List<UsbDevice> =
            context.getSystemService(UsbManager::class.java)?.deviceList?.values.orEmpty().filter(::isCamera)

        /**
         * Opens [device] as a source; the app must already have the permission for it. Null when the
         * camera does not answer, or another app holds it.
         */
        fun open(context: Context, device: UsbDevice): CameraImportSource? {
            val usb = context.getSystemService(UsbManager::class.java) ?: return null
            sessions[device.deviceName]?.let { existing ->
                if (existing.attached()) return existing
                sessions.remove(device.deviceName)
                existing.close()
            }
            if (!usb.hasPermission(device)) return null
            val connection = try {
                usb.openDevice(device)
            } catch (refused: SecurityException) {
                null
            } ?: return null
            val mtp = MtpDevice(device)
            if (!mtp.open(connection)) {
                connection.close()
                LocalDiagnostics.failure(DiagnosticArea.IMPORT, IOException("camera session"), DiagnosticOperation.IMPORT_READ)
                return null
            }
            val info = mtp.deviceInfo
            if (info == null) {
                mtp.close()
                return null
            }
            val source = CameraImportSource(usb, device, mtp, cameraSourceId(device.vendorId, device.productId, info.serialNumber))
            return sessions.putIfAbsent(device.deviceName, source)?.also { source.close() } ?: source
        }

        /** The camera with [id], if it is plugged in and the app may use it; null otherwise. */
        fun fromId(context: Context, id: String): CameraImportSource? {
            val (vendor, product) = cameraModelOf(id) ?: return null
            val usb = context.getSystemService(UsbManager::class.java) ?: return null
            return attached(context)
                .filter { it.vendorId == vendor && it.productId == product && usb.hasPermission(it) }
                .firstNotNullOfOrNull { device -> open(context, device)?.takeIf { it.id == id } }
        }

        private fun mimeTypeOf(name: String): String? =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
    }
}
