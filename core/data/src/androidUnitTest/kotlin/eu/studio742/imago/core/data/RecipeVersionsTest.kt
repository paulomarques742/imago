package eu.studio742.imago.core.data

import androidx.room.Room
import eu.studio742.imago.core.data.db.ContentHashEntity
import eu.studio742.imago.core.data.db.ImmichRoomDatabase
import eu.studio742.imago.core.model.AUTOMATIC_VERSIONS_KEPT
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.RecipeVersion
import eu.studio742.imago.core.model.Tone
import eu.studio742.imago.core.model.VersionReason
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/** A photo's versions: kept by the original's SHA-1, without the photo, and the automatic ones capped. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class RecipeVersionsTest {
    private val configuration = Proxy.newProxyInstance(
        ConfigurationRepository::class.java.classLoader,
        arrayOf(ConfigurationRepository::class.java),
    ) { _, method, _ -> error("ConfigurationRepository.${method.name} is not used here") } as ConfigurationRepository

    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ImmichRoomDatabase::class.java)
        .allowMainThreadQueries().build()
    private val recipes = RoomRecipeRepository(database, configuration, ContentHashRepository(database, { null }, { error("not read here") }))
    private val sha1 = "c".repeat(40)
    private val photo = AssetReference("home", "p1").encode()

    @After fun close() = database.close()

    private fun version(id: String, automatic: Boolean, at: String) = RecipeVersion(
        id = id,
        name = if (automatic) null else "Warm",
        automatic = automatic,
        reason = if (automatic) VersionReason.RECIPE else null,
        recipe = EditRecipe(assetId = photo, originalChecksum = sha1, createdAt = "x", updatedAt = "x", derivedAssetId = "export", tone = Tone(exposure = 0.5f)),
        createdAt = at,
    )

    @Test fun aVersionIsKeptByTheOriginalWithoutThePhotoAndWaitsToGoUp() = runBlocking {
        database.contentHashDao().upsert(ContentHashEntity("home", "p1", sha1, null, null))

        assertTrue(recipes.saveVersion(photo, version("v1", automatic = false, at = "2026-12-04T10:00:00Z")))

        val kept = recipes.versions(photo).first().single()
        assertEquals("Warm", kept.name)
        assertEquals(0.5f, kept.recipe.tone.exposure)
        assertEquals("", kept.recipe.assetId)
        assertEquals(null, kept.recipe.derivedAssetId)
        assertTrue(database.recipeVersionDao().getAny(sha1, "v1")!!.sync.dirty)

        recipes.deleteVersion(photo, "v1")
        assertTrue(recipes.versions(photo).first().isEmpty())
    }

    @Test fun onlyTheNewestAutomaticVersionsStayAndNamedOnesNeverGo() = runBlocking {
        database.contentHashDao().upsert(ContentHashEntity("home", "p1", sha1, null, null))
        recipes.saveVersion(photo, version("named", automatic = false, at = "2026-01-01T00:00:00Z"))
        repeat(AUTOMATIC_VERSIONS_KEPT + 3) { index ->
            recipes.saveVersion(photo, version("auto-$index", automatic = true, at = "2026-12-04T10:%02d:00Z".format(index)))
        }

        val kept = recipes.versions(photo).first()
        assertEquals(AUTOMATIC_VERSIONS_KEPT, kept.count { it.automatic })
        assertTrue(kept.any { it.id == "named" })
        assertFalse("the oldest went first", kept.any { it.id == "auto-0" })
    }

    @Test fun anOpenedFileHasNoVersions() = runBlocking {
        assertFalse(recipes.saveVersion(AssetReference(eu.studio742.imago.core.model.OPENED_LIBRARY_ID, "f").encode(), version("v", false, "x")))
    }
}
