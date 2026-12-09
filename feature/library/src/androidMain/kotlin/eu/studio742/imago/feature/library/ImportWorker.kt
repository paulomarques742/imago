package eu.studio742.imago.feature.library

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.DeviceImporter
import eu.studio742.imago.core.data.MediaStoreImportWriter
import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import eu.studio742.imago.core.data.CameraImportSource
import eu.studio742.imago.core.data.DocumentTreeImportSource
import eu.studio742.imago.core.data.ImportHistory
import eu.studio742.imago.core.data.ImportQueue
import eu.studio742.imago.core.data.ImportRun
import eu.studio742.imago.core.data.ImportSource
import eu.studio742.imago.core.data.ImportState
import eu.studio742.imago.core.data.ImportSummary
import eu.studio742.imago.core.data.MediaImporter
import eu.studio742.imago.core.designsystem.i18n.appString
import eu.studio742.imago.core.designsystem.i18n.resolveNow
import eu.studio742.imago.core.designsystem.i18n.toUiText
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.feature.library.resources.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.getPluralString

/**
 * Takes an import from a camera, a card or a disk to Immich or into the device's photos, with the app
 * closed.
 *
 * Nothing it does gives a file up: with the network or the server down it tries again with growing
 * waits; files too large for the address in use wait for Wi-Fi, when the home network may answer; a
 * source that was unplugged waits for the person to plug it back. The import's folder stays until the
 * person dismisses its summary.
 */
class ImportWorker(appContext: Context, parameters: WorkerParameters) : CoroutineWorker(appContext, parameters) {
    override suspend fun doWork(): Result {
        val directory = inputData.getString(KEY_DIRECTORY)?.let(::File) ?: return Result.failure()
        // Two runs of the same import — a retry and a resume, say — never work on it at once.
        return lockOf(directory).withLock { work(directory) }
    }

    private suspend fun work(directory: File): Result {
        val queue = ImportQueue.open(directory) ?: return Result.failure()
        if (queue.summary.unsettled == 0 || queue.isPaused) return Result.success()
        val entryPoint = EntryPointAccessors.fromApplication(applicationContext, ImportEntryPoint::class.java)
        toDevice = queue.batch.libraryId == DEVICE_LIBRARY_ID
        val libraryName = if (toDevice) appString(Res.string.library_import_this_device)
            else entryPoint.configuration().source(queue.batch.libraryId).name
        progressId = PROGRESS_NOTIFICATION_BASE + notificationSlot(directory)
        pauseAction = NotificationCompat.Action(0, appString(Res.string.library_import_pause), control(applicationContext, directory, ImportControlReceiver.PAUSE))
        title = appString(Res.string.library_import_sending, libraryName)
        channel = appString(Res.string.library_import_channel)
        showProgress(queue.summary)

        val source = sourceFor(applicationContext, queue.batch.sourceId)
        val onProgress: suspend (ImportSummary) -> Unit = { summary ->
            setProgress(workDataOf(KEY_ON_SERVER to summary.onServer, KEY_TOTAL to summary.total))
            showProgress(summary)
        }
        val run = if (toDevice) {
            val device = entryPoint.deviceLibrary()
            DeviceImporter(MediaStoreImportWriter(applicationContext.contentResolver), stacker = device::stackImported).run(queue, source, onProgress)
        } else {
            entryPoint.importer().run(queue, source, onProgress)
        }

        val report = run.report(libraryName, toDevice)
        val lines = report.lines.map { it.resolveNow() } +
            listOfNotNull((run as? ImportRun.Stopped)?.cause?.toUiText(Res.string.library_import_stopped, DiagnosticArea.IMPORT, DiagnosticOperation.IMPORT_UPLOAD)?.resolveNow())
        notifyResult(directory, appString(report.title), lines.joinToString("\n"))

        return when (run) {
            is ImportRun.Finished -> Result.success()
            // A key, a permission or the library: the person has to act, and the import stays for them.
            is ImportRun.Stopped -> Result.failure()
            is ImportRun.Unfinished -> {
                val retrying = run.cause != null || run.summary.anyOf(ImportState.FAILED_RETRYING, ImportState.HASHED, ImportState.SENT)
                when {
                    retrying -> Result.retry()
                    run.summary.anyOf(ImportState.WAITING_DIRECT_ROUTE) -> {
                        enqueueOnWifi(applicationContext, directory)
                        Result.success()
                    }
                    // Waiting for the source or for space: plugging it back or opening the import resumes it.
                    else -> Result.success()
                }
            }
        }
    }

