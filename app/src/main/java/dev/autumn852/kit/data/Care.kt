package dev.autumn852.kit.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import dev.autumn852.kit.core.CareEvent
import dev.autumn852.kit.core.CareKind
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "care", indices = [Index("timeMillis")])
data class CareEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val timeMillis: Long,
    val foodName: String? = null,
    val calories: Int? = null,
    val proteinG: Int? = null,
    val carbsG: Int? = null,
    val fatG: Int? = null,
    val photoPath: String? = null,
    val note: String? = null,
)

// Kept outside the entity so Room never mistakes them for columns.
val CareEntity.careKind: CareKind get() = CareKind.valueOf(kind)
fun CareEntity.toEvent() = CareEvent(careKind, timeMillis)

data class KindCount(val kind: String, val n: Int)

@Dao
interface CareDao {
    @Query("SELECT * FROM care WHERE timeMillis >= :since ORDER BY timeMillis DESC")
    fun since(since: Long): Flow<List<CareEntity>>

    @Query("SELECT * FROM care WHERE timeMillis >= :since ORDER BY timeMillis")
    suspend fun sinceOnce(since: Long): List<CareEntity>

    @Query("SELECT kind, COUNT(*) AS n FROM care GROUP BY kind")
    fun counts(): Flow<List<KindCount>>

    @Query("SELECT MAX(timeMillis) FROM care")
    fun lastTime(): Flow<Long?>

    @Query("SELECT * FROM care ORDER BY timeMillis")
    suspend fun all(): List<CareEntity>

    @Query("SELECT * FROM care WHERE id = :id")
    suspend fun byId(id: Long): CareEntity?

    @Query("SELECT photoPath FROM care WHERE photoPath IS NOT NULL")
    suspend fun photoPaths(): List<String>

    @Insert
    suspend fun insert(entity: CareEntity): Long

    @Query("DELETE FROM care WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [CareEntity::class], version = 1, exportSchema = false)
abstract class KitDatabase : RoomDatabase() {
    abstract fun care(): CareDao

    companion object {
        fun create(context: Context): KitDatabase =
            Room.databaseBuilder(context, KitDatabase::class.java, "kit.db").build()
    }
}
