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
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    /** For drinks: which drink (see [dev.autumn852.kit.core.Drink]). */
    val drink: String? = null,
    /** For drinks: how much of a glass of water it counts as. */
    val credit: Double? = null,
)

// Kept outside the entity so Room never mistakes them for columns.
val CareEntity.careKind: CareKind get() = CareKind.valueOf(kind)
fun CareEntity.toEvent() = CareEvent(careKind, timeMillis, credit ?: 1.0)

data class KindCount(val kind: String, val n: Int)

@Entity(tableName = "weights", indices = [Index("timeMillis")])
data class WeightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMillis: Long,
    val kg: Double,
)

@Dao
interface WeightDao {
    @Query("SELECT * FROM weights ORDER BY timeMillis")
    fun all(): Flow<List<WeightEntity>>

    @Query("SELECT * FROM weights ORDER BY timeMillis")
    suspend fun allOnce(): List<WeightEntity>

    @Insert
    suspend fun insert(entity: WeightEntity): Long

    @Query("DELETE FROM weights")
    suspend fun deleteAll()

    @Query("DELETE FROM weights WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CareDao {
    @Query("SELECT * FROM care WHERE timeMillis >= :since ORDER BY timeMillis DESC")
    fun since(since: Long): Flow<List<CareEntity>>

    @Query("SELECT * FROM care WHERE timeMillis >= :since ORDER BY timeMillis")
    suspend fun sinceOnce(since: Long): List<CareEntity>

    @Query("SELECT * FROM care WHERE foodName IS NOT NULL AND (kind = 'MEAL' OR kind = 'SNACK') ORDER BY timeMillis DESC LIMIT 80")
    fun recentMeals(): Flow<List<CareEntity>>

    @Query("DELETE FROM care")
    suspend fun deleteAll()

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

    @Update
    suspend fun update(entity: CareEntity)

    @Query("DELETE FROM care WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [CareEntity::class, WeightEntity::class], version = 3, exportSchema = false)
abstract class KitDatabase : RoomDatabase() {
    abstract fun care(): CareDao
    abstract fun weights(): WeightDao

    companion object {
        /** Version 2 adds weigh-ins. Keeps everything logged on 0.1.3. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `weights` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timeMillis` INTEGER NOT NULL, `kg` REAL NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_weights_timeMillis` ON `weights` (`timeMillis`)")
            }
        }

        /** Version 3 lets drinks other than water count, with partial credit. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `care` ADD COLUMN `drink` TEXT")
                db.execSQL("ALTER TABLE `care` ADD COLUMN `credit` REAL")
            }
        }

        fun create(context: Context): KitDatabase =
            Room.databaseBuilder(context, KitDatabase::class.java, "kit.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
