package codehax.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert

@Entity(tableName = "challenge_progress", primaryKeys = ["challengeId"])
internal data class ProgressRow(
    val challengeId: String,
    val bestStars: Int,
    val hintsShown: Int,
    val misses: Int,
    val updatedAt: Long,
)

@Entity(tableName = "solution", primaryKeys = ["challengeId", "file"])
internal data class SolutionRow(
    val challengeId: String,
    val file: String,
    val content: String,
    val updatedAt: Long,
)

/** Blocking calls: the store makes them one at a time, off the main thread. */
@Dao
internal interface ProgressDao {
    @Query("SELECT * FROM challenge_progress WHERE challengeId = :challengeId")
    fun progress(challengeId: String): ProgressRow?

    @Query("SELECT * FROM challenge_progress")
    fun allProgress(): List<ProgressRow>

    @Query("SELECT * FROM solution WHERE challengeId = :challengeId")
    fun solutions(challengeId: String): List<SolutionRow>

    @Upsert
    fun save(row: ProgressRow)

    @Upsert
    fun save(row: SolutionRow)
}

@Database(entities = [ProgressRow::class, SolutionRow::class], version = 1)
internal abstract class CodeHaxDatabase : RoomDatabase() {
    abstract fun progressDao(): ProgressDao
}
