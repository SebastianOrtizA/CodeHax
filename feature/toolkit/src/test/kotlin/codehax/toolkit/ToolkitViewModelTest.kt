package codehax.toolkit

import androidx.compose.ui.text.input.TextFieldValue
import codehax.data.InMemoryProgressStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val TWICE = "func twice(n)\n  return n * 2\nend"

@OptIn(ExperimentalCoroutinesApi::class)
class ToolkitViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val store = InMemoryProgressStore()

    private fun model(unlocked: Boolean = true) =
        ToolkitViewModel(store).apply { onEvent(ToolkitEvent.Shown(unlocked)) }

    private fun ToolkitViewModel.write(code: String) {
        onEvent(ToolkitEvent.CodeChanged(TextFieldValue(code)))
        onEvent(ToolkitEvent.Save)
    }

    private fun saved() = runBlocking { store.loadTools() }.map { it.name }

    @Test
    fun lockedOnlyWhileThereIsNothingToShow() {
        assertTrue(model(unlocked = false).state.value.locked)
        store.saveTool("twice", TWICE)
        assertFalse(model(unlocked = false).state.value.locked)
    }

    @Test
    fun aGoodToolIsSavedAndListed() {
        val model = model()
        model.onEvent(ToolkitEvent.New)
        model.write(TWICE)
        assertEquals(
            "twice",
            model.state.value.draft
                ?.justSaved,
        )
        model.onEvent(ToolkitEvent.SavedSeen)
        assertNull(model.state.value.draft)
        assertEquals("twice", model.state.value.fresh)
        assertEquals(
            listOf("twice"),
            model.state.value.tools
                ?.map { it.name },
        )
    }

    @Test
    fun aRefusedToolIsNotSaved() {
        val model = model()
        model.onEvent(ToolkitEvent.New)
        model.write("func f(a, b, c, d, e)\n  return 1\nend")
        assertTrue(
            model.state.value.draft!!
                .refused,
        )
        assertEquals(emptyList<String>(), saved())
    }

    @Test
    fun renamingAToolDoesNotLeaveTheOldOne() {
        store.saveTool("twice", TWICE)
        val model = model()
        model.onEvent(ToolkitEvent.Open("twice"))
        model.write(TWICE.replace("twice", "double"))
        assertEquals(listOf("double"), saved())
    }

    @Test
    fun unsavedCodeIsStillThereOnTheNextVisit() {
        val model = model()
        model.onEvent(ToolkitEvent.New)
        model.onEvent(ToolkitEvent.CodeChanged(TextFieldValue("func half")))
        model.onEvent(ToolkitEvent.CloseDraft)
        model.onEvent(ToolkitEvent.New)
        assertEquals(
            "func half",
            model.state.value.draft
                ?.code
                ?.text,
        )
    }

    @Test
    fun deletingRemovesIt() {
        store.saveTool("twice", TWICE)
        val model = model()
        model.onEvent(ToolkitEvent.Open("twice"))
        model.onEvent(ToolkitEvent.AskDelete)
        model.onEvent(ToolkitEvent.Delete)
        assertEquals(emptyList<String>(), saved())
        assertNull(model.state.value.draft)
    }
}
