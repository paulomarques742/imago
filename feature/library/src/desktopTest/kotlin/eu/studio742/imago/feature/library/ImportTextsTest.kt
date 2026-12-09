package eu.studio742.imago.feature.library

import eu.studio742.imago.core.data.ImportRun
import eu.studio742.imago.core.data.ImportStackProblem
import eu.studio742.imago.core.data.ImportState
import eu.studio742.imago.core.data.ImportSummary
import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.feature.library.resources.*
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportTextsTest {
    @Test fun aFinishedImportWithEverythingOnTheServerSaysSo() {
        val report = ImportRun.Finished(summary(ImportState.CONFIRMED to 3, ImportState.ALREADY_ON_SERVER to 1)).report("Home")

        assertEquals(Res.string.library_import_finished, report.title)
        assertEquals(listOf(UiText.Resource(Res.string.library_import_all_on_server, listOf("Home"))), report.lines)
    }

    /** A refused format settles the import, but the card is not all on the server: it says how many. */
    @Test fun aFinishedImportWithARefusedFormatDoesNotSayEverythingIsThere() {
        val report = ImportRun.Finished(summary(ImportState.CONFIRMED to 2, ImportState.UNSUPPORTED to 1)).report("Home")

        assertEquals(
            listOf(
                UiText.Plural(Res.plurals.library_import_progress, 3, listOf(2, 3)),
                UiText.Plural(Res.plurals.library_import_unsupported, 1),
            ),
            report.lines,
        )
    }

    /**
     * «Can format» only with every file confirmed or already there: a single file in any other state,
     * next to a thousand confirmed ones, keeps it from being said.
     */
    @Test fun theCardCanBeFormattedOnlyWithEveryFileOnTheServer() {
        val onServer = listOf(ImportState.CONFIRMED, ImportState.ALREADY_ON_SERVER)
        for (state in ImportState.entries) {
            val summary = summary(ImportState.CONFIRMED to 1000, state to 1)
            val says = UiText.Resource(Res.string.library_import_all_on_server, listOf("Home")) in summary.lines("Home")
            assertEquals(state.name, state in onServer, summary.safeToFormat)
            assertEquals(state.name, state in onServer, says)
        }
        assertEquals(false, summary().safeToFormat)
    }

    @Test fun aPausedImportSaysItIsPaused() {
        val summary = ImportSummary(mapOf(ImportState.CONFIRMED to 1, ImportState.PENDING to 2), paused = true)
        assertEquals(UiText.Resource(Res.string.library_import_paused), summary.lines("Home")[1])
    }

    @Test fun pairsNotStackedAreSaidWithoutTakingAwayThatTheFilesAreThere() {
        val summary = ImportSummary(mapOf(ImportState.CONFIRMED to 2), stackProblem = ImportStackProblem.MISSING_PERMISSION)

        assertEquals(
            listOf(
                UiText.Resource(Res.string.library_import_all_on_server, listOf("Home")),
                UiText.Resource(Res.string.library_import_stack_permission),
            ),
            summary.lines("Home"),
        )
    }

    @Test fun aPausedImportSaysWhatEachFileWaitsFor() {
        val run = ImportRun.Unfinished(
            summary(
                ImportState.CONFIRMED to 4,
                ImportState.WAITING_DIRECT_ROUTE to 2,
                ImportState.WAITING_SOURCE to 1,
                ImportState.IN_SERVER_TRASH to 1,
                ImportState.FAILED_RETRYING to 1,
            ),
            cause = IOException("offline"),
            outOfSpace = true,
        )

        val report = run.report("Home")

        assertEquals(Res.string.library_import_waiting, report.title)
        assertEquals(
            listOf(
                UiText.Plural(Res.plurals.library_import_progress, 9, listOf(4, 9)),
                UiText.Plural(Res.plurals.library_import_waiting_route, 2),
                UiText.Resource(Res.string.library_import_waiting_source),
                UiText.Resource(Res.string.library_import_out_of_space),
                UiText.Plural(Res.plurals.library_import_in_trash, 1),
                UiText.Plural(Res.plurals.library_import_retrying, 1),
            ),
            report.lines,
        )
    }

    /** Into the device nothing is on a server: the lines speak of copies, formats and folders of the device. */
    @Test fun anImportIntoTheDeviceSpeaksOfTheDevice() {
        val summary = ImportSummary(
            mapOf(ImportState.CONFIRMED to 2, ImportState.UNSUPPORTED to 1),
            eu.studio742.imago.core.data.ImportAlbumProblem.ALBUM_GONE,
        )

        val report = ImportRun.Finished(summary).report("this device", toDevice = true)

        assertEquals(
            listOf(
                UiText.Plural(Res.plurals.library_import_progress_device, 3, listOf(2, 3)),
                UiText.Plural(Res.plurals.library_import_unsupported_device, 1),
                UiText.Resource(Res.string.library_import_album_gone_device),
            ),
            report.lines,
        )
    }

    /** The album list gives ids with their library; the import needs the library's own. */
    @Test fun theAlbumChosenIsNamedAsItsLibraryKnowsIt() {
        val encoded = eu.studio742.imago.core.model.AssetReference("library-1", "album-9").encode()

        assertEquals("album-9", ImportViewModel.localAlbumId(encoded))
        assertEquals("album-9", ImportViewModel.localAlbumId("album-9"))
    }

    private fun summary(vararg counts: Pair<ImportState, Int>) = ImportSummary(counts.toMap())
}
