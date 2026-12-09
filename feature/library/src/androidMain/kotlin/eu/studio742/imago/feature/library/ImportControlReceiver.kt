package eu.studio742.imago.feature.library

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** «Pause» and «Resume» in an import's notification, with the app closed. */
class ImportControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val directory = intent.getStringExtra(ImportWorker.KEY_DIRECTORY)?.let(::File) ?: return
        // Only the app's own imports: the extra comes from its own notification, but is checked all the same.
        if (directory.parentFile?.canonicalPath != ImportWorker.root(context).canonicalPath) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    PAUSE -> ImportWorker.pause(context.applicationContext, directory)
                    RESUME -> ImportWorker.resume(context.applicationContext, directory)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val PAUSE = "eu.studio742.imago.import.PAUSE"
        const val RESUME = "eu.studio742.imago.import.RESUME"
    }
}
