package eu.studio742.imago.feature.editor

import eu.studio742.imago.core.model.CropRect
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.Geometry
import eu.studio742.imago.core.model.LocalMask
import eu.studio742.imago.core.model.RAW_RENDERING_HEADROOM
import eu.studio742.imago.core.model.RawDevelopment
import eu.studio742.imago.core.model.Tone
import eu.studio742.imago.core.model.WhiteBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The history's Reset menu ([resetRecipe]): what each choice keeps of the photo. */
class EditorResetTest {
    private val now = "2026-12-04T10:00:00Z"
    private val crop = Geometry(cropRect = CropRect(0.1f, 0.1f, 0.8f, 0.7f), straighten = 2f, rotation = 90)
    private val edited = EditRecipe(
        assetId = "home/p1",
        originalChecksum = "abc",
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-11-01T00:00:00Z",
        derivedAssetId = "export-1",
        whiteBalance = WhiteBalance(temp = 12f),
        tone = Tone(exposure = 0.7f, contrast = 20f),
        geometry = crop,
        masks = listOf(LocalMask(id = "m1")),
    )

    @Test
    fun `all goes back to the original, crop included, and keeps the export's record`() {
        val reset = resetRecipe(edited, opened = edited, ResetTarget.ALL, now)!!

        assertEquals(Tone(), reset.tone)
        assertTrue(reset.whiteBalance.isAsShot)
        assertEquals(Geometry(), reset.geometry)
        assertTrue(reset.masks.isEmpty())
        assertEquals("export-1", reset.derivedAssetId)
        assertEquals("2026-01-01T00:00:00Z", reset.createdAt)
        assertEquals(now, reset.updatedAt)
    }

    @Test
    fun `adjustments keep the crop and the geometry`() {
        val reset = resetRecipe(edited, opened = edited, ResetTarget.ADJUSTMENTS, now)!!

        assertEquals(Tone(), reset.tone)
        assertTrue(reset.masks.isEmpty())
        assertEquals(crop, reset.geometry)
    }

    @Test
    fun `to open gives back what the photo had when it was opened`() {
        val opened = edited.copy(tone = Tone(exposure = 0.2f))

        val reset = resetRecipe(edited, opened, ResetTarget.TO_OPEN, now)!!

        assertEquals(0.2f, reset.tone.exposure)
        assertEquals(now, reset.updatedAt)
    }

    @Test
    fun `a RAW keeps how it was developed, with the camera's lens corrections back on`() {
        val raw = edited.copy(rawDevelopment = RawDevelopment(engine = "2", rendering = RAW_RENDERING_HEADROOM, exposure = 0.4f, lensCorrection = false))

        val reset = resetRecipe(raw, opened = raw, ResetTarget.ALL, now)!!

        assertEquals(RawDevelopment(engine = "2", rendering = RAW_RENDERING_HEADROOM, exposure = 0.4f, lensCorrection = true), reset.rawDevelopment)
    }

    @Test
    fun `a choice that changes nothing is not offered`() {
        val original = resetRecipe(edited, opened = edited, ResetTarget.ALL, now)!!

        assertNull(resetRecipe(original, opened = original, ResetTarget.ALL, now))
        assertNull(resetRecipe(edited, opened = edited, ResetTarget.TO_OPEN, now))
    }
}
