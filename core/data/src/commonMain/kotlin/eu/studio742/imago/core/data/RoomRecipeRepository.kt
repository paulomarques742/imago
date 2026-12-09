package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.AssetReference
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import eu.studio742.imago.core.data.db.BatchStepEntity
import eu.studio742.imago.core.data.db.RecipeVersionEntity
import eu.studio742.imago.core.model.AUTOMATIC_VERSIONS_KEPT
import eu.studio742.imago.core.model.RecipeVersion
import eu.studio742.imago.core.model.VersionReason
import eu.studio742.imago.core.model.forVersion
import kotlinx.coroutines.flow.emitAll
import eu.studio742.imago.core.data.db.ImmichRoomDatabase
import eu.studio742.imago.core.data.db.RecipeEntity
import eu.studio742.imago.core.data.db.SyncState
import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import eu.studio742.imago.core.model.OPENED_LIBRARY_ID
import eu.studio742.imago.core.model.EditRecipe
import eu.studio742.imago.core.model.RecipeConflictVersion
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomRecipeRepository @Inject constructor(
    private val database: ImmichRoomDatabase,
    private val configuration: ConfigurationRepository,
    private val hashes: ContentHashRepository,
) : RecipeRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val media = MediaResolver(database, hashes)
    private val remote = RemoteRecipeStore(database, media, ReferenceTranslator(database, media))

    /**
     * A file opened from another app belongs to no library and links to no account: its edits live
     * while it is open, and the export is what keeps them. In the table they would wait forever for a
     * hash and block the sync as "a photo from an unlinked library".
     */
    private val openedRecipes = java.util.concurrent.ConcurrentHashMap<String, EditRecipe>()

    override suspend fun get(assetId: String): EditRecipe? {
        val ref = AssetReference.parse(assetId)
        if (ref.libraryId == OPENED_LIBRARY_ID) return openedRecipes[assetId]
        if (ref.isRemote) return null
        // Without a recipe here, there may be one from another device waiting for this photo.
        val entity = database.recipeDao().get(ref.libraryId, ref.localId)
            ?: (if (remote.materializeFor(assetId)) database.recipeDao().get(ref.libraryId, ref.localId) else null)
            ?: return null
        return json.decodeFromString<EditRecipe>(entity.recipeJson).copy(assetId = assetId)
    }

    override suspend fun batchStep(assetId: String): BatchStep? {
        val ref = localReference(assetId) ?: return null
        val row = database.batchStepDao().get(ref.libraryId, ref.localId) ?: return null
        return runCatching {
            BatchStep(
                before = row.beforeJson?.let { json.decodeFromString<EditRecipe>(it).copy(assetId = assetId) },
                after = json.decodeFromString<EditRecipe>(row.afterJson).copy(assetId = assetId),
                appliedAt = row.appliedAt,
            )
        }.getOrNull()
    }

    override suspend fun saveBatchStep(assetId: String, step: BatchStep) {
        val ref = localReference(assetId) ?: return
        database.batchStepDao().upsert(
            BatchStepEntity(ref.libraryId, ref.localId, step.before?.let { json.encodeToString(it) }, json.encodeToString(step.after), step.appliedAt),
        )
    }

    override suspend fun forgetBatchStep(assetId: String) {
        val ref = localReference(assetId) ?: return
        database.batchStepDao().delete(ref.libraryId, ref.localId)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun versions(assetId: String): Flow<List<RecipeVersion>> = kotlinx.coroutines.flow.flow {
        val sha1 = localReference(assetId)?.let { hashes.sha1(assetId) }
        if (sha1 == null) emit(emptyList()) else emitAll(database.recipeVersionDao().observe(sha1).map { rows -> rows.mapNotNull(::versionOf) })
    }

    override suspend fun saveVersion(assetId: String, version: RecipeVersion): Boolean {
        val sha1 = localReference(assetId)?.let { hashes.sha1(assetId) } ?: return false
        val now = Instant.now().toString()
        val dao = database.recipeVersionDao()
        database.withTransaction {
            val previous = dao.getAny(sha1, version.id)
            dao.upsert(
                RecipeVersionEntity(
                    contentSha1 = sha1,
                    id = version.id,
                    name = version.name,
                    automatic = version.automatic,
                    reason = version.reason?.name,
                    recipeJson = json.encodeToString(version.recipe.forVersion()),
                    createdAt = version.createdAt,
                    sync = (previous?.sync ?: SyncState()).edited(now),
                ),
            )
            dao.list(sha1).filter { it.automatic }.drop(AUTOMATIC_VERSIONS_KEPT).forEach { forget(it, now) }
        }
        return true
    }

    override suspend fun deleteVersion(assetId: String, versionId: String) {
        val sha1 = localReference(assetId)?.let { hashes.sha1(assetId) } ?: return
        database.withTransaction {
            database.recipeVersionDao().getAny(sha1, versionId)?.let { forget(it, Instant.now().toString()) }
        }
    }

    /** A version that never reached the backend has nobody to tell it was deleted. */
    private suspend fun forget(row: RecipeVersionEntity, now: String) {
        val dao = database.recipeVersionDao()
        if (row.sync.remoteRevision == null) dao.delete(row.contentSha1, row.id)
        else if (row.sync.deletedAt == null) dao.upsert(row.copy(sync = row.sync.deleted(now)))
    }

    private fun versionOf(row: RecipeVersionEntity): RecipeVersion? = runCatching {
        RecipeVersion(
            id = row.id,
            name = row.name,
            automatic = row.automatic,
            reason = row.reason?.let { name -> VersionReason.entries.firstOrNull { it.name == name } },
            recipe = json.decodeFromString<EditRecipe>(row.recipeJson),
            createdAt = row.createdAt,
        )
    }.getOrNull()

    /** A photo whose recipe lives in this table: not an opened file, not one only on another server. */
    private fun localReference(assetId: String): AssetReference? =
        runCatching { AssetReference.parse(assetId) }.getOrNull()?.takeIf { it.libraryId != OPENED_LIBRARY_ID && !it.isRemote }

    override fun conflicts(assetId: String): Flow<List<RecipeConflictVersion>> {
        val ref = runCatching { AssetReference.parse(assetId) }.getOrNull() ?: return flowOf(emptyList())
        return database.recipeConflictDao().observe(ref.libraryId, ref.localId).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<EditRecipe>(row.recipeJson) }.getOrNull()
                    ?.let { RecipeConflictVersion(row.id, it.copy(assetId = assetId), row.deviceName, row.editedAt) }
            }
        }
    }

    /**
     * Saves the recipe and marks it as waiting to be sent.
     *
     * Saving the same recipe again — the editor does it on exit — does not count as an edit: giving
     * it a new `editedAt` would make it win over a real edit made on another device.
     */
    override suspend fun save(recipe: EditRecipe) {
        val ref = AssetReference.parse(recipe.assetId)
        if (ref.libraryId == OPENED_LIBRARY_ID) {
            openedRecipes[recipe.assetId] = recipe
            return
        }
        val recipeJson = json.encodeToString(recipe)
        val sha1 = hashes.cached(recipe.assetId)
        val hints = if (ref.libraryId == DEVICE_LIBRARY_ID) {
            database.assetDao().asset(ref.libraryId, ref.localId)?.hints()?.let { json.encodeToString(it) }
        } else null
        database.withTransaction {
            val previous = database.recipeDao().getAny(ref.libraryId, ref.localId)
            if (previous != null && previous.sync.deletedAt == null && previous.recipeJson == recipeJson) return@withTransaction
            database.recipeDao().upsert(RecipeEntity(
                libraryKey = ref.libraryId,
                assetId = ref.localId,
                recipeJson = recipeJson,
                updatedAt = recipe.updatedAt,
                contentSha1 = sha1 ?: previous?.contentSha1,
                hintsJson = hints ?: previous?.hintsJson,
                sync = (previous?.sync ?: SyncState()).edited(Instant.now().toString()),
            ))
        }
        database.assetDao().markHasLocalRecipe(ref.libraryId, ref.localId)
        if (sha1 == null) hashes.request(recipe.assetId)
    }
}
