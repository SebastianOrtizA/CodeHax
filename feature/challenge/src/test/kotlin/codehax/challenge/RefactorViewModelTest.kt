package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.lang.Refusal
import codehax.lang.SourceFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class RefactorViewModelTest {
    private val code = "func sum_to(n)\n  let t = 0\n  for i from 1 to n do\n    t += i\n  end\n  return t\nend"

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun model() = ChallengeViewModel(sumTo.challenge, listOf(SourceFile("main.hax", code)))

    private fun ChallengeViewModel.cursor(at: Int) =
        onEvent(ChallengeEvent.CodeChanged(TextFieldValue(state.value.code.text, TextRange(at))))

    private fun ChallengeViewModel.helper(event: RefactorEvent) = onEvent(ChallengeEvent.Refactor(event))

    private val ChallengeViewModel.helpers get() = state.value.helpers

    @Test
    fun tappingAPlayersNameOffersToRenameIt() {
        val model = model()
        model.cursor(code.indexOf("t = 0"))
        assertEquals("t", model.helpers.picked?.name)
        model.cursor(code.indexOf("return"))
        assertNull(model.helpers.picked)
    }

    @Test
    fun renamesAndTakesItBack() {
        val model = model()
        model.cursor(code.indexOf("t = 0"))
        model.helper(RefactorEvent.Open(ChangeKind.RENAME))
        assertNull(model.helpers.sheet?.done)
        model.helper(RefactorEvent.NameTyped("total"))
        assertEquals(
            3,
            model.helpers.sheet
                ?.done
                ?.places,
        )
        model.helper(RefactorEvent.Apply)
        assertEquals(
            code.replace("t = 0", "total = 0").replace("t += i", "total += i").replace("return t", "return total"),
            model.state.value.code.text,
        )
        assertEquals("total", model.helpers.made?.to)
        model.helper(RefactorEvent.Undo)
        assertEquals(code, model.state.value.code.text)
        assertNull(model.helpers.made)
    }

    @Test
    fun theNameTheJudgeCallsStays() {
        val model = model()
        model.cursor(code.indexOf("sum_to") + 2)
        model.helper(RefactorEvent.Open(ChangeKind.RENAME))
        model.helper(RefactorEvent.NameTyped("add_up"))
        assertEquals(
            Refusal.KEPT,
            model.helpers.sheet
                ?.refused
                ?.why,
        )
    }

    @Test
    fun tappingLineNumbersPicksWholeLines() {
        val model = model()
        model.helper(RefactorEvent.LineTapped(2))
        assertEquals(2..2, model.helpers.picked?.lines)
        model.helper(RefactorEvent.LineTapped(5))
        assertEquals(2..5, model.helpers.picked?.lines)
        model.helper(RefactorEvent.Open(ChangeKind.FUNCTION))
        model.helper(RefactorEvent.NameTyped("add_up"))
        assertNotNull(model.helpers.sheet?.done)
        assertEquals(
            "t",
            model.helpers.sheet
                ?.done
                ?.gives,
        )
        model.helper(RefactorEvent.Cancel)
        assertNull(model.helpers.sheet)
        assertEquals(code, model.state.value.code.text)
    }

    @Test
    fun halfABlockIsRefusedBeforeThereIsAName() {
        val model = model()
        model.helper(RefactorEvent.LineTapped(3))
        model.helper(RefactorEvent.LineTapped(4))
        model.helper(RefactorEvent.Open(ChangeKind.FUNCTION))
        assertEquals(
            Refusal.HALF_BLOCK,
            model.helpers.sheet
                ?.refused
                ?.why,
        )
    }

    @Test
    fun typingPutsTheKeysBack() {
        val model = model()
        model.helper(RefactorEvent.LineTapped(2))
        model.onEvent(ChallengeEvent.KeyPressed(" "))
        assertNull(model.helpers.picked)
    }
}
