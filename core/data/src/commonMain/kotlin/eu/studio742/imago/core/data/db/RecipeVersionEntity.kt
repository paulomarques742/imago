package eu.studio742.imago.core.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A version of a photo's edit. It is kept by the original's SHA-1, as the backend keys it, so it
 * follows the photo to every library that has it: here and on Immich, on every device.
 */
@Entity(tableName = "recipe_versions", primaryKeys = ["contentSha1", "id"])
data class RecipeVersionEntity(
    val contentSha1: String,
    val id: String,
    val name: String?,
    val automatic: Boolean,
    val reason: String?,
    val recipeJson: String,
    val createdAt: String,
    @Embedded val sync: SyncState = SyncState(),
)

@Dao
interface RecipeVersionDao {
    @Query("SELECT * FROM recipe_versions WHERE contentSha1 = :sha1 AND deletedAt IS NULL ORDER BY createdAt DESC")
    fun observe(sha1: String): Flow<List<RecipeVersionEntity>>

    @Query("SELECT * FROM recipe_versions WHERE contentSha1 = :sha1 AND deletedAt IS NULL ORDER BY createdAt DESC")
    suspend fun list(sha1: String): List<RecipeVersionEntity>

    @Query("SELECT * FROM recipe_versions WHERE contentSha1 = :sha1 AND id = :id")
    suspend fun getAny(sha1: String, id: String): RecipeVersionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(version: RecipeVersionEntity)

    @Query("DELETE FROM recipe_versions WHERE contentSha1 = :sha1 AND id = :id")
    suspend fun delete(sha1: String, id: String)

    /** What is waiting to be sent, from the oldest to the most recent. */
    @Query("SELECT * FROM recipe_versions WHERE dirty = 1 ORDER BY editedAt LIMIT :limit")
    suspend fun pending(limit: Int): List<RecipeVersionEntity>

    @Query("SELECT COUNT(*) FROM recipe_versions WHERE dirty = 1")
    suspend fun pendingCount(): Int

    @Query("SELECT COUNT(*) FROM recipe_versions WHERE dirty = 1")
    fun observePendingCount(): Flow<Int>
}
