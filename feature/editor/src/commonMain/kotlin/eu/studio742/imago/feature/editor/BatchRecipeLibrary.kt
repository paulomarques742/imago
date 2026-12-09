package eu.studio742.imago.feature.editor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.studio742.imago.core.designsystem.ImagoUi
import eu.studio742.imago.core.model.SavedRecipe
import eu.studio742.imago.core.model.CURRENT_RAW_RENDERING
import eu.studio742.imago.core.model.rawExposure
import eu.studio742.imago.core.model.rawRendering
import eu.studio742.imago.feature.editor.resources.*
import eu.studio742.imago.feature.library.AssetUiModel
import eu.studio742.imago.feature.library.BatchRecipe
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** Where the previews of the batch's recipe library stand: the photo being read, ready, or unreadable. */
private sealed interface PreviewSource {
    data object Loading : PreviewSource
    data class Ready(val assetId: String) : PreviewSource
    data object Failed : PreviewSource
}

/**
 * The recipe library, whole, for the library's selection: the same tabs, collections, favourites and
 * community as the one in the bottom bar. Each recipe is shown applied to the first photo chosen, read
 * as the editor reads it — a RAW developed, its camera's light known — so the tiles show what the batch
 * will do. Tapping one applies it to the selection instead of opening it.
 */
@Composable
internal fun BatchRecipeLibrary(
    photo: AssetUiModel,
    newEditor: () -> EditorViewModel,
    onPick: (BatchRecipe) -> Unit,
    onDismiss: () -> Unit,
    viewModel: RecipeLibraryViewModel = recipeLibraryViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<SavedRecipe?>(null) }
    var deleting by remember { mutableStateOf<SavedRecipe?>(null) }
    val community = rememberCommunityRecipesController()

    val source by produceState<PreviewSource>(PreviewSource.Loading, photo.id) {
        val editor = newEditor()
        value = try {
            editor.open(PhotoEditTarget.Asset(photo.toEditorAsset()))
            val opened = editor.state.first { it.bitmap != null || it.error != null }
            val bitmap = opened.bitmap
            if (bitmap == null) {
                PreviewSource.Failed
            } else {
                // As the editor does with the photo it has open: the previews are of these very pixels.
                RecipePreviewCache.setSource(photo.id, bitmap, opened.highPrecisionSource,
                    opened.recipe?.rawRendering() ?: CURRENT_RAW_RENDERING, opened.recipe?.rawExposure() ?: 0f, opened.cameraLight)
                PreviewSource.Ready(photo.id)
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            PreviewSource.Failed
        } finally {
            editor.closeForBatch()
        }
    }
    // A photo that cannot be read still leaves a grid that shows what each recipe does: over a sample.
    val sampleIndex = remember { (0 until SAMPLE_COUNT).random() }
    val sample = if (source == PreviewSource.Failed) rememberSampleRecipeSource(sampleIndex) else null
    val previewId = (source as? PreviewSource.Ready)?.assetId ?: sample

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = ImagoUi.colors.background) {
            RecipeLibraryScreen(
                saved = state.recipes.toCards(),
                builtIn = builtInCards(state.builtInMarks),
                isLoading = state.isLoading,
                assetId = previewId,
                onBack = onDismiss,
                onSelect = { card -> onPick(if (card.isBuiltIn) BatchRecipe.BuiltIn(card.id) else BatchRecipe.Saved(card.id)) },
                onToggleFavorite = { card ->
                    if (card.isBuiltIn) viewModel.toggleBuiltInFavorite(card.id) else viewModel.toggleFavorite(card.id)
                },
                onRename = { card -> renaming = state.recipes.firstOrNull { it.id == card.id } },
                onDuplicate = { viewModel.duplicate(it.id) },
                onDelete = { card -> deleting = state.recipes.firstOrNull { it.id == card.id } },
                // A recipe is made from a photo, in the editor: here there is only the selection.
                onCreate = null,
                community = if (community.available) { modifier -> CommunityRecipesTab(community, modifier) } else null,
            )
        }
        CommunityRecipeDialog(community, previewId, onOwnPhoto = source is PreviewSource.Ready, library = state.recipes, save = viewModel::addCopied)
        renaming?.let { recipe ->
            RecipeDetailsDialog(
                title = stringResource(Res.string.editor_organize_recipe),
                initialName = recipe.name,
                initialCollection = recipe.collection,
                collections = state.recipes.collections(),
                confirmLabel = stringResource(Res.string.editor_save_changes),
                onDismiss = { renaming = null },
                onConfirm = { name, collection, parts ->
                    viewModel.rename(recipe.id, name, collection, parts)
                    renaming = null
                },
                initialParts = recipe.appliedParts,
            )
        }
        deleting?.let { recipe ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text(stringResource(Res.string.editor_delete_recipe_question)) },
                text = { Text(stringResource(Res.string.editor_recipe_delete_body, recipe.name)) },
                confirmButton = {
                    TextButton(onClick = { viewModel.delete(recipe.id); deleting = null }) {
                        Text(stringResource(Res.string.editor_delete), color = ImagoUi.colors.danger)
                    }
                },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(Res.string.editor_cancel)) } },
            )
        }
    }
}
