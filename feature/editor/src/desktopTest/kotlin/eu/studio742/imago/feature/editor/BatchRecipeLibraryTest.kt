package eu.studio742.imago.feature.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.PlatformContext
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.DerivedAssetRepository
import eu.studio742.imago.core.data.RecipeRepository
import eu.studio742.imago.core.data.SavedRecipeRepository
import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.model.BuiltInRecipeMark
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.SavedRecipe
import eu.studio742.imago.core.model.Tone
import eu.studio742.imago.feature.library.AssetUiModel
import eu.studio742.imago.feature.library.BatchRecipe
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.Locale

/** The selection's "Apply recipe…": the whole recipe library, previewed on the first photo chosen. */
@OptIn(ExperimentalTestApi::class)
class BatchRecipeLibraryTest {
    private val systemLocale = Locale.getDefault()

    @Before fun english() = Locale.setDefault(Locale.ENGLISH)
    @After fun restore() {
        Locale.setDefault(systemLocale)
        // The cache is the app's: the photo and its previews would stay for every test after this one.
        RecipePreviewCache.clear()
    }

    private val warm = SavedRecipe(
        id = "warm",
        name = "Warm evening",
        collection = "Travel",
        recipe = EditRecipe(assetId = "", originalChecksum = "", createdAt = "2026-01-01", updatedAt = "2026-01-01", tone = Tone(exposure = 0.3f)),
        createdAt = "2026-01-01",
        updatedAt = "2026-01-01",
    )
    private val savedRecipes = object : SavedRecipeRepository {
        override suspend fun list() = listOf(warm)
        override suspend fun save(recipe: SavedRecipe) = Unit
        override suspend fun delete(id: String) = Unit
        override suspend fun builtInMarks() = emptyList<BuiltInRecipeMark>()
        override suspend fun saveBuiltInMark(mark: BuiltInRecipeMark) = Unit
    }

    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        when (method.name) {
            "getRecipePartsChoice", "getBrushTool", "getRetouchTool" -> return@newProxyInstance null
            "get" -> return@newProxyInstance null
        }
        error("${T::class.simpleName}.${method.name} is not used by the batch's recipe library")
    } as T

    /** A sample stands in for the first photo chosen: it opens without a server, as any photo would with one. */
    private val photo = sampleEditorAsset(2).let { sample ->
        AssetUiModel(
            id = sample.id, checksum = "", fileName = sample.fileName, date = "", fileCreatedAt = "", width = null, height = null,
            isFavorite = false, isEdited = false, hasLocalRecipe = false, thumbnailUrl = "", previewUrl = "", apiKey = "",
        )
    }

    private fun editor() = EditorViewModel(
        context = PlatformContext.INSTANCE,
        recipes = object : RecipeRepository {
            override suspend fun get(assetId: String): EditRecipe? = null
            override suspend fun save(recipe: EditRecipe) = Unit
        },
        savedRecipes = savedRecipes,
        derivedAssets = unused<DerivedAssetRepository>(),
        configuration = unused<ConfigurationRepository>(),
        immichApi = unused<ImmichApi>(),
        exporter = unused<EditorExporter>(),
    )

    @Test
    fun `the library opens whole, previews the photo chosen, and a tap hands the recipe back`() = runComposeUiTest {
        val picked = mutableListOf<BatchRecipe>()
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        }
        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                BatchRecipeLibrary(
                    photo = photo,
                    newEditor = ::editor,
                    onPick = { picked += it },
                    onDismiss = {},
                    viewModel = RecipeLibraryViewModel(savedRecipes),
                )
            }
        }

        waitUntil(timeoutMillis = 20_000) { onAllNodesWithTextCount("Warm evening") > 0 }
        onNodeWithText("Mine").assertIsSelected()
        onNodeWithText("IMAGO").assertExists()
        // The previews are of the photo chosen, not of a sample picked at random.
        waitUntil(timeoutMillis = 30_000) { runBlocking { RecipePreviewCache.preview(photo.id, warm.id, warm.recipe) } != null }

        onNodeWithText("Warm evening").performClick()

        assertEquals(listOf<BatchRecipe>(BatchRecipe.Saved("warm")), picked)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.onAllNodesWithTextCount(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
