package eu.studio742.imago.feature.editor

import eu.studio742.imago.core.model.CURRENT_PROCESS_VERSION
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.RAW_RENDERING_HEADROOM
import eu.studio742.imago.core.model.developedAsRaw
import eu.studio742.imago.core.model.rawExposure
import eu.studio742.imago.core.model.rawRendering

/** The history's "Reset" menu, as Lightroom's: how far back each choice goes. */
enum class ResetTarget {
    /** The photo as it came, crop and geometry included. */
    ALL,

    /** Every adjustment undone; the crop, the geometry and a video's cut stay. */
    ADJUSTMENTS,

    /** What the photo had when it was opened. */
    TO_OPEN,
}

/**
 * The recipe [target] gives back on the photo [current] edits, or null when it would change nothing.
 *
 * What belongs to the photo and not to the edit stays whatever the choice: the record of its export,
 * and how its RAW was developed — the engine, the rendering and the exposure measured on it — so that
 * resetting does not decode it again for nothing. The lens corrections written in the RAW go back to on,
 * as a RAW opened for the first time has them.
 */
internal fun resetRecipe(current: EditRecipe, opened: EditRecipe, target: ResetTarget, now: String): EditRecipe? {
    val reset = when (target) {
        ResetTarget.TO_OPEN -> opened.copy(updatedAt = now)
        ResetTarget.ALL, ResetTarget.ADJUSTMENTS -> {
            val blank = EditRecipe(
                schemaVersion = current.schemaVersion,
                assetId = current.assetId,
                originalChecksum = current.originalChecksum,
                createdAt = current.createdAt,
                updatedAt = now,
                derivedAssetId = current.derivedAssetId,
                exportedLook = current.exportedLook,
            )
            val developed = current.rawDevelopment?.let { development ->
                blank.developedAsRaw(current.rawRendering(), current.rawExposure())
                    .copy(rawDevelopment = development.copy(lensCorrection = development.rendering >= RAW_RENDERING_HEADROOM))
            } ?: blank
            if (target == ResetTarget.ALL) {
                developed
            } else {
                developed.copy(
                    processVersion = CURRENT_PROCESS_VERSION,
                    geometry = current.geometry.activeAtProcess(current.processVersion),
                    video = current.video,
                )
            }
        }
    }
    return reset.takeUnless { it.copy(updatedAt = current.updatedAt) == current }
}
