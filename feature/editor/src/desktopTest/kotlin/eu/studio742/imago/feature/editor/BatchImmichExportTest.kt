package eu.studio742.imago.feature.editor

import coil3.PlatformContext
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.DerivedAssetRepository
import eu.studio742.imago.core.data.RecipeRepository
import eu.studio742.imago.core.data.SavedRecipeRepository
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.immich.ImmichApiException
import eu.studio742.imago.core.immich.ImmichExportResult
import eu.studio742.imago.core.immich.StackingFailure
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.BuiltInRecipeMark
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.LibrarySource
import eu.studio742.imago.core.model.SavedRecipe
import eu.studio742.imago.core.model.Tone
import eu.studio742.imago.core.model.diagnostics.DiagnosticAccess
import eu.studio742.imago.core.model.diagnostics.DiagnosticStore
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import eu.studio742.imago.feature.editor.resources.Res
import eu.studio742.imago.feature.editor.resources.editor_batch_export_failed
import eu.studio742.imago.feature.editor.resources.editor_batch_exported
import eu.studio742.imago.feature.editor.resources.editor_batch_exported_apart
import eu.studio742.imago.feature.library.AssetUiModel
import eu.studio742.imago.feature.library.ImmichExportOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import javax.imageio.ImageIO

/** The library's "Export" to Immich, each photo through an editor with no screen ([EditorBatchEditing.exportToImmich]). */
@OptIn(ExperimentalCoroutinesApi::class)
class BatchImmichExportTest {
    @get:Rule val temporary = TemporaryFolder()

    private val now = "2026-12-01T00:00:00Z"
    private val recipes = object : RecipeRepository {
        val stored = mutableMapOf<String, EditRecipe>()
        override suspend fun get(assetId: String): EditRecipe? = stored[assetId]
        override suspend fun save(recipe: EditRecipe) { stored[recipe.assetId] = recipe }
    }
    private val savedRecipes = object : SavedRecipeRepository {
        override suspend fun list() = emptyList<SavedRecipe>()
        override suspend fun save(recipe: SavedRecipe) = Unit
        override suspend fun delete(id: String) = Unit
        override suspend fun builtInMarks() = emptyList<BuiltInRecipeMark>()
        override suspend fun saveBuiltInMark(mark: BuiltInRecipeMark) = Unit
    }

    /** The originals Immich was sent edits of, by local id; and what each answers. */
    private val sent = mutableListOf<String>()
    private val answers = mutableMapOf<String, () -> ImmichExportResult>()
    private var permissions = setOf("all")
    private var lastExportLibrary: String? = null

    private val library = LibrarySource(LIBRARY_ID, "Home", listOf("https://example.test"), apiKey = "secret")

    private val immichApi: ImmichApi = fake { name, args ->
        when (name) {
            "keyPermissions" -> permissions
            "exportEditedAsset" -> {
                val localId = args[1] as String
                sent += localId
                (answers[localId] ?: { ImmichExportResult("edit-$localId", "created", stackedWithOriginal = true, stackingFailed = false) })()
            }
            else -> UNUSED
        }
    }
    private val configuration: ConfigurationRepository = fake { name, args ->
        when (name) {
            "source" -> library
            "setLastExportLibraryId" -> Unit.also { lastExportLibrary = args[0] as String? }
            "getRecipePartsChoice", "getBrushTool", "getRetouchTool" -> null
            else -> UNUSED
        }
    }
    private val exporter: EditorExporter = fake { name, _ ->
        when (name) {
            "renderJpeg" -> temporary.newFile("export-${System.nanoTime()}.jpg")
            else -> UNUSED
        }
    }
    private val derivedAssets: DerivedAssetRepository = fake { name, _ -> if (name == "record") Unit else UNUSED }

    private val batch by lazy {
        EditorBatchEditing(
            newEditor = {
                EditorViewModel(PlatformContext.INSTANCE, recipes, savedRecipes, derivedAssets, configuration, immichApi, exporter)
            },
            savedRecipes = savedRecipes,
            configuration = configuration,
            context = PlatformContext.INSTANCE,
            immichApi = immichApi,
        )
    }

