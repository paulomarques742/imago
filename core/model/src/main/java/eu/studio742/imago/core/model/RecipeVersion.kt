package eu.studio742.imago.core.model

/** Why the app kept a version on its own: what was about to change the photo. */
enum class VersionReason { BATCH, RECIPE, PASTE, RESET }

/**
 * A version of one photo's edit, kept in its history to go back to: one the person named, or one the
 * app kept on its own ([automatic], with the [reason]) before something replaced the edit.
 *
 * [recipe] belongs to no photo — no asset, no checksum, no export — so that the same version applies
 * to the photo wherever it is.
 */
data class RecipeVersion(
    val id: String,
    val name: String?,
    val automatic: Boolean,
    val reason: VersionReason?,
    val recipe: EditRecipe,
    val createdAt: String,
)

/** How many versions the app keeps on its own per photo; the oldest go first. Named ones never go. */
const val AUTOMATIC_VERSIONS_KEPT = 20

/** [this] as a version holds it: the look, without the photo it was on. */
fun EditRecipe.forVersion(): EditRecipe = copy(assetId = "", originalChecksum = "", derivedAssetId = null, exportedLook = null)
