package ru.samogonpro.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "records", indices = [Index(value = ["kind", "created"])])
data class RecordEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val created: Long,
    val payload: String
)

@Dao
interface RecordDao {
    @Query("SELECT * FROM records ORDER BY created DESC, id")
    fun observe(): Flow<List<RecordEntity>>

    @Query("SELECT * FROM records ORDER BY created DESC, id")
    suspend fun snapshot(): List<RecordEntity>

    @Query("SELECT * FROM records WHERE id = :id")
    suspend fun get(id: String): RecordEntity?

    @Upsert suspend fun upsert(record: RecordEntity)
    @Upsert suspend fun upsertAll(records: List<RecordEntity>)

    @Query("DELETE FROM records WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM records WHERE kind = 'history'")
    suspend fun clearHistory()

    @Query("DELETE FROM records")
    suspend fun clear()
}

@Database(entities = [RecordEntity::class], version = 1, exportSchema = true)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun records(): RecordDao
}