    private var progressId = PROGRESS_NOTIFICATION_BASE
    private var pauseAction: NotificationCompat.Action? = null
    private var toDevice = false
    private lateinit var title: String
    private lateinit var channel: String

    /**
     * Puts the work in the foreground. Started from the background, Android 12+ may refuse; the import
     * goes on anyway, and if the system stops it, the next run resumes from the manifest.
     */
    private suspend fun showProgress(summary: ImportSummary) {
        val progress = if (toDevice) Res.plurals.library_import_progress_device else Res.plurals.library_import_progress
        val overall = getPluralString(progress, summary.total, summary.onServer, summary.total)
        val activity = summary.activity
        // The step at hand first: «0 of 40 on the server» alone, while copying, looks like nothing is happening.
        val text = activity?.line(toDevice)?.resolveNow() ?: overall
        val fraction = activity?.fraction ?: summary.onServer.toFloat() / summary.total.coerceAtLeast(1)
        val indeterminate = if (activity != null) activity.fraction == null else summary.onServer == 0
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(if (toDevice) android.R.drawable.stat_sys_download else android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(text)
            .apply { if (activity != null && !toDevice) setSubText(overall) }
            .setProgress(PROGRESS_MAX, (fraction * PROGRESS_MAX).toInt(), indeterminate)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .apply { pauseAction?.let(::addAction) }
            .build()
        notifications()
        try {
            setForeground(ForegroundInfo(progressId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC))
        } catch (refused: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException is an IllegalStateException.
        }
    }

    private fun notifications(): NotificationManager =
        applicationContext.getSystemService(NotificationManager::class.java).also {
            it.createNotificationChannel(NotificationChannel(CHANNEL_ID, channel, NotificationManager.IMPORTANCE_LOW))
        }

    private fun notifyResult(directory: File, title: String, text: String) {
        val manager = notifications()
        if (!manager.areNotificationsEnabled()) return
        val open = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)
            ?.let { PendingIntent.getActivity(applicationContext, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(if (toDevice) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_sys_upload_done)
            .setContentTitle(title)
            .setContentText(text.substringBefore('\n'))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // One per import: each pass replaces what the last one said about it.
        manager.notify(RESULT_NOTIFICATION_BASE + notificationSlot(directory), notification)
    }

    companion object {
        const val KEY_DIRECTORY = "directory"
        const val KEY_ON_SERVER = "onServer"
        const val KEY_TOTAL = "total"
        private const val CHANNEL_ID = "imports"
        private const val PROGRESS_NOTIFICATION_BASE = 0x7430000
        private const val PROGRESS_MAX = 1000
        private const val RESULT_NOTIFICATION_BASE = 0x7440000

        private val locks = ConcurrentHashMap<String, Mutex>()
        private fun lockOf(directory: File) = locks.getOrPut(directory.absolutePath) { Mutex() }

        /** Where imports live, one folder each. */
        fun root(context: Context): File = File(context.filesDir, "imports")

        /** Starts or resumes the import in [directory] now, if it is not already running. */
        fun enqueue(context: Context, directory: File) {
            // Into the device's own photos no network is needed: on a plane, it runs all the same.
            val network = if (ImportQueue.open(directory)?.batch?.libraryId == DEVICE_LIBRARY_ID) NetworkType.NOT_REQUIRED else NetworkType.CONNECTED
            val request = OneTimeWorkRequestBuilder<ImportWorker>()
                .setInputData(workDataOf(KEY_DIRECTORY to directory.absolutePath))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(workName(directory), ExistingWorkPolicy.KEEP, request)
        }

        /**
         * Resumes every import that still has files to take — at start-up, or when a source comes back.
         * A paused one stays paused: only the person resumes it.
         */
        fun resumeAll(context: Context) {
            root(context).listFiles().orEmpty()
                .filter { directory -> ImportQueue.open(directory)?.let { it.summary.unsettled > 0 && !it.isPaused } == true }
                .forEach { enqueue(context, it) }
        }

        /** The person paused the import: the work stops now, and the notification says how to resume. */
        suspend fun pause(context: Context, directory: File) {
            val queue = ImportQueue.open(directory) ?: return
            queue.pause()
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(workName(directory))
                cancelUniqueWork("${workName(directory)}-wifi")
            }
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (!manager.areNotificationsEnabled()) return
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, appString(Res.string.library_import_channel), NotificationManager.IMPORTANCE_LOW))
            val toDevice = queue.batch.libraryId == DEVICE_LIBRARY_ID
            val progress = if (toDevice) Res.plurals.library_import_progress_device else Res.plurals.library_import_progress
            val summary = queue.summary
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_pause)
                .setContentTitle(appString(Res.string.library_import_paused))
                .setContentText(getPluralString(progress, summary.total, summary.onServer, summary.total))
                .addAction(0, appString(Res.string.library_import_resume), control(context, directory, ImportControlReceiver.RESUME))
                .build()
            manager.notify(RESULT_NOTIFICATION_BASE + notificationSlot(directory), notification)
        }

        /**
         * The person cancelled the import. Marked paused first, so nothing starts it again while its
         * work winds down; forgotten only once that work has let go of it, or it would write into a
         * folder that is gone.
         */
        suspend fun cancel(context: Context, directory: File) {
            ImportQueue.open(directory)?.pause() ?: return
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(workName(directory))
                cancelUniqueWork("${workName(directory)}-wifi")
            }
            lockOf(directory).withLock {
                ImportQueue.open(directory)?.let { ImportHistory(root(context)).archive(it) } ?: directory.deleteRecursively()
            }
            context.getSystemService(NotificationManager::class.java)?.apply {
                cancel(RESULT_NOTIFICATION_BASE + notificationSlot(directory))
                cancel(PROGRESS_NOTIFICATION_BASE + notificationSlot(directory))
            }
        }

        /** The person resumed the import, or started it: it runs now. */
        fun resume(context: Context, directory: File) {
            ImportQueue.open(directory)?.resume()
            context.getSystemService(NotificationManager::class.java)?.cancel(RESULT_NOTIFICATION_BASE + notificationSlot(directory))
            enqueue(context, directory)
        }

        private fun control(context: Context, directory: File, action: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            notificationSlot(directory) * 2 + if (action == ImportControlReceiver.PAUSE) 0 else 1,
            Intent(context, ImportControlReceiver::class.java).setAction(action).putExtra(KEY_DIRECTORY, directory.absolutePath),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /**
         * Large files wait for an address that takes them, usually the home network. Wi-Fi is when it
         * may answer; the delay keeps a hotel's Wi-Fi from waking the import in a loop.
         */
        private fun enqueueOnWifi(context: Context, directory: File) {
            val request = OneTimeWorkRequestBuilder<ImportWorker>()
                .setInputData(workDataOf(KEY_DIRECTORY to directory.absolutePath))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("${workName(directory)}-wifi", ExistingWorkPolicy.REPLACE, request)
        }

        private fun workName(directory: File) = "import-${directory.name}"

        /** Each import with its own notifications: two imports at once do not write over each other. */
        private fun notificationSlot(directory: File) = directory.name.hashCode() and 0xFFFF

        /** The source an import came from, from the id in its manifest; null when it cannot be reached now. */
        fun sourceFor(context: Context, id: String): ImportSource? =
            DocumentTreeImportSource.fromId(context.contentResolver, id) ?: CameraImportSource.fromId(context, id)
    }
}

private fun ImportSummary.anyOf(vararg states: ImportState) = states.any { count(it) > 0 }

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ImportEntryPoint {
    fun configuration(): ConfigurationRepository
    fun importer(): MediaImporter
    fun deviceLibrary(): eu.studio742.imago.core.data.DeviceLibraryRepository
}
