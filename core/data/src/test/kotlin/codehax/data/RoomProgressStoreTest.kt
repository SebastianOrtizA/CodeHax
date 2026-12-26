package codehax.data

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
}
