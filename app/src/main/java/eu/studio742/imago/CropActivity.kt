package eu.studio742.imago

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import eu.studio742.imago.core.designsystem.ImagoTheme
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.LocalAppearanceSettings
import eu.studio742.imago.core.designsystem.i18n.LocalLanguageSettings
import eu.studio742.imago.core.designsystem.i18n.ProvideAppLanguage
import eu.studio742.imago.core.model.CropRect
import eu.studio742.imago.feature.editor.CropForOtherAppScreen
import eu.studio742.imago.feature.library.OpenFailedScreen
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Another app asking for a photo to be cropped (`com.android.camera.action.CROP`): a contacts app
 * after a photo was picked for a contact, a launcher for a wallpaper. The photo comes in by `Uri`, the
 * crop goes back to where the app asked (`EXTRA_OUTPUT`), or, when it gave nowhere, to a file of ours
 * it can read, or as a small bitmap in the result when it wants `return-data`.
 */
@AndroidEntryPoint
class CropActivity : ComponentActivity() {
    @Inject lateinit var languageSettings: AndroidLanguageSettings
    @Inject lateinit var appearanceSettings: AndroidAppearanceSettings

    private sealed interface Stage {
        data object Loading : Stage
        data object Failed : Stage
        data class Ready(val preview: ImageBitmap) : Stage
    }

    private val stage = mutableStateOf<Stage>(Stage.Loading)
    private val request by lazy { CropRequest.read { key -> intent.extras?.get(key) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        languageSettings.refresh()
        val source = intent.data
        if (source == null) stage.value = Stage.Failed else load(source)
        val caller = callingActivity?.packageName?.let { name ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString() }.getOrNull()
        }
        setContent {
            val preference by languageSettings.preference.collectAsState()
            val systemLocale = LocalConfiguration.current.locales[0]
            CompositionLocalProvider(LocalLanguageSettings provides languageSettings, LocalAppearanceSettings provides appearanceSettings) {
                ProvideAppLanguage(preference, systemLocale) {
                    ImagoTheme {
                        when (val current = stage.value) {
                            Stage.Loading -> Box(Modifier.fillMaxSize().background(ImagoUi.colors.workspace))
                            Stage.Failed -> OpenFailedScreen(onClose = ::cancel)
                            is Stage.Ready -> CropForOtherAppScreen(
                                image = current.preview,
                                ratio = request.ratio,
                                caller = caller,
                                onDone = { crop -> deliver(source!!, crop) },
                                onCancel = ::cancel,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun cancel() {
        setResult(RESULT_CANCELED)
        finish()
    }

    /** The photo at screen size, upright, to frame on. */
    private fun load(source: Uri) {
        lifecycleScope.launch {
            val preview = withContext(Dispatchers.IO) {
                runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, source)) { decoder, info, _ ->
                        val side = max(info.size.width, info.size.height)
                        var sample = 1
                        while (side / (sample * 2) >= PREVIEW_SIDE) sample *= 2
                        decoder.setTargetSampleSize(sample)
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                }.getOrNull()
            }
            stage.value = if (preview == null) Stage.Failed else Stage.Ready(preview.asImageBitmap())
        }
    }

    private suspend fun deliver(source: Uri, crop: CropRect) {
        val output = IntentCompat.getParcelableExtra(intent, MediaStore.EXTRA_OUTPUT, Uri::class.java)
        val inResult = output == null && request.returnData
        val result = withContext(Dispatchers.IO) {
            val cropped = decodeCrop(source, crop, inResult)
            when {
                output != null -> {
                    write(cropped, output)
                    Intent().setData(output)
                }
                inResult -> Intent().putExtra("data", cropped)
                else -> {
                    // The same folder as the photos handed over by picking, emptied on the next pick.
                    val folder = File(cacheDir, "picked").apply { mkdirs() }
                    val file = File(folder, "IMAGO-crop.${extension()}")
                    file.outputStream().use { compress(cropped, it) }
                    Intent()
                        .setData(FileProvider.getUriForFile(this@CropActivity, "$packageName.share", file))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
        setResult(RESULT_OK, result)
        finish()
    }

    /** The crop, from the photo decoded only as large as the output needs. */
    private fun decodeCrop(source: Uri, crop: CropRect, inResult: Boolean): Bitmap {
        val full = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, source)) { decoder, info, _ ->
            // The crop is in the upright photo's terms; the header may give the size as stored, on its side.
            val upright = (stage.value as? Stage.Ready)?.preview?.let { it.width >= it.height } ?: true
            val (width, height) = info.size.width to info.size.height
            val turned = (width >= height) != upright && width != height
            decoder.setTargetSampleSize(
                if (turned) cropSampleSize(height, width, crop, request) else cropSampleSize(width, height, crop, request),
            )
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val (left, top, width, height) = cropPixels(full.width, full.height, crop).toList()
        val (outWidth, outHeight) = cropOutputSize(width, height, request, inResult)
        val cut = Bitmap.createBitmap(full, left, top, width, height)
        if (cut !== full) full.recycle()
        if (cut.width == outWidth && cut.height == outHeight) return cut
        return Bitmap.createScaledBitmap(cut, outWidth, outHeight, true).also { if (it !== cut) cut.recycle() }
    }

    private fun write(bitmap: Bitmap, output: Uri) {
        val stream = runCatching { contentResolver.openOutputStream(output, "wt") }.getOrNull()
            ?: contentResolver.openOutputStream(output)
            ?: throw IOException("No stream for the crop's output")
        stream.use { compress(bitmap, it) }
    }

    private fun compress(bitmap: Bitmap, stream: java.io.OutputStream) {
        val format = when (request.format) {
            CropFormat.JPEG -> Bitmap.CompressFormat.JPEG
            CropFormat.PNG -> Bitmap.CompressFormat.PNG
            CropFormat.WEBP -> Bitmap.CompressFormat.WEBP_LOSSY
        }
        if (!bitmap.compress(format, OUTPUT_QUALITY, stream)) throw IOException("The crop could not be encoded")
    }

    private fun extension() = when (request.format) {
        CropFormat.JPEG -> "jpg"
        CropFormat.PNG -> "png"
        CropFormat.WEBP -> "webp"
    }

    private companion object {
        /** Enough for a tablet's screen without holding the full photo in memory while framing. */
        const val PREVIEW_SIDE = 2048
        const val OUTPUT_QUALITY = 95
    }
}
