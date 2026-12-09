package eu.studio742.imago.feature.library

import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.RecipePart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchEditingTest {
    private fun asset(localId: String, isVideo: Boolean = false) = AssetUiModel(
        id = AssetReference("server", localId).encode(),
        checksum = "",
        fileName = "IMG_$localId.JPG",
        date = "",
        fileCreatedAt = "",
        width = null,
        height = null,
        isFavorite = false,
        isEdited = false,
        hasLocalRecipe = false,
        thumbnailUrl = "",
        previewUrl = "",
        apiKey = "",
        isVideo = isVideo,
    )

    private fun before(asset: AssetUiModel) = EditRecipe(assetId = asset.id, originalChecksum = "", createdAt = "", updatedAt = "")

    @After fun tearDown() = CopiedEdits.clear()

    @Test
    fun aFailingPhotoDoesNotStopTheOthers() = runBlocking {
        val photos = listOf(asset("1"), asset("2"), asset("3"))
        val progress = mutableListOf<Int>()

        val outcome = applyEach(photos, { progress += it }) { photo ->
            if (photo == photos[1]) error("unreadable")
            before(photo)
        }

        assertEquals(listOf(1, 2, 3), progress)
        assertEquals(listOf(photos[0], photos[2]), outcome.applied.map { it.asset })
        assertEquals("the recipe each had, for undoing", photos[0].id, outcome.applied.first().previous.assetId)
        assertEquals("unreadable", outcome.failure?.message)
    }

    @Test
    fun aPhotoCancelledOnItsOwnIsAFailureNotTheEnd() = runBlocking {
        val photos = listOf(asset("1"), asset("2"))

        val outcome = applyEach(photos, {}) { photo ->
            if (photo == photos[0]) throw CancellationException("the model download stopped")
            before(photo)
        }

        assertEquals(listOf(photos[1]), outcome.applied.map { it.asset })
    }

    @Test
    fun cancellingTheBatchStopsIt() {
        var reached = 0
        var job: Job? = null
        runBlocking {
            coroutineScope {
                job = launch {
                    applyEach(listOf(asset("1"), asset("2"), asset("3")), {}) { photo ->
                        reached++
                        if (reached == 2) this@launch.cancel()
                        // A real photo suspends while it is decoded: that is where cancelling lands.
                        yield()
                        before(photo)
                    }
                }
            }
        }
        assertTrue(job!!.isCancelled)
        assertEquals(2, reached)
    }

    @Test
    fun videosAreLeftOutOfTheBatch() {
        val photo = asset("1")
        assertEquals(listOf(photo), batchTargets(listOf(photo, asset("2", isVideo = true))))
        assertTrue(batchTargets(listOf(asset("3", isVideo = true))).isEmpty())
    }

    @Test
    fun onlyEditedPhotosGoToImmich() {
        val edited = asset("1").copy(recipe = before(asset("1")))
        val plain = asset("2")
        val video = asset("3", isVideo = true).copy(recipe = before(asset("3")))

        assertEquals(listOf(edited), immichExportTargets(listOf(edited, plain, video)))
    }

    @Test
    fun theCopiedEditIsTheAppsUntilCleared() {
        val recipe = EditRecipe(assetId = "", originalChecksum = "", createdAt = "", updatedAt = "")
        CopiedEdits.copy(CopiedEdit(recipe, setOf(RecipePart.EXPOSURE)))
        assertEquals(setOf(RecipePart.EXPOSURE), CopiedEdits.edit.value?.parts)
        CopiedEdits.clear()
        assertNull(CopiedEdits.edit.value)
    }
}
