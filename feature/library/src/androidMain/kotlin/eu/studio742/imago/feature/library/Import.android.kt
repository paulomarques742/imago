package eu.studio742.imago.feature.library

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eu.studio742.imago.core.data.CameraImportSource
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.DocumentTreeImportSource
import eu.studio742.imago.core.data.ImportScanner
import eu.studio742.imago.core.data.ImportSource
import eu.studio742.imago.core.data.importUploadLimit
import eu.studio742.imago.core.data.LibraryRepository
import java.io.File
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

actual val importAvailable: Boolean = true

actual val importToDeviceAvailable: Boolean = true

/** Imports live in the app's own storage and run in [ImportWorker], which outlives the screen. */
class AndroidImportHost @Inject constructor(
    @ApplicationContext private val context: Context,
    private val importer: eu.studio742.imago.core.data.MediaImporter,
) : ImportHost {
    override val root: File get() = ImportWorker.root(context)
    override fun start(directory: File) = ImportWorker.resume(context, directory)
    override suspend fun restoreTrashed(directory: File): Int =
        eu.studio742.imago.core.data.ImportQueue.open(directory)?.let { importer.restoreTrashed(it) } ?: 0
    override fun pause(directory: File) = kotlinx.coroutines.runBlocking { ImportWorker.pause(context, directory) }
    override suspend fun cancel(directory: File) = ImportWorker.cancel(context, directory)
    override fun freeSpace(): Long = root.apply { mkdirs() }.usableSpace
    override fun sourceFor(id: String): ImportSource? = ImportWorker.sourceFor(context, id)
}

@HiltViewModel
class HiltImportViewModel @Inject constructor(
    configuration: ConfigurationRepository,
    library: LibraryRepository,
    scanner: ImportScanner,
    host: AndroidImportHost,
) : ImportViewModel(configuration, library, scanner, host, ::importUploadLimit)

@Composable
actual fun importViewModel(): ImportViewModel = hiltViewModel<HiltImportViewModel>()

/**
 * The system's folder picker: a card in a reader, a USB disk, or any folder. The permission is kept,
 * so an import that waits can read the same folder again after the app restarts.
 */
@Composable
actual fun rememberImportSourcePicker(onPicked: (ImportSource) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            DocumentTreeImportSource.keepPermission(resolver, tree)
            onPicked(DocumentTreeImportSource(resolver, tree))
        }
    }
    return { launcher.launch(null) }
}

/**
 * The cameras plugged in by cable, followed as they come and go. A camera chosen here, and not from the
 * system's prompt when it was plugged in, needs the permission asked first.
 */
@Composable
actual fun rememberImportCameras(onOpened: (ImportSource) -> Unit, onFailed: () -> Unit): ImportCameras {
    val context = LocalContext.current.applicationContext
    var devices by remember { mutableStateOf(CameraImportSource.attached(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(received: Context, intent: Intent) {
                devices = CameraImportSource.attached(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        devices = CameraImportSource.attached(context)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val scope = rememberCoroutineScope()
    val opened by rememberUpdatedState(onOpened)
    val failed by rememberUpdatedState(onFailed)
    return ImportCameras(devices.map { ImportCamera(it.deviceName, CameraImportSource.nameOf(it)) }) { camera ->
        val device = devices.firstOrNull { it.deviceName == camera.id } ?: return@ImportCameras
        scope.launch {
            val source = if (usbPermission(context, device)) {
                withContext(Dispatchers.IO) { CameraImportSource.open(context, device) }
            } else {
                null
            }
            if (source != null) opened(source) else failed()
        }
    }
}

/** Whether the app may use [device], asking the person when it has not been allowed yet. */
private suspend fun usbPermission(context: Context, device: UsbDevice): Boolean {
    val usb = context.getSystemService(UsbManager::class.java) ?: return false
    if (usb.hasPermission(device)) return true
    val action = "${context.packageName}.CAMERA_PERMISSION"
    return suspendCancellableCoroutine { continuation ->
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(received: Context, intent: Intent) {
                runCatching { context.unregisterReceiver(this) }
                if (continuation.isActive) continuation.resume(intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        continuation.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
        // Mutable: the system adds the device and the answer to it.
        val answer = PendingIntent.getBroadcast(
            context, 0, Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        usb.requestPermission(device, answer)
    }
}
