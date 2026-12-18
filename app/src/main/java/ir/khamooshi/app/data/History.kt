package ir.khamooshi.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** One lock night. [night] is the epoch day the night started on. */
@Entity(tableName = "nights")
data class NightEntity(
    @PrimaryKey val night: Long,
    val startWall: Long,
    val plannedEndWall: Long,
    val endWall: Long? = null,
    val stops: Int = 0,
    /** Answer to "واقعاً ضروری بود؟": 1 yes, 0 no, null not answered. */
    val reasonAnswer: Int? = null,
)

/** One emergency unlock: when, which app and the reason the user wrote. */
@Entity(tableName = "unlocks", indices = [Index("night"), Index("normalizedReason")])
data class UnlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val night: Long,
    val atWall: Long,
    val packageName: String,
    val appName: String,
    val reason: String,
    val normalizedReason: String,
)

data class NightWithUnlocks(
    val night: Long,
    val startWall: Long,
    val plannedEndWall: Long,
    val endWall: Long?,
    val stops: Int,
    val reasonAnswer: Int?,
    val unlocks: Int,
)

@Dao
interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNight(night: NightEntity)

    @Query("UPDATE nights SET endWall = :endWall WHERE night = :night AND endWall IS NULL")
    suspend fun finishNight(night: Long, endWall: Long)

    @Query("UPDATE nights SET stops = stops + 1 WHERE night = :night")
    suspend fun addStop(night: Long)

    @Query("UPDATE nights SET reasonAnswer = :answer WHERE night = :night")
    suspend fun setAnswer(night: Long, answer: Int)

    @Insert
    suspend fun insertUnlock(unlock: UnlockEntity)

    @Query("SELECT COUNT(*) FROM unlocks WHERE night = :night")
    suspend fun countUnlocks(night: Long): Int

    @Query("SELECT normalizedReason FROM unlocks")
    suspend fun allNormalizedReasons(): List<String>

    @Query(
        "SELECT n.night, n.startWall, n.plannedEndWall, n.endWall, n.stops, n.reasonAnswer, " +
            "(SELECT COUNT(*) FROM unlocks u WHERE u.night = n.night) AS unlocks " +
            "FROM nights n WHERE n.night >= :fromNight ORDER BY n.night DESC",
    )
    fun nightsSince(fromNight: Long): Flow<List<NightWithUnlocks>>

    @Query("SELECT * FROM unlocks WHERE night = :night ORDER BY atWall DESC LIMIT 1")
    fun lastUnlockOf(night: Long): Flow<UnlockEntity?>
}

@Database(entities = [NightEntity::class, UnlockEntity::class], version = 1, exportSchema = true)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun dao(): HistoryDao

    companion object {
        fun create(context: Context): HistoryDatabase =
            Room.databaseBuilder(context, HistoryDatabase::class.java, "history.db").build()
    }
}
