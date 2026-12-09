package eu.studio742.imago.desktop

import androidx.compose.material3.Surface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.filter
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.fillMaxSize
import eu.studio742.imago.core.composition.CompositionBackground
import eu.studio742.imago.core.composition.CompositionElement
import eu.studio742.imago.core.composition.CompositionFonts
import eu.studio742.imago.core.composition.CompositionPage
import eu.studio742.imago.core.composition.CompositionProject
import eu.studio742.imago.core.composition.ElementTransform
import eu.studio742.imago.core.composition.FrameStyle
import eu.studio742.imago.core.composition.NormalizedRect
import eu.studio742.imago.core.data.DesktopDataGraph
import eu.studio742.imago.core.data.LocalDesktopDataGraph
import eu.studio742.imago.core.designsystem.ImagoColors
import eu.studio742.imago.core.designsystem.ImagoDarkPalette
import eu.studio742.imago.core.designsystem.ImagoLightPalette
import eu.studio742.imago.core.designsystem.ImagoTheme
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.designsystem.LocalAppearanceSettings
import eu.studio742.imago.desktop.platform.DesktopAppearanceSettings
import eu.studio742.imago.core.designsystem.i18n.AppSyncTexts
import eu.studio742.imago.core.designsystem.i18n.LocalLanguageSettings
import eu.studio742.imago.core.designsystem.i18n.LanguagePreference
import eu.studio742.imago.core.designsystem.i18n.ProvideAppLanguage
import eu.studio742.imago.core.sync.SyncEngine
import eu.studio742.imago.desktop.platform.AppPaths
import eu.studio742.imago.desktop.platform.DesktopLanguageSettings
import eu.studio742.imago.desktop.platform.WindowsSecretStore
import eu.studio742.imago.desktop.sync.DesktopAccount
import eu.studio742.imago.feature.account.LocalAccountRepository
import eu.studio742.imago.feature.account.LocalSyncEngine
import eu.studio742.imago.feature.shell.ImagoApp
import eu.studio742.imago.feature.shell.shellViewModel
import java.io.File
import java.nio.file.Path
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Assume
import org.junit.Test

/**
 * The app's real screens at a phone's size, for the promotional videos: the shared interface, the
 * same one the phone shows, rendered off screen and driven through its semantics, frame by frame.
 *
 * It only runs when asked: `-Pimago.capture.out=<folder>` (where the frames go),
 * `-Pimago.capture.photos=<folder>` (the library) and `-Pimago.capture.profile=<folder>` (a throwaway
 * data folder, never the person's own).
 */
@OptIn(ExperimentalTestApi::class)
class PhoneScreensCapture {
    private val out = System.getProperty("imago.capture.out")?.let(::File)
    private val photos = System.getProperty("imago.capture.photos")?.let { Path.of(it) }
    private val profile = System.getProperty("imago.capture.profile")?.let { Path.of(it) }
    /**
     * A `.env` file with `IMMICH_URL` and `IMMICH_API_KEY`: the run connects to that server and shows
     * its library instead of the folder. Read from the file so the key never goes on a command line.
     */
    private val immichEnv = System.getProperty("imago.capture.immichEnv")?.let(::File)

    /** Which scenes to make (`scroll,edit,compose`); all of them when not given. */
    private val scenes = System.getProperty("imago.capture.scenes")?.split(",")?.map(String::trim)

    private fun wants(scene: String) = scenes == null || scene in scenes

    /** The shell, for the store's import scene, which opens a folder the way a card that comes in does. */
    private var shellRef: eu.studio742.imago.feature.shell.ShellViewModel? = null

    /** Where the buoy is dragged from and to, read from the screen when the drag starts. */
    private var arrangeDrag = Offset.Zero to Offset.Zero

    /**
     * `-Pimago.capture.swap=<photo>=<other>` puts another photo of the library in one photo's place in
     * the montage: the launch video's carousel has the coast photo where reel 07 has the harbour.
     */
    private val montagePlaces: Map<String, Place> by lazy {
        val swap = System.getProperty("imago.capture.swap")?.split("=")
        if (swap == null) MONTAGE else MONTAGE.entries.associate { (name, place) -> (if (name == swap[0]) swap[1] else name) to place }
    }

    /** `en` (the default) or `pt`: the app's language for the whole run, for the website's captures. */
    private val language = System.getProperty("imago.capture.language") ?: "en"

    /** `phone` (the default), `tablet` or `site`: the window's size and density. */
    private val device = Device.valueOf((System.getProperty("imago.capture.device") ?: "phone").uppercase())

