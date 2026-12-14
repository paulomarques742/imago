package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.AssetType
import eu.studio742.imago.core.model.ImmichAsset
import org.junit.Assert.assertEquals
import org.junit.Test

class ReturnedAssetsTest {
    @Test
    fun aPhotoOnTwoOverlappingPagesIsHandedOutOnce() {
        val returned = ReturnedAssets()
        assertEquals(listOf("a", "b", "c"), returned.firstTime(assets("a", "b", "c")).map { it.id })
        assertEquals(listOf("d", "e"), returned.firstTime(assets("c", "d", "a", "e")).map { it.id })
    }

    @Test
    fun aRepeatInsideOnePageIsDroppedToo() {
        assertEquals(listOf("a", "b"), ReturnedAssets().firstTime(assets("a", "b", "a")).map { it.id })
    }

    @Test
    fun aPageOfOnlyRepeatsComesBackEmpty() {
        val returned = ReturnedAssets()
        returned.firstTime(assets("a", "b"))
        assertEquals(emptyList<ImmichAsset>(), returned.firstTime(assets("b", "a")))
    }

    private fun assets(vararg ids: String) = ids.map { id ->
        ImmichAsset(
            id = id, checksum = "", originalFileName = "$id.jpg",
            fileCreatedAt = "2026-08-02T10:00:00.000Z", localDateTime = "2026-08-02T11:00",
            width = null, height = null, isFavorite = false, isEdited = false, type = AssetType.IMAGE,
        )
    }
}
