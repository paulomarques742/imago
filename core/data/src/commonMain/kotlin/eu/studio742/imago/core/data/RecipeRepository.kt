package eu.studio742.imago.core.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.RecipeConflictVersion
import eu.studio742.imago.core.model.RecipeVersion

interface RecipeRepository {
    suspend fun get(assetId: String): EditRecipe?
    suspend fun save(recipe: EditRecipe)

    /** The versions of this photo that lost conflicts with other devices. */
    fun conflicts(assetId: String): Flow<List<RecipeConflictVersion>> = flowOf(emptyList())

    /** The last batch's step on this photo, kept on this device only; null when there is none. */
    suspend fun batchStep(assetId: String): BatchStep? = null

    suspend fun saveBatchStep(assetId: String, step: BatchStep) = Unit

    suspend fun forgetBatchStep(assetId: String) = Unit

    /** The versions of this photo's edit, the most recent first. */
    fun versions(assetId: String): Flow<List<RecipeVersion>> = flowOf(emptyList())

    /**
     * Keeps [version] for this photo, and lets the oldest automatic ones go past
     * [eu.studio742.imago.core.model.AUTOMATIC_VERSIONS_KEPT]. False when the photo has no identity to
     * keep it by: an opened file, or an original that could not be read.
     */
    suspend fun saveVersion(assetId: String, version: RecipeVersion): Boolean = false

    suspend fun deleteVersion(assetId: String, versionId: String) = Unit
}

/**
 * A batch from the library on one photo: the recipe it found ([before], null on a photo never edited)
 * and the one it saved ([after]). The step holds only while the photo still has [after].
 */
data class BatchStep(val before: EditRecipe?, val after: EditRecipe, val appliedAt: String)

