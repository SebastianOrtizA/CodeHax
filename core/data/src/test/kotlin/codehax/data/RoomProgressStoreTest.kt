package codehax.data

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomProgressStoreTest {
    private fun open() = RoomProgressStore.open(RuntimeEnvironment.getApplication())

    @Test
    fun nothingSavedIsAFreshStart() =
        runTest {
            val store = open()
            assertEquals(SavedChallenge(), store.load("a"))
            store.close()
        }

    @Test
    fun workIsStillThereAfterReopening() =
        runTest {
            val first = open()
            first.saveFile("a", "main.hax", "let x = 1")
            first.saveFile("a", "main.hax", "let x = 2")
            first.saveFile("b", "main.hax", "other")
            first.update("a") { it.copy(hintsShown = 2) }
            first.update("a") { it.copy(bestStars = 2) }
            val expected = SavedChallenge(Progress(bestStars = 2, hintsShown = 2), mapOf("main.hax" to "let x = 2"))
            assertEquals(expected, first.load("a"))
            first.close()

            val second = open()
            assertEquals(expected, second.load("a"))
            second.close()
        }

    @Test
    fun toolsAreKeptAndRememberWhenTheyChanged() =
        runTest {
            val store = open()
            store.saveTool("b", "one")
            store.saveTool("a", "two")
            val saved = store.loadTools()
            assertEquals(listOf("a", "b"), saved.map { it.name })
            Thread.sleep(5)
            store.saveTool("a", "two")
            assertEquals(saved, store.loadTools())
            store.saveTool("c", "two", replaces = "a")
            assertEquals(listOf("b", "c"), store.loadTools().map { it.name })
            store.deleteTool("b")
            assertEquals(listOf("c"), store.loadTools().map { it.name })
            store.close()
        }

    @Test
    fun aFreeHintIsRememberedAndNotCounted() =
        runTest {
            val store = open()
            store.update("a") { it.copy(hintsShown = 1, misses = 3, freeHint = true) }
            val saved = store.load("a").progress
            assertEquals(true, saved.freeHint)
            assertEquals(0, saved.paidHints)
            assertEquals(1, saved.copy(hintsShown = 2).paidHints)
            store.close()
        }

    @Test
    fun usesCountTheChallengesThatImportATool() =
        runTest {
            val store = open()
            store.saveFile("a", "main.hax", "import clamp\nimport clamp\nprint(1)")
            store.saveFile("b", "main.hax", "  import clamp\n# import other")
            assertEquals(mapOf("clamp" to 2), store.toolUses())
            store.close()
        }

    @Test
    fun progressFromBeforeToolsIsKeptAndCountsAsAlreadyOpened() =
        runTest {
            val context = RuntimeEnvironment.getApplication()
            context.getDatabasePath("codehax.db").parentFile!!.mkdirs()
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("codehax.db"), null).use { db ->
                db.execSQL(
                    "CREATE TABLE challenge_progress (challengeId TEXT NOT NULL, bestStars INTEGER NOT NULL, " +
                        "hintsShown INTEGER NOT NULL, misses INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(challengeId))",
                )
                db.execSQL(
                    "CREATE TABLE solution (challengeId TEXT NOT NULL, file TEXT NOT NULL, content TEXT NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, PRIMARY KEY(challengeId, file))",
                )
                db.execSQL("INSERT INTO challenge_progress VALUES ('a', 3, 1, 0, 100)")
                db.execSQL("INSERT INTO solution VALUES ('b', 'main.hax', 'draft', 200)")
                db.version = 1
            }
            val store = open()
            assertEquals(Progress(bestStars = 3, hintsShown = 1, openedAt = 100), store.load("a").progress)
            assertEquals(SavedChallenge(Progress(openedAt = 200), mapOf("main.hax" to "draft")), store.load("b"))
            assertEquals(emptyList<SavedTool>(), store.loadTools())
            store.close()
        }
}
