package eu.studio742.imago.feature.library

import androidx.compose.runtime.Composable
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.RecipePart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive

/**
 * An edit copied from one photo, waiting to be pasted on others. [recipe] has already left its photo:
 * its white balance carries the light it stands for, and its generated masks carry no weights.
 */
data class CopiedEdit(val recipe: EditRecipe, val parts: Set<RecipePart>)

/**
 * The copied edit, for as long as the app runs. It belongs to the app, not to a screen: what is copied
 * in the editor is pasted on the library's selection, and the other way round. It is not saved, as
 * the system clipboard is not.
 */
object CopiedEdits {
    private val current = MutableStateFlow<CopiedEdit?>(null)
    val edit: StateFlow<CopiedEdit?> = current.asStateFlow()

    fun copy(edit: CopiedEdit) {
        current.value = edit
    }

    fun clear() {
        current.value = null
    }
}

/** What a batch writes over the selection. */
sealed interface BatchRecipe {
    /** The [CopiedEdits] edit, with the parts it was copied with. */
    data object Copied : BatchRecipe

    data class Saved(val id: String) : BatchRecipe

    /** One of the app's filters. */
    data class BuiltIn(val id: String) : BatchRecipe
}

/**
 * Editing many photos at once from the library's selection. The editor does it, a photo at a time, as
 * if each had been opened and pasted on by hand: a RAW's light, an Auto white balance and the generated
 * masks are only known with the photo decoded. Null where nothing edits photos.
 */
interface BatchEditing {
    /**
     * The recipe library, whole, over the screen: each recipe previewed on [photo], the first of the
     * selection. Choosing one hands it to [onPick]; nothing is applied here.
     */
    @Composable
    fun RecipePicker(photo: AssetUiModel, onPick: (BatchRecipe) -> Unit, onDismiss: () -> Unit)

    /**
     * Writes [recipe] over [asset] and returns the recipe the photo had, for [restore]. Throws when the
     * photo could not be opened or the edit could not be completed on it.
     */
    suspend fun apply(asset: AssetUiModel, recipe: BatchRecipe): EditRecipe

    /** Stamps [recipe] as just used, once per batch: the recipe library's "Recent" reads it. */
    suspend fun recordUse(recipe: BatchRecipe)

    /** Puts back the recipe [apply] returned. */
    suspend fun restore(asset: AssetUiModel, previous: EditRecipe)

    /** Copies [asset]'s edit, with [parts], into [CopiedEdits]. */
    suspend fun copy(asset: AssetUiModel, parts: Set<RecipePart>)

    /** The parts the copy dialog opens with: the last ones chosen, here or in the editor. */
    fun rememberedParts(): Set<RecipePart>

    /**
     * Sends each of [photos]' edits to the Immich library [libraryId], stacked with its original where
     * the photo is from that library, as the editor's export does. It carries on when the app is left,
     * with the system's notice where there is one. [onProgress] hears which photo it is on; [onFinished]
     * hears the sentence that sums it up, or why nothing could be sent. Returns false, and does nothing,
     * while another export runs.
     */
    fun exportToImmich(
        photos: List<AssetUiModel>,
        libraryId: String,
        onProgress: (UiText) -> Unit,
        onFinished: (Result<UiText?>) -> Unit,
    ): Boolean

    /** The editor's dialog for choosing what a copy takes. */
    @Composable
    fun CopyPartsDialog(initial: Set<RecipePart>, onDismiss: () -> Unit, onCopy: (Set<RecipePart>) -> Unit)
}

/** What undoing a batch needs: each photo it changed, with the recipe it had before. */
data class BatchUndo(val message: UiText, val photos: List<Photo>) {
    data class Photo(val asset: AssetUiModel, val previous: EditRecipe)
}

/** What a batch did: the photos it changed, and the last reason one of them could not be. */
internal data class BatchOutcome(val applied: List<BatchUndo.Photo>, val failure: Throwable?)

/**
 * Runs [apply] over each of [photos] in turn, telling [onProgress] which one it is on. A photo that
 * fails does not stop the others; only cancelling the whole batch does.
 */
internal suspend fun applyEach(
    photos: List<AssetUiModel>,
    onProgress: (Int) -> Unit,
    apply: suspend (AssetUiModel) -> EditRecipe,
): BatchOutcome {
    val applied = mutableListOf<BatchUndo.Photo>()
    var failure: Throwable? = null
    photos.forEachIndexed { index, asset ->
        onProgress(index + 1)
        try {
            applied += BatchUndo.Photo(asset, apply(asset))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            // A photo's own work being cancelled is that photo failing; the batch being cancelled is not.
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) throw cancelled
            failure = cancelled
        } catch (error: Exception) {
            failure = error
        }
    }
    return BatchOutcome(applied, failure)
}

/** The photos of [selection] a recipe can go on: the editor works on still images only. */
internal fun batchTargets(selection: List<AssetUiModel>): List<AssetUiModel> = selection.filterNot { it.isVideo }

/** How one photo's edit reached Immich. */
enum class ImmichExportOutcome {
    /** Stacked with its original, as the cover. */
    STACKED,

    /** Sent, with nothing to stack it with. */
    SENT,

    /** Immich already had this very file. */
    DUPLICATE,

    /** Sent, but Immich would not stack it: it sits apart from the original. */
    NOT_STACKED,

    /** Sent to a library other than the photo's own, where there is no original to stack it with. */
    OTHER_LIBRARY,
}

/** The photos of [selection] whose edits can go to Immich: still images with an edit to render. */
internal fun immichExportTargets(selection: List<AssetUiModel>): List<AssetUiModel> =
    batchTargets(selection).filter { it.recipe != null }