    @Test
    fun `the phone's screens, frame by frame`() {
        Assume.assumeTrue("needs -Pimago.capture.out, .photos and .profile", out != null && photos != null && profile != null)
        Locale.setDefault(Locale.ENGLISH)
        out!!.mkdirs()
        val paths = AppPaths(profile!!)
        val graph = DesktopDataGraph(paths.root)
        runBlocking { graph.folders.addFolder(photos!!) }
        immichEnv?.let { file ->
            val env = file.readLines().filter { "=" in it && !it.startsWith("#") }
                .associate { it.substringBefore("=").trim() to it.substringAfter("=").trim().trim('"') }
            runBlocking { graph.configuration.saveLibrary(null, "Home", env.getValue("IMMICH_URL"), env.getValue("IMMICH_API_KEY")) }
            graph.configuration.selectLibrary(graph.configuration.libraries.value.first { !it.isDevice }.id)
        }
        graph.configuration.completeWelcome()
        val languageSettings = DesktopLanguageSettings(paths.root.resolve("language"))
        languageSettings.choose(if (language == "pt") LanguagePreference.PORTUGUESE else LanguagePreference.SYSTEM)
        val secrets = WindowsSecretStore(paths.secrets)
        val backend = DesktopAccount.backend(secrets)
        val account = DesktopAccount.create(paths, secrets, graph, backend = backend)
        val sync = SyncEngine(
            graph.database, backend, graph.contentHashes,
            deviceId = { account.currentDeviceId },
            deviceName = { account.deviceName.value },
            texts = AppSyncTexts,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )

        // The models for Subject, Sky and Background and for the composer's cut-out, from the same
        // bucket as the app, kept in the throwaway profile.
        val generatedMaskTools = eu.studio742.imago.feature.editor.GeneratedMaskTools(
            eu.studio742.imago.core.ml.HttpModelSource(
                paths.root.resolve("ml-models").toFile(),
                DesktopAccount.bundledSettings().url.trimEnd('/') + "/storage/v1/object/public/ml-models/",
                okhttp3.OkHttpClient(),
            ),
        )
        val batchEditing = eu.studio742.imago.feature.editor.desktopBatchEditing(graph, generatedMaskTools)

        // What a window gives its screens, and a test does not: an owner for the ViewModels and a
        // lifecycle that is already in the foreground.
        val owner = object : ViewModelStoreOwner, LifecycleOwner {
            override val viewModelStore = ViewModelStore()
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        }
        runDesktopComposeUiTest(width = device.widthPx, height = device.heightPx) {
            setContent {
                CompositionLocalProvider(
                    LocalViewModelStoreOwner provides owner,
                    LocalLifecycleOwner provides owner,
                    LocalDensity provides Density(device.density),
                    LocalDesktopDataGraph provides graph,
                    eu.studio742.imago.feature.editor.LocalRecipeLinks provides account.recipeLinks,
                    eu.studio742.imago.feature.editor.LocalRecipeGallery provides account.recipeGallery,
                    eu.studio742.imago.feature.editor.LocalGeneratedMaskTools provides generatedMaskTools,
                    eu.studio742.imago.feature.library.LocalBatchEditing provides batchEditing,
                    LocalAccountRepository provides account,
                    LocalSyncEngine provides sync,
                    LocalLanguageSettings provides languageSettings,
                    LocalAppearanceSettings provides DesktopAppearanceSettings(profile!!.resolve("appearance")),
                ) {
                    val captureLanguage by languageSettings.preference.collectAsState()
                    ProvideAppLanguage(captureLanguage, Locale.ENGLISH) {
                        ImagoTheme(if (System.getProperty("imago.capture.theme") == "light") ImagoLightPalette else ImagoDarkPalette) {
                            val shell = shellViewModel()
                            shellRef = shell
                            Surface(Modifier.fillMaxSize(), color = ImagoUi.colors.background) {
                                ImagoApp(shell, syncIndicator = null)
                            }
                        }
                    }
                }
            }
            settle(3_000)
            val skip = app("shell", "shell_news_skip")
            if (onAllNodesWithText(skip).fetchSemanticsNodes().isNotEmpty()) onNodeWithText(skip).performClick()
            settle(4_000)
            shot("01-library")

            if (wants("settings")) {
                onNodeWithContentDescription("More options").performClick()
                onNodeWithText("Settings").performClick()
                settle(500)
                onNodeWithText("Preferences").assertIsDisplayed()
                onNodeWithText("Contact support").assertDoesNotExist()
                onNodeWithText("Add Immich server").assertDoesNotExist()
                shot("settings-00-collapsed")
                onNodeWithText("Preferences").performClick()
                onAllNodesWithText("System")[1].performClick()
                onNodeWithText("English").performClick()
                settle(500)
                org.junit.Assert.assertEquals(LanguagePreference.ENGLISH, languageSettings.preference.value)
                shot("settings-01-top-en")
                runOnIdle { languageSettings.choose(LanguagePreference.PORTUGUESE) }
                settle(500)
                shot("settings-02-top-pt")
                runOnIdle { languageSettings.choose(LanguagePreference.ENGLISH) }
                settle(500)
                onNodeWithText("Libraries").performScrollTo()
                onNodeWithText("Libraries").performClick()
                shot("settings-03-libraries")
                onNodeWithText("Add Immich server").performScrollTo().performClick()
                onNodeWithText("Verify and save").performScrollTo().assertIsDisplayed()
                shot("settings-04-add-server")
                onNodeWithText("Cancel").performClick()
                onNodeWithText("Support and diagnostics").performScrollTo().performClick()
                onNodeWithText("Contact support").performScrollTo().performClick()
                onNodeWithText("Briefly describe the problem").assertIsDisplayed()
                shot("settings-05-support-dialog")
                onNodeWithText("Cancel").performClick()
                onNodeWithText("New forum topic").performScrollTo().performClick()
                settle(500)
                onNodeWithText("Title (3–120 characters)").performScrollTo().performTextReplacement("A community question")
                onNodeWithText("Message (up to 5000 characters)").performScrollTo().performTextReplacement("How do you organise your edits in IMAGO?")
                onNodeWithText("Public name (up to 40 characters)").performScrollTo().performTextReplacement("Community tester")
                shot("community-00-form-en")
                onNodeWithText("Review post").performClick()
                onNodeWithText("Publish").assertIsDisplayed()
                onNodeWithText("A community question").assertIsDisplayed()
                shot("community-01-review-en")
                onNodeWithText("Edit").performClick()
                onNodeWithText("Cancel").performClick()
                runOnIdle { languageSettings.choose(LanguagePreference.PORTUGUESE) }
                settle(500)
                onNodeWithText("Suporte e diagnóstico").performScrollTo().performClick()
                onNodeWithText("Novo tópico no fórum").performScrollTo().performClick()
                settle(500)
                onNodeWithText("Título (3–120 caracteres)").performScrollTo().performTextReplacement("Uma dúvida da comunidade")
                onNodeWithText("Mensagem (até 5000 caracteres)").performScrollTo().performTextReplacement("Como organizam as vossas edições no IMAGO?")
                onNodeWithText("Nome público (até 40 caracteres)").performScrollTo().performTextReplacement("Pessoa de teste")
                onNodeWithText("Rever publicação").performClick()
                onNodeWithText("Publicar").assertIsDisplayed()
                shot("community-02-review-pt")
                onNodeWithText("Editar").performClick()
                shot("community-03-form-pt")
                onNodeWithText("Cancelar").performClick()
                runOnIdle { languageSettings.choose(LanguagePreference.ENGLISH) }
                settle(500)
                onNodeWithText("About").performScrollTo()
                shot("settings-06-bottom-en")
                runOnIdle { languageSettings.choose(LanguagePreference.PORTUGUESE) }
                settle(500)
                shot("settings-07-bottom-pt")
                runOnIdle { languageSettings.choose(LanguagePreference.ENGLISH) }
                settle(500)
                onNodeWithContentDescription("Back").performClick()
            }

            val screen = onAllNodes(isRoot())[0]
            if (wants("scroll")) {
                // The library scrolling under a finger: a slow drag that stops before the end of the
                // photos, then the release.
                clip("02-scroll", frames = 60) { frame ->
                    when {
                        frame == 0 -> screen.performTouchInput { down(Offset(width * 0.5f, height * 0.8f)) }
                        frame < 45 -> screen.performTouchInput { moveBy(Offset(0f, -20f)) }
                        frame == 45 -> screen.performTouchInput { up() }
                    }
                }
                settle(1_000)
                screen.performTouchInput { swipeDown(startY = height * 0.2f, endY = height * 0.9f) }
                settle(1_500)
                screen.performTouchInput { swipeDown(startY = height * 0.2f, endY = height * 0.9f) }
                settle(1_500)
            }
            if (wants("edit")) {
                onNodeWithContentDescription("Open DSCF3168.jpg").performClick()
                settle(3_000)
                shot("03-detail")
                tree("03-detail")
                onNodeWithText("Edit").performClick()
                settle(4_000)
                shot("04-editor")
                tree("04-editor")
                if (onAllNodesWithText("Adjust").fetchSemanticsNodes().isNotEmpty()) onAllNodesWithText("Adjust")[0].performClick()
                settle(2_000)
                shot("05-adjust")
                tree("05-adjust")

                // The edit, done by a finger: each slider is found by its name when its turn comes,
                // since the list moves once it scrolls. A horizontal drag moves a slider by as much as
                // the finger moved.
                val gestures = Gestures(this)
                gestures.pause(10)
                gestures.drag("Exposure", dx = 110f, frames = 16)
                gestures.pause(8)
                gestures.drag("Contrast", dx = 150f, frames = 18)
                gestures.pause(8)
                gestures.scrollPanel(dy = -330f, frames = 14)
                gestures.pause(6)
                gestures.drag("Highlights", dx = -240f, frames = 20)
                gestures.pause(8)
                gestures.drag("Shadows", dx = 230f, frames = 20)
                gestures.pause(10)
                gestures.tap(contentDescription = "Color")
                gestures.pause(14)
                gestures.drag("Vibrance", dx = 180f, frames = 18)
                gestures.pause(24)
                clip("06-edit", frames = gestures.frames) { gestures.run(it) }
                tree("06-after-edit")
            }
            // Reel 02: a photo ruined by hand, then the original back, then the history.
            if (wants("ruin")) {
                onNodeWithContentDescription("Open DSCF9039.jpg").performClick()
                settle(3_000)
                onNodeWithText("Edit").performClick()
                settle(4_000)
                onAllNodesWithText("Adjust")[0].performClick()
                settle(2_000)
                val ruin = Gestures(this)
                ruin.drag("Exposure", dx = 190f, frames = 8)
                ruin.pause(8)
                ruin.drag("Contrast", dx = 420f, frames = 8)
                ruin.pause(8)
                ruin.tap(contentDescription = "Color")
                ruin.pause(8)
                ruin.scrollPanel(dy = -330f, frames = 8, from = "Temp")
                ruin.pause(6)
                ruin.drag("Vibrance", dx = 460f, frames = 8)
                ruin.pause(10)
                clip("21-ruin", frames = ruin.frames) { ruin.run(it) }
                shot("21-ruined")

                // The original, untouched, one tap away; and back to the ruin.
                val original = Gestures(this)
                original.pause(10)
                original.tap(contentDescription = "Show original")
                original.pause(45)
                // The same button, now offering the edit back.
                original.tap(contentDescription = "Back to the edited version")
                original.pause(12)
                clip("22-original", frames = original.frames) { original.run(it) }

                // The history, stepping back to before the ruin.
                val history = Gestures(this)
                history.tapText("History")
                history.pause(16)
                history.tapText("Contrast")
                history.pause(16)
                history.tapText("Exposure")
                history.pause(16)
                history.tap(contentDescription = "Undo")
                history.pause(20)
                clip("23-history", frames = history.frames) { history.run(it) }
                shot("23-history-end")
                tree("23-history-end")

                // A good edit, from the original.
                onAllNodesWithText("Adjust")[0].performClick()
                settle(1_500)
                if (onAllNodesWithContentDescription("Light").fetchSemanticsNodes().isNotEmpty()) onNodeWithContentDescription("Light").performClick()
                settle(1_500)
                val good = Gestures(this)
                good.pause(8)
                good.drag("Contrast", dx = 90f, frames = 14)
                good.pause(6)
                good.scrollPanel(dy = -330f, frames = 12)
                good.pause(4)
                good.drag("Highlights", dx = -230f, frames = 16)
                good.pause(6)
                good.drag("Shadows", dx = 150f, frames = 14)
                good.pause(8)
                good.tap(contentDescription = "Color")
                // The Color tab keeps where it was scrolled: Vibrance is already on screen.
                good.pause(10)
                good.drag("Vibrance", dx = 150f, frames = 14)
                good.pause(16)
                clip("24-good", frames = good.frames) { good.run(it) }
                tree("24-good")
            }
            // Reel 05: an orange café under tungsten light, and the white balance eyedropper.
            if (wants("wb")) {
                onNodeWithContentDescription("Open cafe-tungsten.jpg").performScrollTo().performClick()
                settle(3_000)
                onNodeWithText("Edit").performClick()
                settle(4_000)
                onAllNodesWithText("Adjust")[0].performClick()
                settle(1_500)
                onNodeWithContentDescription("Color").performClick()
                settle(1_500)
                shot("31-cafe")
                onNodeWithContentDescription("Pick the white balance on the photo").performClick()
                settle(2_000)
                shot("32-picker")
                // The loupe, from the middle of the photo to the white cups on the shelf: the colour
                // corrects itself live as it moves. Then accepted, and the original once for comparison.
                val wb = Gestures(this)
                wb.pause(12)
                wb.dragBetween(Offset(539f, 1104f), Offset(917f, 1017f), frames = 45)
                wb.pause(20)
                wb.tap(contentDescription = "Apply")
                wb.pause(24)
                wb.tap(contentDescription = "Show original")
                wb.pause(30)
                wb.tap(contentDescription = "Back to the edited version")
                wb.pause(20)
                clip("33-wb", frames = wb.frames) { wb.run(it) }
                tree("33-wb")
            }
            // Reel 03: the library on an Immich server, a photo edited, and the export back to it.
            if (wants("immich-explore")) {
                tree("41-immich-library")
                onNodeWithContentDescription("Open porto-river.jpg").performScrollTo().performClick()
                settle(4_000)
                onNodeWithText("Edit").performClick()
                settle(5_000)
                shot("42-editor")
                onNodeWithContentDescription("Export").performClick()
                settle(2_500)
                shot("43-export")
                tree("43-export")
            }
            // Reel 03, for real: the server's library scrolling, the photo edited by a finger, and the
            // edit sent back to Immich, where it is stacked on the original. The export happens once
            // per run: each run adds one more edit to the demo account's stack.
            if (wants("immich")) {
                clip("41-scroll", frames = 60) { frame ->
                    when {
                        frame == 0 -> screen.performTouchInput { down(Offset(width * 0.5f, height * 0.8f)) }
                        frame < 45 -> screen.performTouchInput { moveBy(Offset(0f, -20f)) }
                        frame == 45 -> screen.performTouchInput { up() }
                    }
                }
                settle(1_000)
                onNodeWithContentDescription("Open porto-river.jpg").performScrollTo().performClick()
                settle(4_000)
                onNodeWithText("Edit").performClick()
                settle(5_000)
                onAllNodesWithText("Adjust")[0].performClick()
                settle(2_000)
                val edit = Gestures(this)
                edit.pause(8)
                edit.drag("Exposure", dx = 70f, frames = 14)
                edit.pause(8)
                edit.drag("Contrast", dx = 130f, frames = 14)
                edit.pause(8)
                edit.scrollPanel(dy = -330f, frames = 12)
                edit.pause(4)
                edit.drag("Highlights", dx = -220f, frames = 16)
                edit.pause(6)
                edit.drag("Shadows", dx = 170f, frames = 14)
                edit.pause(8)
                edit.tap(contentDescription = "Color")
                edit.pause(10)
                edit.drag("Vibrance", dx = 200f, frames = 14)
                edit.pause(16)
                clip("42-edit", frames = edit.frames) { edit.run(it) }
                tree("42-edit")

                val send = Gestures(this)
                send.pause(6)
                send.tap(contentDescription = "Export")
                send.pause(24)
                send.tapText("Send to Immich")
                send.pause(60)
                clip("43-send", frames = send.frames) { send.run(it) }
                settle(6_000)
                shot("44-sent")
                tree("44-sent")
            }
            // Reel 06, One slider: Dehaze. A hazy valley, the slider pushed both ways, then the original.
            if (wants("dehaze")) {
                onNodeWithContentDescription("Open haze-valley.jpg").performScrollTo().performClick()
                settle(3_000)
                onNodeWithText("Edit").performClick()
                settle(4_000)
                onAllNodesWithText("Adjust")[0].performClick()
                settle(1_500)
                onNodeWithContentDescription("Detail").performClick()
                settle(1_500)
                shot("51-detail")
                tree("51-detail")
                val dehaze = Gestures(this)
                dehaze.pause(14)
                dehaze.drag("Dehaze", dx = 275f, frames = 30)
                dehaze.pause(30)
                dehaze.drag("Dehaze", dx = -495f, frames = 36)
                dehaze.pause(30)
                dehaze.drag("Dehaze", dx = 385f, frames = 26)
                dehaze.pause(24)
                dehaze.tap(contentDescription = "Show original")
                dehaze.pause(30)
                dehaze.tap(contentDescription = "Back to the edited version")
                dehaze.pause(20)
                clip("52-dehaze", frames = dehaze.frames) { dehaze.run(it) }
                tree("52-dehaze")
            }
            // Reel 07: a continuous carousel made in the composer, and its pages exported by the app.
            if (wants("carousel")) {
                onNodeWithText("Compose").performClick()
                settle(2_000)
                onNodeWithText("New").performClick()
                settle(2_000)
                onAllNodesWithText("Panorama · 2 pages")[0].performClick()
                settle(3_000)
                val build = Gestures(this)
                build.pause(12)
                build.step { onAllNodesWithContentDescription("Media slot")[0].performClick() }
                build.pause(24)
                build.step { onNodeWithContentDescription("Select DSCF7951.jpg").performClick() }
                build.pause(12)
                build.step { addButton().performClick() }
                build.pause(36)
                // Out, until both pages are on the screen.
                repeat(3) {
                    build.tapText("−")
                    build.pause(14)
                }
                build.pause(12)
                // A title, typed a letter at a time, on the first page.
                build.step { onNodeWithContentDescription("Text").performClick() }
                build.pause(18)
                build.step { onNodeWithContentDescription("Edit").performClick() }
                build.pause(14)
                val title = "Into the dunes"
                for (length in 1..title.length) {
                    build.step { onNode(hasSetTextAction()).performTextReplacement(title.take(length)) }
                    build.pause(1)
                }
                build.pause(10)
                build.step { onNodeWithText("Apply").performClick() }
                build.pause(36)
                clip("64-carousel", frames = build.frames) { build.run(it) }
                shot("65-carousel")
                tree("65-carousel")

                val project = runBlocking { graph.compositions.observeAll().first().maxBy { it.updatedAt } }
                val pages = runBlocking {
                    eu.studio742.imago.feature.composer.DesktopCompositionExports(graph.compositionMedia, picturesFolder = File(out, "67-pages").toPath())
                        .export(project, eu.studio742.imago.feature.composer.StaticExportFormat.JPEG, pageIndex = null, targetLibraryId = null) { _, _ -> }
                }
                File(out, "67-pages.txt").writeText(pages.locations.joinToString("\n"))
            }
            // Reel 07, the montage: seven photos added through the app's picker, then laid out as a
            // three-page carousel the way a collage app shows off (framed prints, photos crossing
            // from one page into the next, titles) and opened again in the composer, where the last
            // photo is dragged into place by a finger. The pages are exported by the app's exporter.
            if (wants("montage")) {
                onNodeWithText("Compose").performClick()
                settle(2_000)
                onNodeWithText("New").performClick()
                settle(2_000)
                onAllNodesWithText("Feed 4:5")[0].performClick()
                settle(800)
                onAllNodesWithText("Blank")[0].performClick()
                settle(3_000)
                onNodeWithContentDescription("Media").performClick()
                settle(2_500)
                for (photo in montagePlaces.keys) {
                    // The picker's grid is lazy: a photo further down is not there until it is scrolled to.
                    onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Select $photo"))
                    onNodeWithContentDescription("Select $photo").performClick()
                    settle(300)
                }
                addButton().performClick()
                settle(3_000)
                onNodeWithContentDescription("Back").performClick()
                settle(2_000)

                val added = runBlocking { graph.compositions.observeAll().first().maxBy { it.updatedAt } }
                runBlocking { graph.compositions.save(montage(added)) }
                settle(1_500)
                onAllNodesWithText("Summer, slowly.", substring = true)[0].performClick()
                settle(4_000)
                shot("74-montage")
                tree("74-montage")

                val arrange = Gestures(this)
                arrange.pause(14)
                repeat(4) {
                    arrange.tapText("−")
                    arrange.pause(12)
                }
                arrange.pause(16)
                // The buoy, left a little out of place, goes where it belongs: up by its place's
                // difference, in pages measured off its own size on the screen.
                arrange.step {
                    val buoy = onNodeWithContentDescription("Photo 2020_0711_12194800.jpg").fetchSemanticsNode().boundsInRoot
                    val pageWidth = buoy.width / BUOY_START.w
                    val pageHeight = pageWidth * 1350f / 1080f
                    arrangeDrag = buoy.center to (buoy.center + Offset((BUOY.x - BUOY_START.x) * pageWidth, (BUOY.y - BUOY_START.y) * pageHeight))
                }
                arrange.dragFrom({ arrangeDrag.first }, { arrangeDrag.second }, frames = 30)
                arrange.pause(40)
                clip("75-arrange", frames = arrange.frames) { arrange.run(it) }
                shot("76-arranged")

                val project = runBlocking { graph.compositions.observeAll().first().maxBy { it.updatedAt } }
                val pages = runBlocking {
                    eu.studio742.imago.feature.composer.DesktopCompositionExports(graph.compositionMedia, picturesFolder = File(out, "77-pages").toPath())
                        .export(project, eu.studio742.imago.feature.composer.StaticExportFormat.JPEG, pageIndex = null, targetLibraryId = null) { _, _ -> }
                }
                File(out, "77-pages.txt").writeText(pages.locations.joinToString("\n"))
            }
            // Reel 08, masks and how they combine: a linear sky that also darkens the lighthouse, a
            // brush subtracted from it to give the lighthouse back, an inverted radial that darkens
            // the edges, a brush that lifts the bushes.
            if (wants("masks")) {
                onNodeWithContentDescription("Open DSCF9039.jpg").performClick()
                settle(3_000)
                onNodeWithText("Edit").performClick()
                settle(4_000)
                onAllNodesWithText("Adjust")[0].performClick()
                settle(1_500)
                onNodeWithContentDescription("Masks").performClick()
                settle(1_500)
                shot("88-start")
                val masks = Gestures(this)
                masks.pause(10)
                // The sky: a linear mask, turned to the top, its middle on the lighthouse, darker.
                // Turned and not inverted: inverting the mask would invert what is subtracted from it
                // too, and the brush below would darken the lighthouse instead of sparing it.
                masks.step { onAllNodesWithText("Linear")[0].performClick() }
                masks.pause(20)
                masks.dragArc(Offset(540f, 867f), radius = 105f, fromDegrees = 0f, toDegrees = -180f, frames = 24)
                masks.pause(10)
                masks.dragBetween(Offset(540f, 647f), Offset(540f, 723f), frames = 16)
                masks.pause(12)
                masks.drag("Exposure", dx = -130f, frames = 18)
                masks.pause(30)
                // The lighthouse went dark with it: a brush, subtracted, gives it back.
                masks.tap(contentDescription = "Back to the mask list")
                masks.pause(14)
                masks.tap(contentDescription = "Subtract a shape from the mask Linear 1")
                masks.pause(14)
                masks.step { onAllNodesWithText("Brush").let { it[it.fetchSemanticsNodes().size - 1] }.performClick() }
                masks.pause(14)
                masks.tap(contentDescription = "Auto Mask")
                masks.pause(10)
                // Strokes stay on the tower: Auto Mask takes the colour under the brush, so a stroke
                // that runs on into the sky takes a column of sky out of the mask too.
                for ((x, top) in listOf(545f to 1005f, 570f to 1005f, 557f to 965f)) {
                    masks.dragBetween(Offset(x, 1230f), Offset(x, top), frames = 18)
                    masks.pause(4)
                }
                masks.pause(30)
                // The edges: a radial around the lighthouse, inverted and darker, so the eye goes to it.
                // Lifting the lighthouse itself with a radial lights the sky around it as a halo.
                masks.tap(contentDescription = "Back to the mask list")
                masks.pause(14)
                masks.step { onAllNodesWithText("Radial")[0].performClick() }
                masks.pause(20)
                // It starts in the middle of the photo, on the sky: made larger, so its edge stays
                // soft, and brought down.
                masks.dragBetween(Offset(802f, 865f), Offset(1060f, 865f), frames = 14)
                masks.pause(4)
                masks.dragBetween(Offset(540f, 1131f), Offset(540f, 1250f), frames = 12)
                masks.pause(4)
                masks.dragBetween(Offset(540f, 865f), Offset(557f, 1080f), frames = 16)
                masks.pause(8)
                masks.tap(contentDescription = "Invert the mask")
                masks.pause(10)
                masks.drag("Exposure", dx = -65f, frames = 14)
                masks.pause(16)
                // The bushes: a brush of their own, lifted. They are mostly under the panel, so the
                // brush is set first (Auto Mask off, larger, brighter) and the panel then closed to
                // paint over all of them, the light coming up under the finger.
                masks.tap(contentDescription = "Back to the mask list")
                masks.pause(12)
                masks.step { onAllNodesWithText("Brush")[0].performClick() }
                masks.pause(14)
                masks.tap(contentDescription = "Auto Mask")
                masks.pause(8)
                masks.drag("Size", dx = 140f, frames = 12)
                masks.pause(8)
                // The brush's own settings come first: the light is further down the panel.
                masks.scrollPanel(dy = -800f, frames = 16, from = "Feather")
                masks.pause(8)
                masks.drag("Exposure", dx = 90f, frames = 12)
                masks.pause(10)
                // A new mask keeps its red on, which would hide the bushes coming up; off, it only
                // lights up while the finger paints.
                masks.tap(contentDescription = "Stop showing the mask")
                masks.pause(8)
                masks.dragBetween(Offset(540f, 1322f), Offset(540f, 2000f), frames = 14)
                masks.pause(20)
                masks.dragBetween(Offset(780f, 1295f), Offset(1040f, 1290f), frames = 12)
                // Rows close enough to overlap, or the light comes up in stripes. On the left the sky
                // comes further down: the first row stops short of it.
                for ((row, y) in listOf(1400f, 1480f, 1560f, 1640f, 1720f).withIndex()) {
                    val left = if (row == 0) 200f else 40f
                    val (from, to) = if (row % 2 == 0) 1040f to left else left to 1040f
                    masks.dragBetween(Offset(from, y), Offset(to, y), frames = 16)
                }
                masks.pause(45)
                clip("89-masks", frames = masks.frames) { masks.run(it) }
                shot("90-list")
                tree("90-list")
            }
            // The Remove tool: a Heal and a Remove painted on the photo, each worked out when the finger lifts,
            // and then Visualize Spots.
            if (wants("remove")) {
                onNodeWithContentDescription("Open DSCF9039.jpg").performClick()
                settle(3_000)
                onNodeWithText("Edit").performClick()
                settle(4_000)
                onAllNodesWithText("Remove")[0].performClick()
                settle(1_500)
                shot("95-remove")
                tree("95-remove")
                val remove = Gestures(this)
                remove.step { onAllNodesWithText("Heal")[0].performClick() }
                remove.pause(6)
                remove.dragBetween(Offset(260f, 700f), Offset(330f, 720f), frames = 10)
                remove.pause(20)
                // The first "Remove" is the mode, in the panel; the last one is the bar's, which would close it.
                remove.step { onAllNodesWithText("Remove")[0].performClick() }
                remove.pause(6)
                remove.dragBetween(Offset(820f, 760f), Offset(860f, 820f), frames = 10)
                remove.pause(20)
                clip("96-remove", frames = remove.frames) { remove.run(it) }
                settle(4_000)
                shot("97-removed")
                tree("97-removed")
                // Visualize Spots: the same photo as the map of what stands out, the corrections already in it.
                onNodeWithText("Visualize spots").performScrollTo().performClick()
                settle(3_000)
                shot("98-spots")
                tree("98-spots")
            }
            // The website's captures (run with -Pimago.capture.device=site, on Docs/fotosexemplo, once
            // with -Pimago.capture.language=pt): the Detail panel's Sharpening and Noise reduction, and
            // the Remove tool on the desert. Each scene on its own, from the library.
            if (wants("site-detail")) {
                openForEditing("DSCF3542.jpg")
                onAllNodesWithText(app("editor", "editor_tool_adjust"))[0].performClick()
                settle(1_500)
                onNodeWithContentDescription(app("editor", "editor_panel_detail")).performClick()
                settle(1_500)
                val scroll = Gestures(this)
                scroll.scrollPanel(dy = -420f, frames = 12, from = app("editor", "editor_adj_clarity"))
                perform(scroll)
                settle(1_500)
                val sharpen = Gestures(this)
                sharpen.drag(app("editor", "editor_amount"), dx = 190f, frames = 14)
                perform(sharpen)
                settle(3_000)
                shot("p-detail-$language")
                tree("p-detail-$language")
            }
            if (wants("site-remove")) {
                openForEditing("DSCF7951.jpg")
                onAllNodesWithText(app("editor", "editor_tool_remove"))[0].performClick()
                settle(1_500)
                // The walker behind the caravan, alone on the sand: a stroke down him, as on the tablet. A
                // short sideways one took its fill from a camel.
                val stroke = Gestures(this)
                stroke.dragBetween(Offset(265f, 984f), Offset(270f, 1010f), frames = 8)
                perform(stroke)
                settle(8_000)
                shot("p-remove-$language")
                tree("p-remove-$language")
                // The same without the pins, to look at what the correction drew.
                onNodeWithContentDescription(app("editor", "editor_remove_hide_overlay")).performClick()
                settle(2_000)
                shot("p-remove-check-$language")
            }
            // The tablet: the same photo, before and after the phone edited it (run with
            // -Pimago.capture.device=tablet on the profile the phone's run used).
            for (moment in listOf("before", "after")) {
                if (!wants("tablet-$moment")) continue
                onNodeWithContentDescription("Open DSCF3168.jpg").performClick()
                settle(3_000)
                onNodeWithText("Edit").performClick()
                settle(4_000)
                if (onAllNodesWithText("Adjust").fetchSemanticsNodes().isNotEmpty()) onAllNodesWithText("Adjust")[0].performClick()
                settle(2_500)
                shot("13-tablet-$moment")
                tree("13-tablet-$moment")
            }
            if (wants("compose")) {
                // From the editor (or the photo) back to the library, where the Compose tab is.
                repeat(3) {
                    if (onAllNodesWithContentDescription("Back to library").fetchSemanticsNodes().isNotEmpty()) {
                        onAllNodesWithContentDescription("Back to library")[0].performClick()
                        settle(1_500)
                    }
                }
                onNodeWithText("Compose").performClick()
                settle(2_000)
                shot("07-compose")
                tree("07-compose")
                onNodeWithText("New").performClick()
                settle(2_000)
                // The formats, one family after the other: social, prints, editorial.
                val formats = Gestures(this)
                formats.pause(10)
                formats.tapText("Photo prints")
                formats.pause(22)
                formats.tapText("Editorial")
                formats.pause(22)
                formats.tapText("Social media")
                formats.pause(14)
                clip("11-formats", frames = formats.frames) { formats.run(it) }
                tree("11-formats")
                onNodeWithText("Hero + two").performClick()
                settle(3_000)
                // The three photos chosen at once, the edited train first: the layout fills its slots in order.
                onAllNodesWithContentDescription("Media slot")[0].performClick()
                settle(2_500)
                for (photo in listOf("DSCF3168.jpg", "DSCF9039.jpg", "white-village.jpg")) {
                    onNodeWithContentDescription("Select $photo").performClick()
                    settle(400)
                }
                // The button says how many are chosen ("Add", "Add 3"…): the clickable one that starts so.
                onAllNodes(hasClickAction() and hasText("Add", substring = true))
                    .filter(SemanticsMatcher("not the title") { node ->
                        node.config.getOrNull(SemanticsProperties.Text).orEmpty().none { it.text == "Add media" }
                    })[0]
                    .performClick()
                settle(4_000)
                shot("12-composed")
                // The bare stage, then the insertion card over the bar: both ends of the video's bar animation.
                onAllNodes(isRoot())[0].performTouchInput { down(Offset(width * 0.3f, height * 0.086f)); up() }
                settle(1_500)
                shot("12a-clean")
                onAllNodesWithText("Add")[0].performClick()
                settle(1_500)
                shot("12b-add")
                tree("12-composed")
            }

            // The store's screenshots (run with -Pimago.capture.device=store or store_tablet, one scene
            // a run, in each language): what 0.60 brings, on photos other than the lighthouse.
            if (wants("store-library")) {
                shot("store-library-$language")
                tree("store-library-$language")
            }
            if (wants("store-light")) {
                openForEditing("DSCF3168.jpg")
                onAllNodesWithText(app("editor", "editor_tool_adjust"))[0].performClick()
                settle(2_000)
                tree("store-light-0-$language")
                setSlider(app("editor", "editor_adj_exposure"), 0.35f, order = 0)
                setSlider(app("editor", "editor_adj_contrast"), 28f, order = 1)
                setSlider(app("editor", "editor_adj_highlights"), -55f, order = 2)
                setSlider(app("editor", "editor_adj_shadows"), 45f, order = 3)
                setSlider(app("editor", "editor_adj_whites"), 15f, order = 4)
                // Back up to the top of the panel, where the light starts.
                onAllNodesWithText(app("editor", "editor_adj_exposure"))[0].performScrollTo()
                settle(3_000)
                shot("store-light-$language")
                tree("store-light-$language")
            }
            if (wants("store-mask")) {
                openForEditing("street-musician.jpg")
                onAllNodesWithText(app("editor", "editor_tool_adjust"))[0].performClick()
                settle(1_500)
                onNodeWithContentDescription(app("editor", "editor_panel_masks")).performClick()
                settle(1_500)
                tree("store-mask-0-$language")
                onAllNodesWithText(app("editor", "editor_mask_subject"))[0].performClick()
                // The model is downloaded the first time, as in the app, and then runs on the photo.
                settle(25_000)
                shot("store-mask-1-$language")
                tree("store-mask-1-$language")
            }
            if (wants("store-grade")) {
                openForEditing("haze-valley.jpg")
                onAllNodesWithText(app("editor", "editor_tool_adjust"))[0].performClick()
                settle(1_500)
                onNodeWithContentDescription(app("editor", "editor_panel_color")).performClick()
                settle(1_500)
                onAllNodesWithText(app("editor", "editor_chip_grading"))[0].performClick()
                settle(1_500)
                tree("store-grade-wheel-$language")
                // Teal in the shadows, amber in the highlights: each wheel's point dragged from its middle.
                val centre = Offset(540f, 1791f)
                val grade = Gestures(this)
                grade.dragBetween(centre, centre + Offset(-120f, 25f), frames = 12)
                grade.pause(6)
                perform(grade)
                settle(800)
                // The third circle above the wheels is Highlights.
                onAllNodes(isRoot())[0].performTouchInput { down(Offset(574f, 1431f)); up() }
                settle(1_200)
                val warm = Gestures(this)
                warm.dragBetween(centre, centre + Offset(95f, -60f), frames = 12)
                warm.pause(6)
                perform(warm)
                settle(1_000)
                shot("store-grade-0-$language")
                tree("store-grade-0-$language")
            }
            if (wants("store-import")) {
                runOnIdle { shellRef!!.openImport(eu.studio742.imago.core.data.FolderImportSource(photos!!.toFile()), deviceAllowed = true) }
                settle(8_000)
                shot("store-import-$language")
                tree("store-import-$language")
            }
            if (wants("store-batch")) {
                onNodeWithContentDescription(app("library", "library_open_asset", "DSCF3168.jpg")).performTouchInput { longClick() }
                settle(1_500)
                tree("store-batch-0-$language")
                for (photo in listOf("DSCF9039.jpg", "white-village.jpg", "2020_0711_12194800.jpg", "cafe-tungsten.jpg", "night-tram.jpg")) {
                    onNodeWithContentDescription(app("library", "library_select_asset", photo)).performClick()
                    settle(300)
                }
                onAllNodesWithText(app("library", "library_selection_more"))[0].performClick()
                settle(800)
                onNodeWithText(app("library", "library_selection_apply_recipe")).performClick()
                settle(6_000)
                shot("store-batch-$language")
                tree("store-batch-$language")
            }
            if (wants("store-composer")) {
                onNodeWithText(app("library", "library_nav_compose")).performClick()
                settle(2_000)
                onNodeWithText(app("composer", "composer_new")).performClick()
                settle(2_000)
                onAllNodesWithText(app("composer", "composer_format_feed_4_5"))[0].performClick()
                settle(800)
                onAllNodesWithText(app("composer", "composer_layout_blank"))[0].performClick()
                settle(3_000)
                onAllNodesWithContentDescription(app("composer", "composer_add_elements"))[0].performClick()
                settle(1_500)
                onAllNodesWithText(app("composer", "composer_media"))[0].performClick()
                settle(2_500)
                for (photo in montagePlaces.keys) {
                    pickerGrid().performScrollToNode(hasContentDescription(app("library", "library_select_asset", photo)))
                    onNodeWithContentDescription(app("library", "library_select_asset", photo)).performClick()
                    settle(300)
                }
                storeAddButton().performClick()
                settle(3_000)
                onNodeWithContentDescription(app("composer", "composer_back")).performClick()
                settle(2_000)
                val added = runBlocking { graph.compositions.observeAll().first().maxBy { it.updatedAt } }
                // The buoy in its place: the store shows the montage finished.
                runBlocking { graph.compositions.save(montage(added).let { project ->
                    project.copy(elements = project.elements.map { element ->
                        if (element is CompositionElement.Photo && element.media.fileName == "2020_0711_12194800.jpg") {
                            element.copy(transform = ElementTransform(NormalizedRect(BUOY.x, BUOY.y, BUOY.w, BUOY.h), rotationDegrees = BUOY.rotation))
                        } else element
                    })
                } ) }
                settle(1_500)
                onAllNodesWithText("Summer, slowly.", substring = true)[0].performClick()
                settle(4_000)
                settle(2_000)
                shot("store-composer-open-$language")
                // The three pages as the app exports them: the store's image lays them across the phone.
                val montageProject = runBlocking { graph.compositions.observeAll().first().maxBy { it.updatedAt } }
                val pagesFolder = File(out, "store-composer-pages-$language").apply { deleteRecursively(); mkdirs() }
                val exported = runBlocking {
                    eu.studio742.imago.feature.composer.DesktopCompositionExports(graph.compositionMedia, picturesFolder = pagesFolder.toPath())
                        .export(montageProject, eu.studio742.imago.feature.composer.StaticExportFormat.PNG, pageIndex = null, targetLibraryId = null) { _, _ -> }
                }
                File(pagesFolder, "pages.txt").writeText(exported.locations.joinToString("\n"))
                tree("store-composer-$language")
            }
            if (wants("store-sticker")) {
                onNodeWithText(app("library", "library_nav_compose")).performClick()
                settle(2_000)
                onNodeWithText(app("composer", "composer_new")).performClick()
                settle(2_000)
                onAllNodesWithText(app("composer", "composer_format_feed_4_5"))[0].performClick()
                settle(800)
                onAllNodesWithText(app("composer", "composer_layout_blank"))[0].performClick()
                settle(3_000)
                tree("store-sticker-blank-$language")
                onAllNodesWithContentDescription(app("composer", "composer_add_elements"))[0].performClick()
                settle(1_500)
                tree("store-sticker-add-$language")
                onAllNodesWithText(app("composer", "composer_media"))[0].performClick()
                settle(2_500)
                pickerGrid().performScrollToNode(hasContentDescription(app("library", "library_select_asset", "DSCF7385.jpg")))
                onNodeWithContentDescription(app("library", "library_select_asset", "DSCF7385.jpg")).performClick()
                settle(300)
                storeAddButton().performClick()
                settle(4_000)
                shot("store-sticker-0-$language")
                tree("store-sticker-0-$language")
                onAllNodesWithText(app("composer", "composer_remove_background"))[0].performClick()
                settle(25_000)
                shot("store-sticker-1-$language")
                tree("store-sticker-1-$language")
                onNodeWithText(app("composer", "composer_apply")).performClick()
                settle(10_000)
                shot("store-sticker-2-$language")
                onNodeWithContentDescription(app("composer", "composer_back")).performClick()
                settle(2_000)
                // A page in a strong colour, the sticker large in the middle with its outline and shadow.
                val made = runBlocking { graph.compositions.observeAll().first().maxBy { it.updatedAt } }
                runBlocking {
                    graph.compositions.save(made.copy(
                        background = CompositionBackground.Solid(0xFF2F7F86),
                        elements = made.elements.map { element ->
                            if (element !is CompositionElement.Photo) return@map element
                            val box = element.transform.bounds
                            val scale = 0.8f / box.width
                            val height = box.height * scale
                            element.copy(
                                transform = element.transform.copy(bounds = NormalizedRect(0.1f, 0.08f, 0.8f, height), rotationDegrees = -4f),
                                sticker = eu.studio742.imago.core.composition.StickerEffects(
                                    outlineWidth = 22f,
                                    shadowRadius = 26f,
                                    shadowDistance = 18f,
                                    shadowArgb = 0x66000000,
                                ),
                            )
                        },
                        revision = made.revision + 1,
                        updatedAt = java.time.Instant.now().toString(),
                    ))
                }
                settle(1_500)
                tree("store-sticker-hub-$language")
                onAllNodesWithText(app("composer", "composer_new_composition"), substring = true)[0].performClick()
                settle(4_000)
                onAllNodes(hasContentDescription(app("composer", "composer_photo_named", ""), substring = true))[0].performClick()
                settle(1_500)
                onAllNodesWithText(app("composer", "composer_sticker_effects"))[0].performClick()
                settle(3_000)
                shot("store-sticker-$language")
                tree("store-sticker-$language")
                // And the page alone, nothing chosen, at the size that fits.
                onNodeWithContentDescription(app("composer", "composer_back")).performClick()
                settle(2_000)
                onAllNodesWithText(app("composer", "composer_new_composition"), substring = true)[0].performClick()
                settle(4_000)
                shot("store-sticker-page-$language")
                // Without a server the sticker is saved in the library's folder: it goes, so the next
                // captures show the library as it was.
                photos!!.toFile().listFiles { file -> file.name.contains("-sticker") }?.forEach { it.delete() }
            }
        }
        graph.close()
    }

