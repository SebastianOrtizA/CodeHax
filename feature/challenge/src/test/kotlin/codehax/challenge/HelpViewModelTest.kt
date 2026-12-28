package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.data.InMemoryProgressStore
import codehax.editor.Suggestion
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

/** Suggestions, jumping to an error and the free first hint. */
@OptIn(ExperimentalCoroutinesApi::class)
class HelpViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val store = InMemoryProgressStore()
    private val wrong = "func sum_to(n)\n  return 0\nend"
    private val right = sumTo.reference.single().source

    private fun model() =
        ChallengeViewModel(
            sumTo.challenge,
            sumTo.starter,
            store,
            store.saved(sumTo.challenge.id),
            dispatcher = Dispatchers.Unconfined,
            reference = sumTo.reference,
        )

    private fun ChallengeViewModel.type(code: String) =
        onEvent(ChallengeEvent.CodeChanged(TextFieldValue(code, TextRange(code.length))))

    private fun ChallengeViewModel.submit(code: String) {
        type(code)
        onEvent(ChallengeEvent.Submit)
    }

    private fun ChallengeViewModel.miss(times: Int) = repeat(times) { submit(wrong) }

    @Test
    fun aSuggestionFinishesTheName() {
        val model = model()
        model.type("let total = 0\nreturn tot")
        val found = completionFor(model.state.value)!!
        model.onEvent(ChallengeEvent.Suggested(found.typed, found.suggestions.first(), template = false))
        assertEquals("let total = 0\nreturn total", model.state.value.code.text)
    }

    @Test
    fun aSuggestedWordGoesInAsItsKeyWouldPutIt() {
        val model = model()
        model.type("fo")
        model.onEvent(ChallengeEvent.Suggested("fo", Suggestion("for", keyword = true), template = true))
        assertEquals("for ▢ in ▢ do\n  ▢\nend", model.state.value.code.text)
    }

    @Test
    fun jumpingPutsTheCursorAfterWhatIsWrong() {
        val model = model()
        model.type("func sum_to(n)\n  return totl\nend")
        model.onEvent(ChallengeEvent.Run)
        model.onEvent(ChallengeEvent.Explain)
        model.onEvent(ChallengeEvent.JumpToLine)
        val state = model.state.value
        assertEquals(2, state.jump?.line)
        assertEquals(state.code.text.indexOf("totl") + 4, state.code.selection.min)
        assertFalse(state.explaining)
        // Asked again, it is a new request.
        model.onEvent(ChallengeEvent.JumpToLine)
        assertEquals(
            2,
            model.state.value.jump
                ?.id,
        )
    }

    @Test
    fun theThirdMissOffersAFreeHint() {
        val model = model()
        model.miss(2)
        assertFalse(model.state.value.nudge)
        model.miss(1)
        assertTrue(model.state.value.nudge)
        model.onEvent(ChallengeEvent.NudgeDismissed)
        assertFalse(model.state.value.nudge)
        assertTrue(model.state.value.freeHintOffered)
    }

    @Test
    fun theFreeHintKeepsTheStar() {
        val model = model()
        model.miss(3)
        model.onEvent(ChallengeEvent.FreeHint)
        assertEquals(Tab.CODE, model.state.value.tab)
        assertTrue(model.state.value.hintOpen)
        assertEquals(0, model.state.value.paidHints)
        model.submit(right)
        assertEquals(
            3,
            model.state.value.stars!!
                .count,
        )
    }

    @Test
    fun theSecondHintStillCostsTheStar() {
        val model = model()
        model.miss(3)
        repeat(2) {
            model.onEvent(ChallengeEvent.Hint)
            model.onEvent(ChallengeEvent.HintClosed)
        }
        assertEquals(1, model.state.value.paidHints)
    }

    @Test
    fun missesAndTheFreeHintOutlastTheVisit() {
        val first = model()
        first.miss(3)
        first.onEvent(ChallengeEvent.Hint)
        val again = model().state.value
        assertEquals(3, again.misses)
        assertTrue(again.freeHint)
        assertEquals(0, again.paidHints)
    }

    @Test
    fun aHintAlreadyPaidForBringsNoOffer() {
        val model = model()
        model.onEvent(ChallengeEvent.Hint)
        model.miss(3)
        assertFalse(model.state.value.nudge)
    }

    @Test
    fun runsAndCodeThatDoesNotCompileAreNotMisses() {
        val model = model()
        model.type(wrong)
        model.onEvent(ChallengeEvent.Run)
        model.submit("func sum_to(n)")
        assertEquals(0, model.state.value.misses)
    }
}
