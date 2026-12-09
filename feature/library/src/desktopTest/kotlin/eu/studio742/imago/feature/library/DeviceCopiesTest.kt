package eu.studio742.imago.feature.library

import eu.studio742.imago.core.designsystem.i18n.UiText
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.feature.library.resources.Res
import eu.studio742.imago.feature.library.resources.library_selection_saved
import eu.studio742.imago.feature.library.resources.library_selection_saved_some
import eu.studio742.imago.feature.library.resources.library_selection_saving
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class DeviceCopiesTest {
    private fun asset(localId: String) = AssetUiModel(
        id = AssetReference("server", localId).encode(),
        checksum = "", fileName = "IMG_$localId.JPG", date = "", fileCreatedAt = "", width = null, height = null,
        isFavorite = false, isEdited = false, hasLocalRecipe = false, thumbnailUrl = "", previewUrl = "", apiKey = "",
        isVideo = false,
    )

    private fun edited(localId: String) = asset(localId).let {
        it.copy(recipe = EditRecipe(assetId = it.id, originalChecksum = "", createdAt = "", updatedAt = ""))
    }

    private class Copies(val failing: Set<String> = emptySet(), val onSave: suspend () -> Unit = {}) : DeviceCopies {
        val saved = mutableListOf<Pair<String, String>>()
        override suspend fun saveOriginal(asset: AssetUiModel) = save(asset, "original")
        override suspend fun saveEdited(asset: AssetUiModel, recipe: EditRecipe) = save(asset, "edited")
        private suspend fun save(asset: AssetUiModel, kind: String) {
            onSave()
            if (asset.id in failing) error("the server lost it")
            saved += asset.fileName to kind
        }
        override suspend fun renderEdited(asset: AssetUiModel, recipe: EditRecipe, destination: File) = Unit
        override fun runInBackground(
            work: suspend (onPhase: (UiText) -> Unit) -> UiText?,
            onResult: (Result<UiText?>) -> Unit,
        ) = false
    }

    @Test
    fun eachPhotoIsSavedAsPlannedAndCounted() = runBlocking {
        val photos = listOf(edited("1"), asset("2"))
        val copies = Copies()
        val progress = mutableListOf<UiText>()

        val message = saveDeviceCopies(deviceCopyPlan(photos, edited = true), copies) { progress += it }

        assertEquals(listOf("IMG_1.JPG" to "edited", "IMG_2.JPG" to "original"), copies.saved)
        assertEquals(
            listOf(1, 2).map { UiText.Plural(Res.plurals.library_selection_saving, 2, listOf(it, 2)) },
            progress,
        )
        assertEquals(UiText.Plural(Res.plurals.library_selection_saved, 2, listOf(2)), message)
    }

    @Test
    fun aFailingPhotoDoesNotStopTheOthers() = runBlocking {
        val photos = listOf(asset("1"), asset("2"), asset("3"))
        val copies = Copies(failing = setOf(photos[1].id))

        val message = saveDeviceCopies(deviceCopyPlan(photos, edited = false), copies) {}

        assertEquals(listOf("IMG_1.JPG", "IMG_3.JPG"), copies.saved.map { it.first })
        assertEquals(UiText.Plural(Res.plurals.library_selection_saved_some, 1, listOf(2, 1)), message)
    }

    @Test
    fun nothingSavedIsAFailure() = runBlocking {
        val photo = asset("1")
        try {
            saveDeviceCopies(deviceCopyPlan(listOf(photo), edited = false), Copies(failing = setOf(photo.id))) {}
            fail("nothing was saved")
        } catch (error: IllegalStateException) {
            assertEquals("the server lost it", error.message)
        }
    }

    @Test
    fun cancellingFromTheNotificationStopsTheRest() {
        var job: Job? = null
        var calls = 0
        val copies = Copies(onSave = {
            calls++
            if (calls == 2) job?.cancel()
            // A real copy suspends while it renders: that is where cancelling lands.
            yield()
        })
        runBlocking {
            coroutineScope {
                job = launch {
                    saveDeviceCopies(deviceCopyPlan(listOf(asset("1"), asset("2"), asset("3")), edited = false), copies) {}
                }
            }
        }
        assertTrue(job!!.isCancelled)
        assertEquals(listOf("IMG_1.JPG"), copies.saved.map { it.first })
        assertEquals("the third photo is never started", 2, calls)
    }
}