    /** Lets the app work in real time — thumbnails decode off the test clock — then idles. */
    private fun ComposeUiTest.settle(ms: Long) {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            mainClock.advanceTimeBy(100)
            Thread.sleep(100)
        }
        waitForIdle()
    }

    /**
     * A finger's script, frame by frame: each gesture queues what happens on each of its frames, and
     * looks for its slider only when its first frame comes.
     */
    private inner class Gestures(private val test: ComposeUiTest) {
        private val steps = mutableListOf<() -> Unit>()
        val frames get() = steps.size

        fun pause(count: Int) = repeat(count) { steps += {} }

        fun drag(label: String, dx: Float, frames: Int) {
            var start = Offset.Zero
            for (frame in 0 until frames) {
                steps += {
                    val root = test.onAllNodes(isRoot())[0]
                    when (frame) {
                        0 -> {
                            start = test.sliderUnder(label)
                            root.performTouchInput { down(start) }
                        }
                        frames - 1 -> root.performTouchInput { moveTo(start + Offset(dx * ease(1f), 0f)); up() }
                        else -> root.performTouchInput { moveTo(start + Offset(dx * ease(frame / (frames - 1f)), 0f)) }
                    }
                }
            }
        }

        /** Scrolls the panel by dragging from the slider under [from], which has to be on screen. */
        fun scrollPanel(dy: Float, frames: Int, from: String = "Contrast") {
            var start = Offset.Zero
            for (frame in 0 until frames) {
                steps += {
                    val root = test.onAllNodes(isRoot())[0]
                    when (frame) {
                        0 -> {
                            start = test.sliderUnder(from)
                            root.performTouchInput { down(start) }
                        }
                        frames - 1 -> root.performTouchInput { moveTo(start + Offset(0f, dy)); up() }
                        else -> root.performTouchInput { moveTo(start + Offset(0f, dy * ease(frame / (frames - 1f)))) }
                    }
                }
            }
        }

        /** A finger from [from] to [to], in the window's pixels: the white balance loupe, for one. */
        fun dragBetween(from: Offset, to: Offset, frames: Int) {
            for (frame in 0 until frames) {
                steps += {
                    val root = test.onAllNodes(isRoot())[0]
                    val at = from + (to - from) * ease(frame / (frames - 1f))
                    when (frame) {
                        0 -> root.performTouchInput { down(from) }
                        frames - 1 -> root.performTouchInput { moveTo(to); up() }
                        else -> root.performTouchInput { moveTo(at) }
                    }
                }
            }
        }

        /** A finger around [centre] from [fromDegrees] to [toDegrees]: a rotation handle turned. */
        fun dragArc(centre: Offset, radius: Float, fromDegrees: Float, toDegrees: Float, frames: Int) {
            fun at(t: Float): Offset {
                val radians = Math.toRadians((fromDegrees + (toDegrees - fromDegrees) * t).toDouble())
                return centre + Offset((radius * kotlin.math.cos(radians)).toFloat(), (radius * kotlin.math.sin(radians)).toFloat())
            }
            for (frame in 0 until frames) {
                steps += {
                    val root = test.onAllNodes(isRoot())[0]
                    when (frame) {
                        0 -> root.performTouchInput { down(at(0f)) }
                        frames - 1 -> root.performTouchInput { moveTo(at(1f)); up() }
                        else -> root.performTouchInput { moveTo(at(ease(frame / (frames - 1f)))) }
                    }
                }
            }
        }

        /** A drag whose ends are only known when it starts: read from the screen by an earlier step. */
        fun dragFrom(from: () -> Offset, to: () -> Offset, frames: Int) {
            for (frame in 0 until frames) {
                steps += {
                    val root = test.onAllNodes(isRoot())[0]
                    val start = from()
                    val end = to()
                    when (frame) {
                        0 -> root.performTouchInput { down(start) }
                        frames - 1 -> root.performTouchInput { moveTo(end); up() }
                        else -> root.performTouchInput { moveTo(start + (end - start) * ease(frame / (frames - 1f))) }
                    }
                }
            }
        }

        /** Anything else a frame has to do, against the test. */
        fun step(action: ComposeUiTest.() -> Unit) {
            steps += { test.action() }
        }

        fun tapText(text: String) {
            // The first match: a family's tab comes before a layout that may share its name.
            steps += { test.onAllNodesWithText(text)[0].performClick() }
        }

        fun tap(contentDescription: String) {
            steps += { test.onNodeWithContentDescription(contentDescription).performClick() }
        }

        fun run(frame: Int) = steps[frame]()

        private fun ease(t: Float) = t * t * (3 - 2 * t)
    }

    /** The picker's grid of photos: on a tablet the layers' list is a scrolling container too. */
    private fun ComposeUiTest.pickerGrid() =
        onNode(hasScrollToNodeAction() and hasAnyDescendant(hasContentDescription(app("library", "library_select_asset", ""), substring = true)))

    /** [addButton] in the capture's language. */
    private fun ComposeUiTest.storeAddButton() =
        onAllNodes(hasClickAction() and hasText(app("library", "library_add"), substring = true))
            .filter(SemanticsMatcher("not the title") { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().none { it.text == app("composer", "composer_add_media") }
            })[0]

    /** The picker's "Add" button, whose text says how many are chosen ("Add", "Add 3"…). */
    private fun ComposeUiTest.addButton() =
        onAllNodes(hasClickAction() and hasText("Add", substring = true))
            .filter(SemanticsMatcher("not the title") { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().none { it.text == "Add media" }
            })[0]

    /**
     * The slider under [label] set to [value] through its semantics, scrolled to first: a slider below
     * the panel's fold is not there to be dragged.
     */
    private fun ComposeUiTest.setSlider(label: String, value: Float, order: Int) {
        // A slider below the panel's fold has no size until it is scrolled to: the [order]-th slider
        // of the panel, scrolled to itself.
        val sliders = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        sliders[order].performScrollTo()
        settle(300)
        sliders[order].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(value) }
        settle(400)
        check(onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()) { "no $label on the panel" }
    }

    /** The middle of the slider under the label [label], in the window's pixels. */
    private fun ComposeUiTest.sliderUnder(label: String): Offset {
        val text = onAllNodesWithText(label).fetchSemanticsNodes().first { it.boundsInRoot.top > 1000f }.boundsInRoot
        val slider = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .filter { it.top >= text.bottom - 4f }
            .minBy { it.top }
        return slider.center
    }

    /**
     * A clip, frame by frame at 30 fps: the clock stops running by itself, [step] moves the finger
     * for each frame, and the clock advances a frame's time before the picture is taken.
     */
    private fun ComposeUiTest.clip(name: String, frames: Int, step: (Int) -> Unit) {
        val dir = File(out, name).apply { deleteRecursively(); mkdirs() }
        mainClock.autoAdvance = false
        for (frame in 0 until frames) {
            step(frame)
            mainClock.advanceTimeBy(FRAME_MS)
            val image = onAllNodes(isRoot())[0].captureToImage()
            File(dir, "%04d.png".format(frame)).writeBytes(
                Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes,
            )
        }
        mainClock.autoAdvance = true
    }

    /** What is on screen and can be tapped, to write the next step against. */
    private fun ComposeUiTest.tree(name: String) {
        File(out, "$name.txt").writeText(onAllNodes(isRoot()).fetchSemanticsNodes().indices.joinToString("\n\n") {
            onAllNodes(isRoot())[it].printToString(maxDepth = Int.MAX_VALUE)
        })
    }

    /** From the library into the editor, on the photo called [file]. */
    private fun ComposeUiTest.openForEditing(file: String) {
        onNodeWithContentDescription(app("library", "library_open_asset", file)).performScrollTo().performClick()
        settle(3_000)
        onNodeWithText(app("detail", "detail_edit")).performClick()
        settle(4_000)
    }

    /** [gestures] played at once, a frame's time between steps, without keeping the frames. */
    private fun ComposeUiTest.perform(gestures: Gestures) {
        mainClock.autoAdvance = false
        for (frame in 0 until gestures.frames) {
            gestures.run(frame)
            mainClock.advanceTimeBy(FRAME_MS)
        }
        mainClock.autoAdvance = true
    }

    /**
     * A name as the app shows it in the capture's [language], read from the module's strings.xml, so
     * a scene taps the same things in English and in Portuguese.
     */
    private fun app(module: String, key: String, value: String? = null): String {
        val folder = if (language == "pt") "values-pt" else "values"
        val root = File(System.getProperty("user.dir")).parentFile
        val xml = File(root, "feature/$module/src/commonMain/composeResources/$folder/strings.xml").readText()
        val text = Regex("<string name=\"${Regex.escape(key)}\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL).find(xml)
            ?.groupValues?.get(1) ?: error("no $key in feature/$module/$folder")
        val plain = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
        return if (value == null) plain else plain.replace("%1\$s", value)
    }

    private fun ComposeUiTest.shot(name: String) {
        val roots = onAllNodes(isRoot()).fetchSemanticsNodes().size
        for (index in 0 until roots) {
            val image = onAllNodes(isRoot())[index].captureToImage()
            val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes
            File(out, if (index == 0) "$name.png" else "$name-layer$index.png").writeBytes(png)
        }
    }

    /**
     * The montage over the photos the picker added: three 4:5 pages on warm paper, each photo placed
     * by name. Bounds are in pages across (0 to 3) and in page heights down; a photo's box keeps its
     * shape, the width in page widths and the height in page heights.
     */
    private fun montage(added: CompositionProject): CompositionProject {
        val now = java.time.Instant.now().toString()
        val print = FrameStyle(borderWidth = 22f, borderArgb = 0xFFFAF8F3, shadowRadius = 18f)
        val photos = added.elements.filterIsInstance<CompositionElement.Photo>().mapNotNull { photo ->
            val place = montagePlaces[photo.media.fileName] ?: return@mapNotNull null
            photo.copy(
                transform = ElementTransform(NormalizedRect(place.x, place.y, place.w, place.h), rotationDegrees = place.rotation),
                zIndex = place.z,
                frame = if (place.framed) print else FrameStyle(shadowRadius = 18f),
            )
        }
        fun text(id: String, value: String, x: Float, y: Float, w: Float, h: Float, font: String, size: Float, weight: Int = 400) =
            CompositionElement.Text(
                id = id,
                transform = ElementTransform(NormalizedRect(x, y, w, h)),
                zIndex = 20,
                text = value,
                fontFamily = font,
                fontSize = size,
                fontWeight = weight,
                colorArgb = 0xFF1A1A1D,
            )
        val serif = CompositionFonts.PlayfairDisplay.id
        val script = CompositionFonts.DancingScript.id
        return added.copy(
            name = "Summer, slowly.",
            pages = (0 until 3).map { CompositionPage(id = java.util.UUID.randomUUID().toString(), index = it) },
            background = CompositionBackground.Solid(0xFFEFE9DF),
            elements = photos + listOf(
                text("title", "Summer,\nslowly.", 0.07f, 0.05f, 0.8f, 0.26f, serif, 118f, 500),
                text("algarve", "Algarve, July", 1.08f, 0.06f, 0.5f, 0.1f, script, 64f),
                text("notes", "notes from\nPortugal", 2.52f, 0.66f, 0.44f, 0.22f, serif, 72f, 500),
            ),
            revision = added.revision + 1,
            updatedAt = now,
        )
    }

    private data class Place(val x: Float, val y: Float, val w: Float, val h: Float, val rotation: Float, val z: Int, val framed: Boolean)

    private companion object {
        const val FRAME_MS = 1000L / 30

        /** Where the buoy belongs, and where it starts so the reel can drag it in. */
        val BUOY = Place(1.10f, 0.19f, 0.36f, 0.36f, 3f, 4, true)
        val BUOY_START = BUOY.copy(x = 1.22f, y = 0.50f)

        /**
         * The photos and where they go. On a 1080 by 1350 page, w * 1080 over h * 1350 is the photo's
         * own ratio. The buoy starts out of place: the reel drags it in.
         */
        val MONTAGE = linkedMapOf(
            "DSCF9039.jpg" to Place(0.07f, 0.40f, 0.47f, 0.47f, -3f, 2, true),
            "white-village.jpg" to Place(0.57f, 0.07f, 0.37f, 0.44f, 4f, 1, true),
            "DSCF7951.jpg" to Place(0.60f, 0.50f, 0.90f, 0.48f, 0f, 3, false),
            "2020_0711_12194800.jpg" to BUOY_START,
            "dusk-harbour.jpg" to Place(1.55f, 0.06f, 0.85f, 0.453f, 0f, 5, false),
            "street-musician.jpg" to Place(2.50f, 0.08f, 0.42f, 0.504f, -2f, 6, true),
            "night-tram.jpg" to Place(2.06f, 0.52f, 0.36f, 0.432f, 2f, 7, true),
        )
    }

    /**
     * The app's part of each screen; the status and navigation bars, 24 dp each, are drawn in the
     * video. The phone is 412 × 843 dp (of a 412 × 891 dp screen) at the density that makes it 1080 px
     * wide; the tablet, lying down, 1280 × 752 dp (of 1280 × 800 dp) at 2 px per dp. The website's
     * captures are a whole 412 × 915 dp phone at 2 px per dp, as the ones already on it.
     */
    private enum class Device(val widthPx: Int, val heightPx: Int, val density: Float) {
        PHONE(1080, 2210, 1080f / 412f),
        TABLET(2560, 1504, 2f),
        SITE(824, 1830, 2f),
        /** The store's phone, a whole 412 × 914 dp screen, and its tablet lying down, 1280 × 800 dp. */
        STORE(1080, 2396, 1080f / 412f),
        STORE_TABLET(2560, 1600, 2f),
    }
}
