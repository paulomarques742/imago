package eu.studio742.imago.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * The last recipe a batch from the library put on a photo, and the one it replaced.
 *
 * The editor's history is not kept, so this is what lets the batch be undone from the photo itself.
 * It stays on this device: the recipes sync, the way back to them does not. [beforeJson] is null when
 * the photo had no recipe.
 */
@Entity(tableName = "batch_steps", primaryKeys = ["libraryKey", "assetId"])
data class BatchStepEntity(
    val libraryKey: String,
    val assetId: String,
    val beforeJson: String?,
    val afterJson: String,
    val appliedAt: String,
)

@Dao
interface BatchStepDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(step: BatchStepEntity)

    @Query("SELECT * FROM batch_steps WHERE libraryKey = :libraryKey AND assetId = :assetId")
    suspend fun get(libraryKey: String, assetId: String): BatchStepEntity?

    @Query("DELETE FROM batch_steps WHERE libraryKey = :libraryKey AND assetId = :assetId")
    suspend fun delete(libraryKey: String, assetId: String)
}
