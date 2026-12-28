package codehax.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "challenge_progress", primaryKeys = ["challengeId"])
internal data class ProgressRow(
    val challengeId: String,
    val bestStars: Int,
    val hintsShown: Int,
    val misses: Int,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val openedAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val freeHint: Boolean = false,
)

@Entity(tableName = "tool", primaryKeys = ["name"])
internal data class ToolRow(
    val name: String,
    val source: String,
    val changedAt: Long,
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

    @Query("SELECT * FROM solution")
    fun allSolutions(): List<SolutionRow>

    @Query("SELECT * FROM tool ORDER BY name")
    fun tools(): List<ToolRow>

    @Query("DELETE FROM tool WHERE name = :name")
    fun deleteTool(name: String)

    @Upsert
    fun save(row: ToolRow)

    @Upsert
    fun save(row: ProgressRow)

    @Upsert
    fun save(row: SolutionRow)
}

/**
 * Adds the tools. A challenge already played counts as opened when it was last touched: otherwise
 * a tool made to measure for it would count as older than the challenge.
 */
internal val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tool` (`name` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                    "`changedAt` INTEGER NOT NULL, PRIMARY KEY(`name`))",
            )
            db.execSQL("ALTER TABLE `challenge_progress` ADD COLUMN `openedAt` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE `challenge_progress` SET `openedAt` = `updatedAt`")
            db.execSQL(
                "INSERT OR IGNORE INTO `challenge_progress` " +
                    "(`challengeId`, `bestStars`, `hintsShown`, `misses`, `updatedAt`, `openedAt`) " +
                    "SELECT `challengeId`, 0, 0, 0, MIN(`updatedAt`), MIN(`updatedAt`) FROM `solution` " +
                    "GROUP BY `challengeId`",
            )
        }
    }

/** Remembers which players got their first hint for nothing. */
internal val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `challenge_progress` ADD COLUMN `freeHint` INTEGER NOT NULL DEFAULT 0")
        }
    }

@Database(entities = [ProgressRow::class, SolutionRow::class, ToolRow::class], version = 3)
internal abstract class CodeHaxDatabase : RoomDatabase() {
    abstract fun progressDao(): ProgressDao
}
