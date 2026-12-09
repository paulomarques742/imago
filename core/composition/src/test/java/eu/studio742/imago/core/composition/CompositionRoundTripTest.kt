package eu.studio742.imago.core.composition

import java.time.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import eu.studio742.imago.core.model.EditRecipe

class CompositionRoundTripTest {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Test
    fun `project round trips all static element families`() {
        val now = Instant.EPOCH.toString()
        val project = CompositionProject(
            id = "project",
            name = "Teste",
            format = PageFormatPreset.STORY_9_16.format,
            pages = listOf(CompositionPage("one", 0), CompositionPage("two", 1)),
            elements = listOf(
                CompositionElement.Text("text", ElementTransform(NormalizedRect(.1f, .1f, .8f, .2f)), 0, "Hello"),
                CompositionElement.Shape("shape", ElementTransform(NormalizedRect(.8f, .2f, .4f, .3f)), 1, ShapeKind.ARROW),
                CompositionElement.Drawing(
                    "stroke", ElementTransform(NormalizedRect(0f, 0f, 2f, 1f)), 2, StrokeKind.PEN,
                    listOf(StrokePoint(0f, 0f), StrokePoint(.2f, .2f), StrokePoint(.8f, .8f, startsStroke = true), StrokePoint(1f, 1f)), 0xFFFFFFFF, 4f,
                ),
            ),
            createdAt = now,
            updatedAt = now,
        )
        assertEquals(project, json.decodeFromString<CompositionProject>(json.encodeToString(project)))
    }

    @Test
    fun `presets keep the name that the saved projects already use`() {
        assertEquals("\"STORY_9_16\"", json.encodeToString(PageFormatPreset.STORY_9_16.format))
        assertEquals(
            PageFormatPreset.SQUARE_1_1.format,
            json.decodeFromString<PageFormat>("\"SQUARE_1_1\""),
        )
    }

    @Test
    fun `a custom size survives the round trip and an unknown name falls back`() {
        val custom = PageFormat.custom(1234, 4321)
        assertEquals(custom, json.decodeFromString<PageFormat>(json.encodeToString(custom)))
        assertEquals(PageFormat.Default, json.decodeFromString<PageFormat>("\"FORMATO_QUE_JA_NAO_EXISTE\""))
    }

    @Test
    fun `a custom size is held inside the limits`() {
        assertEquals(MAX_PAGE_SIDE, PageFormat.custom(9_000, 1_000).pixelWidth)
        assertEquals(MIN_PAGE_SIDE, PageFormat.custom(1_000, 10).pixelHeight)
        assertThrows(IllegalArgumentException::class.java) { PageFormat(10, 1_000, "curto demais") }
    }

    @Test
    fun `same asset keeps independent recipe snapshots`() {
        val now = Instant.EPOCH.toString()
        val media = MediaReference("asset", "checksum", "photo.jpg")
        val first = PhotoRecipeSnapshot(EditRecipe(assetId = "asset", originalChecksum = "checksum", createdAt = now, updatedAt = now))
        val second = PhotoRecipeSnapshot(first.recipe.copy(tone = first.recipe.tone.copy(exposure = 1f)))
        assertNotEquals(first, second)
        assertEquals(0f, first.recipe.tone.exposure)
        assertEquals(1f, second.recipe.tone.exposure)
        assertEquals(media.assetId, media.assetId)
    }

    @Test
    fun `a background photo keeps its recipe, and one saved before it had none opens without it`() {
        val now = Instant.EPOCH.toString()
        val stored = Json { encodeDefaults = true; ignoreUnknownKeys = true; classDiscriminator = "elementType" }
        val media = MediaReference("asset", "checksum", "photo.jpg")
        val recipe = PhotoRecipeSnapshot(
            EditRecipe(assetId = "asset", originalChecksum = "checksum", createdAt = now, updatedAt = now)
                .let { it.copy(tone = it.tone.copy(exposure = .7f)) },
        )
        val background: CompositionBackground = CompositionBackground.Photo(media, recipe = recipe)
        assertEquals(background, stored.decodeFromString<CompositionBackground>(stored.encodeToString(background)))

        val older = """{"elementType":"photo","media":{"assetId":"asset","checksum":"checksum","fileName":"photo.jpg"},"blurRadius":4.0}"""
        assertEquals(
            CompositionBackground.Photo(media, blurRadius = 4f),
            stored.decodeFromString<CompositionBackground>(older),
        )
    }

    @Test
    fun `video outside its page round trips without changing page or timing`() {
        val now = Instant.EPOCH.toString()
        val project = CompositionProject(
                id = "invalid",
                name = "Invalid",
                format = PageFormatPreset.SQUARE_1_1.format,
                pages = listOf(CompositionPage("one", 0), CompositionPage("two", 1)),
                elements = listOf(
                    CompositionElement.Video(
                        id = "video",
                        transform = ElementTransform(NormalizedRect(.8f, 0f, .4f, 1f)),
                        zIndex = 0,
                        pageIndex = 0,
                        media = MediaReference("asset", "checksum", "clip.mp4", durationMs = 2_000),
                        timing = VideoTiming(trimEndMs = 2_000),
                    ),
                ),
                createdAt = now,
                updatedAt = now,
            )
        val restored = Json.decodeFromString<CompositionProject>(Json.encodeToString(project))
        assertEquals(project, restored)
        assertEquals(0, (restored.elements.single() as CompositionElement.Video).pageIndex)
    }

    @Test
    fun `a photo saved before sticker effects opens without any, and one with them keeps them`() {
        val now = Instant.EPOCH.toString()
        val stored = Json { encodeDefaults = true; ignoreUnknownKeys = true; classDiscriminator = "elementType" }
        val recipe = PhotoRecipeSnapshot(EditRecipe(assetId = "asset", originalChecksum = "checksum", createdAt = now, updatedAt = now))
        val plain = CompositionElement.Photo("photo", ElementTransform(NormalizedRect(.1f, .1f, .5f, .5f)), 0,
            MediaReference("asset", "checksum", "sticker.png", "image/png"), recipe)
        val project = CompositionProject(id = "p", name = "P", format = PageFormatPreset.SQUARE_1_1.format,
            pages = listOf(CompositionPage("one", 0)), elements = listOf(plain), createdAt = now, updatedAt = now)
        // What an older version wrote: the same project without the field.
        val older = stored.encodeToString(project).replace(Regex(""",\s*"sticker":\{[^}]*\}"""), "")
        assertEquals(false, older.contains("\"sticker\":"))
        val opened = stored.decodeFromString<CompositionProject>(older).elements.single() as CompositionElement.Photo
        assertEquals(StickerEffects(), opened.sticker)
        assertEquals(true, opened.sticker.isEmpty)
        assertEquals(0f, opened.sticker.extent)

        val effects = StickerEffects(outlineWidth = 12f, outlineArgb = 0xFF00FF00, smoothness = .8f, shadowRadius = 9f,
            shadowDistance = 6f, shadowAngleDegrees = 45f, glowRadius = 4f, glowStrength = 2f)
        val withEffects = project.copy(elements = listOf(plain.copy(sticker = effects)))
        assertEquals(withEffects, stored.decodeFromString<CompositionProject>(stored.encodeToString(withEffects)))
    }
}
