package eu.studio742.imago.feature.editor

import androidx.compose.runtime.Composable
import eu.studio742.imago.core.data.ConfigurationRepository
import eu.studio742.imago.core.data.SavedRecipeRepository
import eu.studio742.imago.core.model.BUILT_IN_RECIPES
import eu.studio742.imago.core.model.BuiltInRecipeMark
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.RecipePart
import eu.studio742.imago.feature.library.AssetUiModel
import eu.studio742.imago.feature.library.BatchEditing
import eu.studio742.imago.feature.library.BatchRecipe
import eu.studio742.imago.feature.library.CopiedEdits
import coil3.PlatformContext
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.designsystem.i18n.uiPlural
import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.model.diagnostics.DiagnosticArea
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import eu.studio742.imago.core.model.diagnostics.LocalDiagnostics
import eu.studio742.imago.feature.editor.resources.Res
import eu.studio742.imago.feature.editor.resources.editor_batch_export_failed
import eu.studio742.imago.feature.editor.resources.editor_batch_exported
import eu.studio742.imago.feature.editor.resources.editor_batch_exported_apart
import eu.studio742.imago.feature.editor.resources.editor_batch_exporting
import eu.studio742.imago.feature.library.ImmichExportOutcome
import eu.studio742.imago.core.immich.generated.ImmichKeyPermissions
import eu.studio742.imago.core.immich.requirePermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.time.Instant

/**
 * The library's batch, done by the editor itself: each photo is opened in an editor with no screen,
 * given the recipe as the paste button gives it, and saved. Whatever pasting by hand knows about a
 * photo — a RAW's light, an Auto white balance, the generated masks, a first development — the batch
 * knows too, because it is the same code.
 *
 * @param newEditor a fresh editor for each photo; it is closed when the photo is done.
 */
