package io.github.h7night.screentime.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "batches")
data class Batch(
    @PrimaryKey val id: String,
    val createdMs: Long,
    val startMs: Long,
    val endMs: Long,
    val status: String,
    val path: String,
    val error: String = "",
)

@Dao
interface BatchDao {
    @Query("SELECT * FROM batches ORDER BY createdMs DESC") fun observe(): Flow<List<Batch>>
    @Query("SELECT * FROM batches") suspend fun all(): List<Batch>
    @Query("SELECT * FROM batches WHERE id = :id") suspend fun find(id: String): Batch?
    @Upsert suspend fun save(batch: Batch)
}

@Database(entities = [Batch::class], version = 1, exportSchema = true)
abstract class CaptureDatabase : RoomDatabase() {
    abstract fun batches(): BatchDao
    companion object {
        @Volatile private var instance: CaptureDatabase? = null
        fun get(context: Context): CaptureDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, CaptureDatabase::class.java, "capture.db").build().also { instance = it }
        }
    }
}
