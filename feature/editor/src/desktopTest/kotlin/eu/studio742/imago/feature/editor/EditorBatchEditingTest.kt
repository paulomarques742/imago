package eu.studio742.imago.feature.editor

import coil3.PlatformContext
import eu.studio742.imago.core.data.BatchStep
import eu.studio742.imago.core.model.RecipeVersion
import eu.studio742.imago.core.model.VersionReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.DerivedAssetRepository
import eu.studio742.imago.core.data.RecipeRepository
import eu.studio742.imago.core.data.SavedRecipeRepository
import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.model.BUILT_IN_RECIPES
import eu.studio742.imago.core.model.BuiltInRecipeMark
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.Geometry
import eu.studio742.imago.core.model.RecipePart
import eu.studio742.imago.core.model.SavedRecipe
import eu.studio742.imago.core.model.Tone
import eu.studio742.imago.feature.library.AssetUiModel
import eu.studio742.imago.feature.library.BatchRecipe
import eu.studio742.imago.feature.library.CopiedEdit
import eu.studio742.imago.feature.library.CopiedEdits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

/** The library's batch, done by editors with no screen ([EditorBatchEditing]). */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorBatchEditingTest {
    private class MemoryRecipes : RecipeRepository {
        val stored = mutableMapOf<String, EditRecipe>()
        override suspend fun get(assetId: String): EditRecipe? = stored[assetId]
        override suspend fun save(recipe: EditRecipe) { stored[recipe.assetId] = recipe }
        val steps = mutableMapOf<String, BatchStep>()
        override suspend fun batchStep(assetId: String) = steps[assetId]
        override suspend fun saveBatchStep(assetId: String, step: BatchStep) { steps[assetId] = step }
        override suspend fun forgetBatchStep(assetId: String) { steps.remove(assetId) }
        val versions = MutableStateFlow<Map<String, List<RecipeVersion>>>(emptyMap())
        override fun versions(assetId: String) = versions.map { it[assetId].orEmpty() }
        override suspend fun saveVersion(assetId: String, version: RecipeVersion): Boolean {
            versions.update { all -> all + (assetId to (listOf(version) + all[assetId].orEmpty().filter { it.id != version.id })) }
            return true
        }
        override suspend fun deleteVersion(assetId: String, versionId: String) {
            versions.update { all -> all + (assetId to all[assetId].orEmpty().filter { it.id != versionId }) }
        }
    }

    private class MemorySavedRecipes(initial: List<SavedRecipe>) : SavedRecipeRepository {
        val stored = initial.associateBy { it.id }.toMutableMap()
        val marks = mutableMapOf<String, BuiltInRecipeMark>()
        override suspend fun list() = stored.values.toList()
        override suspend fun save(recipe: SavedRecipe) { stored[recipe.id] = recipe }
        override suspend fun delete(id: String) { stored.remove(id) }
        override suspend fun builtInMarks() = marks.values.toList()
        override suspend fun saveBuiltInMark(mark: BuiltInRecipeMark) { marks[mark.id] = mark }
    }

    private var partsChoice: String? = null

    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        when (method.name) {
            "getRecipePartsChoice" -> return@newProxyInstance partsChoice
            "setRecipePartsChoice" -> return@newProxyInstance Unit.also { partsChoice = args[0] as String? }
            "getBrushTool", "getRetouchTool" -> return@newProxyInstance null
        }
        error("${T::class.simpleName}.${method.name} is not used by the batch")
    } as T

    private val now = "2026-12-01T00:00:00Z"
    private val recipes = MemoryRecipes()
    private val saved = SavedRecipe(
        id = "warm",
        name = "Warm",
        collection = "Mine",
        recipe = EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(contrast = 0.4f)),
        createdAt = now,
        updatedAt = now,
        parts = setOf(RecipePart.CONTRAST),
    )
    private val savedRecipes = MemorySavedRecipes(listOf(saved))
    private var editorsMade = 0
    private fun newEditor() = EditorViewModel(
        context = PlatformContext.INSTANCE,
        recipes = recipes,
        savedRecipes = savedRecipes,
        derivedAssets = unused<DerivedAssetRepository>(),
        configuration = unused<ConfigurationRepository>(),
        immichApi = unused<ImmichApi>(),
        exporter = unused<EditorExporter>(),
    )

    private val batch by lazy {
        EditorBatchEditing(
            newEditor = {
                editorsMade++
                newEditor()
            },
            savedRecipes = savedRecipes,
            configuration = unused<ConfigurationRepository>(),
            context = PlatformContext.INSTANCE,
            immichApi = unused<ImmichApi>(),
        )
    }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        CopiedEdits.clear()
    }

    @After fun tearDown() {
        CopiedEdits.clear()
        Dispatchers.resetMain()
    }

    private fun photo(index: Int): AssetUiModel {
        val sample = sampleEditorAsset(index)
        return AssetUiModel(
            id = sample.id, checksum = sample.checksum, fileName = sample.fileName, date = "", fileCreatedAt = sample.fileCreatedAt,
            width = null, height = null, isFavorite = false, isEdited = false, hasLocalRecipe = false, thumbnailUrl = "",
            previewUrl = sample.previewUrl, apiKey = sample.apiKey,
        )
    }

    private fun <T> run(block: suspend () -> T): T = runBlocking { withTimeout(60_000) { block() } }

    private fun stored(index: Int, recipe: EditRecipe.() -> EditRecipe) {
        val id = photo(index).id
        recipes.stored[id] = EditRecipe(assetId = id, originalChecksum = "", createdAt = now, updatedAt = now).recipe()
    }

    @Test
    fun `pasting writes only the copied parts over each photo, and keeps what each had`() {
        stored(0) { copy(geometry = Geometry(straighten = 3f)) }
        stored(1) { copy(tone = tone.copy(contrast = -0.2f)) }
        val copied = EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(exposure = 0.8f))
        CopiedEdits.copy(CopiedEdit(copied, setOf(RecipePart.EXPOSURE)))

        val before = run { listOf(batch.apply(photo(0), BatchRecipe.Copied), batch.apply(photo(1), BatchRecipe.Copied)) }

        val first = recipes.stored.getValue(photo(0).id)
        val second = recipes.stored.getValue(photo(1).id)
        assertEquals(0.8f, first.tone.exposure)
        assertEquals("the geometry was not copied", 3f, first.geometry.straighten)
        assertEquals(0.8f, second.tone.exposure)
        assertEquals("the contrast was not copied", -0.2f, second.tone.contrast)
        assertEquals("what undoing needs", 0f, before[0].tone.exposure)
        assertEquals(-0.2f, before[1].tone.contrast)
        assertEquals("an editor for each photo", 2, editorsMade)
    }

    @Test
    fun `a photo never edited gets a recipe of its own`() {
        CopiedEdits.copy(CopiedEdit(EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(exposure = 0.5f)), RecipePart.LOOK))

        run { batch.apply(photo(2), BatchRecipe.Copied) }

        val recipe = recipes.stored.getValue(photo(2).id)
        assertEquals(photo(2).id, recipe.assetId)
        assertEquals(0.5f, recipe.tone.exposure)
    }

    @Test
    fun `undoing puts back the recipe each photo had`() {
        stored(0) { copy(tone = tone.copy(exposure = -0.3f)) }
        CopiedEdits.copy(CopiedEdit(EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(exposure = 1f)), RecipePart.LOOK))
        val before = run { batch.apply(photo(0), BatchRecipe.Copied) }
        assertEquals(1f, recipes.stored.getValue(photo(0).id).tone.exposure)

        run { batch.restore(photo(0), before) }

        val restored = recipes.stored.getValue(photo(0).id)
        assertEquals(-0.3f, restored.tone.exposure)
        assertTrue("a newer stamp, so sync takes it over the batch", restored.updatedAt > now)
    }

    /** The photo opened as on screen, once it has been read. */
    private fun opened(index: Int): EditorViewModel = newEditor().also { editor ->
        editor.open(PhotoEditTarget.Asset(photo(index).toEditorAsset()))
        run { editor.awaitOpenedForBatch() }
    }

    @Test
    fun `opening a photo after a batch shows its step, and undoing it gives back the recipe from before`() {
        stored(0) { copy(tone = tone.copy(exposure = -0.3f)) }
        CopiedEdits.copy(CopiedEdit(EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(exposure = 1f)), RecipePart.LOOK))
        run { batch.apply(photo(0), BatchRecipe.Copied) }

        val editor = opened(0)
        try {
            val state = editor.state.value
            assertEquals("the photo's zero point, then the batch", 2, state.history.size)
            assertEquals(1, state.historyIndex)
            assertTrue(state.canUndo)
            assertEquals(-0.3f, state.history[0].recipe.tone.exposure)

            editor.undo()

            assertEquals(-0.3f, editor.state.value.recipe!!.tone.exposure)
        } finally {
            editor.closeForBatch()
        }
    }

    @Test
    fun `a photo edited before goes back to the original in one step, which undo takes back`() {
        stored(0) { copy(tone = tone.copy(exposure = 0.9f), geometry = Geometry(straighten = 3f)) }
        val editor = opened(0)
        try {
            assertTrue(editor.canReset(ResetTarget.ALL))
            assertTrue("nothing changed since it opened", !editor.canReset(ResetTarget.TO_OPEN))

            editor.reset(ResetTarget.ALL)

            assertEquals(0f, editor.state.value.recipe!!.tone.exposure)
            assertEquals(0f, editor.state.value.recipe!!.geometry.straighten)
            assertEquals(2, editor.state.value.history.size)
            assertTrue(editor.canReset(ResetTarget.TO_OPEN))

            editor.undo()

            assertEquals(0.9f, editor.state.value.recipe!!.tone.exposure)
        } finally {
            editor.closeForBatch()
        }
    }

    @Test
    fun `a named version comes back as a step of the history, and is shown before it is applied`() {
        stored(0) { copy(tone = tone.copy(exposure = 0.4f)) }
        val editor = opened(0)
        try {
            editor.createVersion("Warm")
            val kept = recipes.versions.value.getValue(photo(0).id).single()
            assertEquals("Warm", kept.name)
            assertEquals("the version holds the look, not the photo", "", kept.recipe.assetId)
            editor.reset(ResetTarget.ALL)
            assertEquals(0f, editor.state.value.recipe!!.tone.exposure)

            editor.previewVersion(kept.id)
            assertEquals(0.4f, editor.state.value.renderParameters.exposure)
            assertEquals("showing changes nothing in the edit", 0f, editor.state.value.recipe!!.tone.exposure)

            editor.applyVersion(kept.id)

            assertEquals(0.4f, editor.state.value.recipe!!.tone.exposure)
            assertNull(editor.state.value.previewRecipe)
            assertEquals(photo(0).id, editor.state.value.recipe!!.assetId)
            editor.undo()
            assertEquals(0f, editor.state.value.recipe!!.tone.exposure)
        } finally {
            editor.closeForBatch()
        }
    }

    @Test
    fun `the edit a batch replaces is kept as an automatic version, and a photo never edited keeps none`() {
        stored(0) { copy(tone = tone.copy(exposure = -0.3f)) }
        CopiedEdits.copy(CopiedEdit(EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(exposure = 1f)), RecipePart.LOOK))

        run { batch.apply(photo(0), BatchRecipe.Copied) }
        run { batch.apply(photo(2), BatchRecipe.Copied) }

        val kept = recipes.versions.value.getValue(photo(0).id).single()
        assertTrue(kept.automatic)
        assertEquals(VersionReason.BATCH, kept.reason)
        assertEquals(-0.3f, kept.recipe.tone.exposure)
        assertTrue(recipes.versions.value[photo(2).id].orEmpty().isEmpty())
    }

    @Test
    fun `the batch's step is gone once the photo is edited since, or the batch undone`() {
        CopiedEdits.copy(CopiedEdit(EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now, tone = Tone(exposure = 1f)), RecipePart.LOOK))
        run { batch.apply(photo(0), BatchRecipe.Copied) }
        run { batch.apply(photo(1), BatchRecipe.Copied) }
        assertNull("a photo never edited goes back to no recipe", recipes.steps.getValue(photo(1).id).before)

        // Another device's edit arrives over the batch's.
        recipes.stored[photo(0).id] = recipes.stored.getValue(photo(0).id).let { it.copy(tone = it.tone.copy(exposure = 0.1f)) }
        val edited = opened(0)
        try {
            assertEquals(1, edited.state.value.history.size)
            assertTrue(!edited.state.value.canUndo)
        } finally {
            edited.closeForBatch()
        }

        val previous = recipes.stored.getValue(photo(1).id)
        run { batch.restore(photo(1), previous) }
        assertNull(recipes.steps[photo(1).id])
    }

    @Test
    fun `a saved recipe applies the parts it was saved with, and is stamped once`() {
        stored(0) { copy(tone = tone.copy(exposure = 0.2f)) }

        run { batch.apply(photo(0), BatchRecipe.Saved("warm")) }
        assertNull("applying does not stamp it; the library does once per batch", savedRecipes.stored.getValue("warm").usedAt)
        run { batch.recordUse(BatchRecipe.Saved("warm")) }

        val recipe = recipes.stored.getValue(photo(0).id)
        assertEquals(0.4f, recipe.tone.contrast)
        assertEquals(0.2f, recipe.tone.exposure)
        assertNotNull(savedRecipes.stored.getValue("warm").usedAt)
    }

    @Test
    fun `an app filter never touches the geometry`() {
        stored(0) { copy(geometry = Geometry(straighten = 4f)) }
        val filter = BUILT_IN_RECIPES.first()

        run { batch.apply(photo(0), BatchRecipe.BuiltIn(filter.id)) }
        run { batch.recordUse(BatchRecipe.BuiltIn(filter.id)) }

        assertEquals(4f, recipes.stored.getValue(photo(0).id).geometry.straighten)
        assertNotNull(savedRecipes.marks.getValue(filter.id).usedAt)
    }

    @Test
    fun `copying from the selection fills the app's copied edit with the parts chosen`() {
        stored(0) { copy(tone = tone.copy(exposure = 0.6f)) }

        run { batch.copy(photo(0), setOf(RecipePart.EXPOSURE)) }

        val copied = checkNotNull(CopiedEdits.edit.value)
        assertEquals(setOf(RecipePart.EXPOSURE), copied.parts)
        assertEquals(0.6f, copied.recipe.tone.exposure)
    }

    @Test
    fun `a photo that cannot be opened fails and nothing is saved`() {
        CopiedEdits.copy(CopiedEdit(EditRecipe(assetId = "", originalChecksum = "", createdAt = now, updatedAt = now), RecipePart.LOOK))
        val missing = photo(0).copy(id = "imago:nowhere:1", fileName = "missing.jpg", previewUrl = "file:///nowhere/missing.jpg")

        try {
            run { batch.apply(missing, BatchRecipe.Copied) }
            fail("a photo that cannot be read cannot be edited")
        } catch (expected: Exception) {
            assertTrue(recipes.stored.isEmpty())
        }
    }
}
