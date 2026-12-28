package codehax.challenge

import androidx.compose.ui.text.input.TextFieldValue
import codehax.data.InMemoryProgressStore
import codehax.data.SavedChallenge
import codehax.lang.ErrorCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The classes the player has to write, from the reference solution, which is all in one file. */
internal fun relayPart(name: String): String {
    val solution = relay.reference.single().source
    val circle = solution.indexOf("class Circle")
    val rect = solution.indexOf("class Rect")
    val total = solution.indexOf("func totalArea")
    return when (name) {
        "Circle.hax" -> solution.substring(circle, rect)
        "Rect.hax" -> solution.substring(rect, total)
        else -> solution.substring(total)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FilesViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val store = InMemoryProgressStore()
    private val id = relay.challenge.id

    private fun model(restored: SavedChallenge = store.saved(id)) =
        ChallengeViewModel(relay.challenge, relay.starter, store, restored, dispatcher = Dispatchers.Unconfined)

    private fun ChallengeViewModel.type(
        file: String,
        code: String,
    ) {
        onEvent(ChallengeEvent.FileSelected(file))
        onEvent(ChallengeEvent.CodeChanged(TextFieldValue(code)))
    }

    private fun ChallengeViewModel.solve() =
        listOf("Circle.hax", "Rect.hax", "main.hax").forEach { type(it, relayPart(it)) }

    @Test
    fun opensOnTheFirstFileThatCanBeEdited() {
        val state = model().state.value
        assertEquals("Circle.hax", state.file)
        assertFalse(state.locked)
    }

    @Test
    fun eachFileIsSavedAndRestoredByItself() {
        model().solve()
        assertEquals(setOf("Circle.hax", "Rect.hax", "main.hax"), store.saved(id).files.keys)
        val state = model().state.value
        assertEquals(
            relayPart("Rect.hax"),
            state.allFiles
                .single { it.name == "Rect.hax" }
                .code.text,
        )
    }

    @Test
    fun aLockedFileCannotBeChangedAndIgnoresWhatWasSaved() {
        val model = model(SavedChallenge(files = mapOf("Shape.hax" to "junk")))
        model.type("Shape.hax", "junk")
        val state = model.state.value
        assertTrue(state.locked)
        assertTrue(state.code.text.startsWith("interface Shape"))
        assertFalse("Shape.hax" in store.saved(id).files)
    }

    @Test
    fun theFilesRunAsOneProgram() {
        val model = model()
        model.solve()
        model.onEvent(ChallengeEvent.Submit)
        assertTrue(
            model.state.value.verdict!!
                .passed,
        )
    }

    @Test
    fun anErrorOpensItsFile() {
        val model = model()
        model.solve()
        model.type("Rect.hax", relayPart("Rect.hax").trimEnd().removeSuffix("end"))
        model.onEvent(ChallengeEvent.FileSelected("main.hax"))
        model.onEvent(ChallengeEvent.Run)
        val state = model.state.value
        assertEquals("Rect.hax", state.file)
        assertEquals(ErrorCode.E_MISSING_END, state.errorHere?.code)
        assertEquals(setOf("Rect.hax"), state.badFiles)
        assertEquals(Tab.CODE, state.tab)
    }

    @Test
    fun undoStaysInTheOpenFile() {
        val model = model()
        model.type("Circle.hax", "one")
        model.type("Rect.hax", "two")
        model.onEvent(ChallengeEvent.Undo)
        val files =
            model.state.value.allFiles
                .associate { it.name to it.code.text }
        assertEquals("one", files["Circle.hax"])
        assertTrue(files.getValue("Rect.hax").startsWith("# Add the Rect"))
    }
}