    /** Answers the calls [answer] knows by name; [UNUSED] for any other fails the test instead of passing silently. */
    private inline fun <reified T> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            val answered = answer(method.name, args ?: emptyArray())
            check(answered !== UNUSED) { "${T::class.simpleName}.${method.name} is not used by the batch export" }
            answered
        } as T

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // Coil on the desktop reads no `file:` URI; the photos reach it as bytes, as the samples do.
        coil3.SingletonImageLoader.setUnsafe { context ->
            coil3.ImageLoader.Builder(context).components {
                add(coil3.map.Mapper<String, ByteArray> { data, _ ->
                    if (data.startsWith("file:")) File(java.net.URI(data)).readBytes() else null
                })
            }.build()
        }
        LocalDiagnostics.start(DiagnosticStore(temporary.newFolder()), emptyMap())
    }

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @After fun tearDown() {
        coil3.SingletonImageLoader.reset()
        LocalDiagnostics.stop()
        Dispatchers.resetMain()
    }

    private fun photo(localId: String): AssetUiModel {
        val file = temporary.newFile("$localId.jpg")
        ImageIO.write(BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), "jpg", file)
        val id = AssetReference(LIBRARY_ID, localId).encode()
        val recipe = EditRecipe(assetId = id, originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(exposure = 0.4f))
        recipes.stored[id] = recipe
        return AssetUiModel(
            id = id, checksum = "", fileName = "$localId.jpg", date = "", fileCreatedAt = now, width = 64, height = 48,
            isFavorite = false, isEdited = true, hasLocalRecipe = true, thumbnailUrl = "", previewUrl = file.toURI().toString(),
            apiKey = "", recipe = recipe,
        )
    }

    private fun export(photos: List<AssetUiModel>, progress: MutableList<UiText> = mutableListOf()): Result<UiText?> {
        val finished = CompletableDeferred<Result<UiText?>>()
        val started = batch.exportToImmich(photos, LIBRARY_ID, onProgress = { progress += it }) { finished.complete(it) }
        assertTrue("no other export was running", started)
        return runBlocking { withTimeout(60_000) { finished.await() } }
    }

    @Test
    fun `each edit is sent and stacked with its own original`() {
        val photos = listOf(photo("p1"), photo("p2"))
        val progress = mutableListOf<UiText>()

        val result = export(photos, progress)

        result.exceptionOrNull()?.let { throw AssertionError("the batch failed", it) }
        assertEquals(listOf("p1", "p2"), sent)
        assertEquals("one progress per photo", 2, progress.size)
        assertEquals(LIBRARY_ID, lastExportLibrary)
        assertEquals("the export is remembered on the recipe", "edit-p1", recipes.stored.getValue(photos[0].id).derivedAssetId)
        assertEquals(batchExportMessage(List(2) { ImmichExportOutcome.STACKED }, failed = 0), result.getOrThrow())
    }

    @Test
    fun `a photo that fails does not stop the others, and is in the support log without its name`() {
        answers["p1"] = { throw IOException("private-user/p1.jpg") }
        answers["p3"] = {
            ImmichExportResult("edit-p3", "created", stackedWithOriginal = false, stackingFailed = true, stackingFailure = StackingFailure.REJECTED)
        }

        val result = export(listOf(photo("p1"), photo("p2"), photo("p3")))

        assertEquals(listOf("p1", "p2", "p3"), sent)
        assertEquals(
            batchExportMessage(listOf(ImmichExportOutcome.STACKED, ImmichExportOutcome.NOT_STACKED), failed = 1),
            result.getOrThrow(),
        )
        val report = LocalDiagnostics.store!!.report(emptyMap(), "Issue", DiagnosticAccess.UNKNOWN, emptyList()).readText()
        assertTrue(report.contains("EXPORT PHOTO_EXPORT"))
        assertFalse(report.contains("private-user"))
    }

    @Test
    fun `a key that cannot upload stops the batch before any photo is rendered`() {
        permissions = setOf("asset.read")

        val result = export(listOf(photo("p1"), photo("p2")))

        assertTrue(result.exceptionOrNull() is ImmichApiException.MissingPermission)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `the closing sentence counts what went, what sits apart and what failed`() {
        val all = batchExportMessage(listOf(ImmichExportOutcome.STACKED, ImmichExportOutcome.DUPLICATE), failed = 0) as UiText.Joined
        assertEquals(listOf(UiText.Plural(Res.plurals.editor_batch_exported, 2, listOf(2))), all.parts)

        val mixed = batchExportMessage(listOf(ImmichExportOutcome.NOT_STACKED), failed = 3) as UiText.Joined
        assertEquals(
            listOf(
                UiText.Plural(Res.plurals.editor_batch_exported, 1, listOf(1)),
                UiText.Plural(Res.plurals.editor_batch_exported_apart, 1, listOf(1)),
                UiText.Plural(Res.plurals.editor_batch_export_failed, 3, listOf(3)),
            ),
            mixed.parts,
        )
    }

    private companion object {
        const val LIBRARY_ID = "home"
        val UNUSED = Any()
    }
}
