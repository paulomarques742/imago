package eu.studio742.imago.feature.library

import eu.studio742.imago.core.data.ImportActivity
import eu.studio742.imago.core.data.ImportAlbumProblem
import eu.studio742.imago.core.data.ImportPhase
import eu.studio742.imago.core.data.ImportRun
import eu.studio742.imago.core.data.ImportStackProblem
import eu.studio742.imago.core.data.ImportState
import eu.studio742.imago.core.data.ImportSummary
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.designsystem.i18n.uiPlural
import eu.studio742.imago.core.designsystem.i18n.uiText
import eu.studio742.imago.feature.library.resources.*
import org.jetbrains.compose.resources.StringResource

/** What a pass of an import says when it ends: a title, and one line for each thing to know. */
data class ImportReport(val title: StringResource, val lines: List<UiText>)

/**
 * The report of [this] pass. A stopped import says why in a line of its own, which the caller adds
 * from the cause; the others say what is on the server — or the device — and what is waiting, and for what.
 */
fun ImportRun.report(libraryName: String, toDevice: Boolean = false): ImportReport {
    val title = when (this) {
        is ImportRun.Finished -> Res.string.library_import_finished
        is ImportRun.Unfinished -> Res.string.library_import_waiting
        is ImportRun.Stopped -> Res.string.library_import_stopped
    }
    return ImportReport(title, summary.lines(libraryName, outOfSpace = this is ImportRun.Unfinished && outOfSpace, toDevice = toDevice))
}

/** What an import's state says: how much is on the server, and what waits, and for what. */
fun ImportSummary.lines(libraryName: String, outOfSpace: Boolean = false, toDevice: Boolean = false): List<UiText> = buildList {
    if (safeToFormat) {
        add(uiText(Res.string.library_import_all_on_server, libraryName))
    } else {
        add(uiPlural(if (toDevice) Res.plurals.library_import_progress_device else Res.plurals.library_import_progress, total, onServer, total))
    }
    if (paused && unsettled > 0) add(uiText(Res.string.library_import_paused))
    count(ImportState.WAITING_DIRECT_ROUTE).takeIf { it > 0 }?.let { add(uiPlural(Res.plurals.library_import_waiting_route, it)) }
    if (count(ImportState.WAITING_SOURCE) > 0) add(uiText(Res.string.library_import_waiting_source))
    if (outOfSpace) add(uiText(Res.string.library_import_out_of_space))
    count(ImportState.IN_SERVER_TRASH).takeIf { it > 0 }?.let { add(uiPlural(Res.plurals.library_import_in_trash, it)) }
    count(ImportState.UNSUPPORTED).takeIf { it > 0 }?.let {
        add(uiPlural(if (toDevice) Res.plurals.library_import_unsupported_device else Res.plurals.library_import_unsupported, it))
    }
    count(ImportState.FAILED_RETRYING).takeIf { it > 0 }?.let { add(uiPlural(Res.plurals.library_import_retrying, it)) }
    when (albumProblem) {
        ImportAlbumProblem.MISSING_PERMISSION -> add(uiText(Res.string.library_import_album_permission))
        ImportAlbumProblem.ALBUM_GONE -> add(uiText(if (toDevice) Res.string.library_import_album_gone_device else Res.string.library_import_album_gone))
        ImportAlbumProblem.FAILED -> add(uiText(Res.string.library_import_album_failed))
        null -> Unit
    }
    when (stackProblem) {
        ImportStackProblem.MISSING_PERMISSION -> add(uiText(Res.string.library_import_stack_permission))
        ImportStackProblem.FAILED -> add(uiText(if (toDevice) Res.string.library_import_stack_failed_device else Res.string.library_import_stack_failed))
        null -> Unit
    }
}

/** What a running pass is doing, as one line: the step, and which file of how many. */
fun ImportActivity.line(toDevice: Boolean = false): UiText {
    // The file at hand is counted: the first one shows as 1, not 0.
    val at = (done + 1).coerceAtMost(total)
    return when (phase) {
        ImportPhase.COPYING -> uiText(
            if (toDevice) Res.string.library_import_phase_copying_device else Res.string.library_import_phase_copying, at, total,
        )
        ImportPhase.READING -> uiText(Res.string.library_import_phase_reading, at, total)
        ImportPhase.CHECKING -> uiText(Res.string.library_import_phase_checking)
        ImportPhase.SENDING -> uiText(Res.string.library_import_phase_sending, at, total)
        ImportPhase.CONFIRMING -> uiText(Res.string.library_import_phase_confirming)
        ImportPhase.FINISHING -> uiText(Res.string.library_import_phase_finishing)
    }
}