class EditorBatchEditing(
    private val newEditor: () -> EditorViewModel,
    private val savedRecipes: SavedRecipeRepository,
    private val configuration: ConfigurationRepository,
    /** For [PhotoExports]: on Android, the service that keeps a long export alive. */
    private val context: PlatformContext,
    private val immichApi: ImmichApi,
) : BatchEditing {

    @Composable
    override fun RecipePicker(photo: AssetUiModel, onPick: (BatchRecipe) -> Unit, onDismiss: () -> Unit) =
        BatchRecipeLibrary(photo, newEditor, onPick, onDismiss)

    override suspend fun apply(asset: AssetUiModel, recipe: BatchRecipe): EditRecipe = withEditor(asset) { editor ->
        val before = editor.awaitOpenedForBatch()
        when (recipe) {
            BatchRecipe.Copied -> {
                val copied = checkNotNull(CopiedEdits.edit.value) { "Nothing was copied" }
                editor.applyForBatch(copied.recipe, copied.parts, fromPhoto = true)
            }
            is BatchRecipe.Saved -> {
                val saved = checkNotNull(savedRecipes.list().firstOrNull { it.id == recipe.id }) { "The recipe is gone" }
                editor.applyForBatch(saved.recipe, saved.appliedParts, fromPhoto = true)
            }
            // The app's filters are looks: they never crop, tilt or mask the photo they are put on.
            is BatchRecipe.BuiltIn -> {
                val builtIn = checkNotNull(BUILT_IN_RECIPES.firstOrNull { it.id == recipe.id }) { "Unknown filter" }
                editor.applyForBatch(builtIn.recipe, RecipePart.BUILT_IN, fromPhoto = false)
            }
        }
        before
    }

    override suspend fun recordUse(recipe: BatchRecipe) {
        val now = Instant.now().toString()
        when (recipe) {
            BatchRecipe.Copied -> Unit
            is BatchRecipe.Saved -> savedRecipes.list().firstOrNull { it.id == recipe.id }
                ?.let { savedRecipes.save(it.copy(usedAt = now)) }
            is BatchRecipe.BuiltIn -> {
                val mark = savedRecipes.builtInMarks().firstOrNull { it.id == recipe.id } ?: BuiltInRecipeMark(recipe.id)
                savedRecipes.saveBuiltInMark(mark.copy(usedAt = now))
            }
        }
    }

    override suspend fun restore(asset: AssetUiModel, previous: EditRecipe) = withEditor(asset) { editor ->
        editor.awaitOpenedForBatch()
        editor.restoreForBatch(previous)
    }

    override suspend fun copy(asset: AssetUiModel, parts: Set<RecipePart>) = withEditor(asset) { editor ->
        editor.awaitOpenedForBatch()
        editor.copyCurrentRecipe(parts)
    }

    override fun exportToImmich(
        photos: List<AssetUiModel>,
        libraryId: String,
        onProgress: (UiText) -> Unit,
        onFinished: (Result<UiText?>) -> Unit,
    ): Boolean = PhotoExports.start(
        context,
        work = { onPhase ->
            // Asked once, before the first photo takes seconds to render: a key that cannot upload hears it now.
            immichApi.requirePermission(configuration.source(libraryId).connection(), ImmichKeyPermissions.UPLOAD_ASSET)
            val outcomes = mutableListOf<ImmichExportOutcome>()
            var failure: Exception? = null
            photos.forEachIndexed { index, asset ->
                val phase = uiPlural(Res.plurals.editor_batch_exporting, photos.size, index + 1, photos.size)
                onPhase(phase)
                onProgress(phase)
                try {
                    outcomes += withEditor(asset) { editor ->
                        editor.awaitOpenedForBatch()
                        editor.exportToImmichForBatch(libraryId)
                    }
                } catch (cancelled: CancellationException) {
                    if (!currentCoroutineContext().isActive) throw cancelled
                    failure = cancelled
                } catch (error: Exception) {
                    // One photo of many: the person is told how many, the support log why.
                    LocalDiagnostics.failure(DiagnosticArea.EXPORT, error, DiagnosticOperation.PHOTO_EXPORT)
                    failure = error
                }
            }
            if (outcomes.isEmpty()) throw failure ?: IllegalStateException("Nothing was exported")
            batchExportMessage(outcomes, failed = photos.size - outcomes.size)
        },
        onResult = onFinished,
    )

    override fun rememberedParts(): Set<RecipePart> = configuration.rememberedRecipeParts()

    @Composable
    override fun CopyPartsDialog(initial: Set<RecipePart>, onDismiss: () -> Unit, onCopy: (Set<RecipePart>) -> Unit) =
        CopyRecipeDialog(initial, onDismiss, onCopy)

    private suspend fun <T> withEditor(asset: AssetUiModel, block: suspend (EditorViewModel) -> T): T {
        val editor = newEditor()
        try {
            editor.open(PhotoEditTarget.Asset(asset.toEditorAsset()))
            return block(editor)
        } finally {
            editor.closeForBatch()
        }
    }
}

internal fun AssetUiModel.toEditorAsset() = EditorAsset(
    id = id,
    checksum = checksum,
    fileName = fileName,
    previewUrl = previewUrl,
    apiKey = apiKey,
    fileCreatedAt = fileCreatedAt,
)

/** The sentence a batch export ends with: how many went, how many sit apart from their originals, how many failed. */
internal fun batchExportMessage(outcomes: List<ImmichExportOutcome>, failed: Int): UiText {
    val apart = outcomes.count { it == ImmichExportOutcome.NOT_STACKED }
    return UiText.Joined(
        listOfNotNull(
            uiPlural(Res.plurals.editor_batch_exported, outcomes.size, outcomes.size),
            apart.takeIf { it > 0 }?.let { uiPlural(Res.plurals.editor_batch_exported_apart, it, it) },
            failed.takeIf { it > 0 }?.let { uiPlural(Res.plurals.editor_batch_export_failed, it, it) },
        ),
        separator = " ",
    )
}
