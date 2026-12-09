package eu.studio742.imago.core.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import eu.studio742.imago.core.data.db.ImmichRoomDatabase
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.Tone
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.lang.reflect.Proxy

/** The step back from a batch: kept per photo on this device, and gone with the account's data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BatchStepsTest {
    private val configuration = Proxy.newProxyInstance(
        ConfigurationRepository::class.java.classLoader,
        arrayOf(ConfigurationRepository::class.java),
    ) { _, method, _ -> error("ConfigurationRepository.${method.name} is not used here") } as ConfigurationRepository

    private val assetId = AssetReference("home", "p1").encode()

    private fun recipe(exposure: Float) =
        EditRecipe(assetId = assetId, originalChecksum = "", createdAt = "x", updatedAt = "x", tone = Tone(exposure = exposure))

    @Test fun aStepIsKeptPerPhotoAndForgotten() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ImmichRoomDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val recipes = RoomRecipeRepository(database, configuration, ContentHashRepository(database, { null }, { error("not read here") }))
            recipes.saveBatchStep(assetId, BatchStep(recipe(-0.3f), recipe(1f), "2026-12-03T00:00:00Z"))
            recipes.saveBatchStep(AssetReference("home", "p2").encode(), BatchStep(null, recipe(1f), "2026-12-03T00:00:00Z"))

            val step = recipes.batchStep(assetId)!!
            assertEquals(-0.3f, step.before!!.tone.exposure)
            assertEquals(1f, step.after.tone.exposure)
            assertNull(recipes.batchStep(AssetReference("home", "p2").encode())!!.before)

            recipes.forgetBatchStep(assetId)
            assertNull(recipes.batchStep(assetId))

            AccountLocalData(database).removeAccountData()
            assertNull("it holds the account's recipes", recipes.batchStep(AssetReference("home", "p2").encode()))
        } finally {
            database.close()
        }
    }

    @Test fun version23Upgrades() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "batch-steps-migration.db"
        val old = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile!!.mkdirs() }, null)
        val schema = Json.parseToJsonElement(File(SCHEMA_23).readText()).jsonObject["database"]!!.jsonObject
        schema["entities"]!!.jsonArray.forEach { entity ->
            val obj = entity.jsonObject
            val table = obj["tableName"]!!.jsonPrimitive.content
            old.execSQL(obj["createSql"]!!.jsonPrimitive.content.replace("${'$'}{TABLE_NAME}", table))
            obj["indices"]?.jsonArray?.forEach { index ->
                old.execSQL(index.jsonObject["createSql"]!!.jsonPrimitive.content.replace("${'$'}{TABLE_NAME}", table))
            }
        }
        old.version = 23
        old.close()

        val upgraded = Room.databaseBuilder(context, ImmichRoomDatabase::class.java, name)
            .addMigrations(UnifiedMigration.MIGRATION_23_24, UnifiedMigration.MIGRATION_24_25).allowMainThreadQueries().build()
        try {
            upgraded.openHelper.writableDatabase // Room validates the whole schema here.
            assertNull(upgraded.batchStepDao().get("home", "p1"))
        } finally {
            upgraded.close()
            context.deleteDatabase(name)
        }
    }

    private companion object {
        const val SCHEMA_23 = "schemas/eu.studio742.imago.core.data.db.ImmichRoomDatabase/23.json"
    }
}
