package codehax.challenge

import androidx.compose.ui.text.input.TextFieldValue
import codehax.lang.TraceNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** `sum_to` through two calls of another function, one short of the answer. */
internal const val OFF_BY_ONE =
    "func add(a, b)\n  return a + b\nend\n\nfunc sum_to(n)\n  let total = 0\n" +
        "  for i from 1 to n - 1 do\n    total = add(total, i)\n  end\n  return total\nend"

@OptIn(ExperimentalCoroutinesApi::class)
class StepViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val model =
        ChallengeViewModel(sumTo.challenge, sumTo.starter, dispatcher = Dispatchers.Unconfined)

    private fun stepping(): StepState {
        model.onEvent(ChallengeEvent.CodeChanged(TextFieldValue(OFF_BY_ONE)))
        model.onEvent(ChallengeEvent.Run)
        model.onEvent(ChallengeEvent.StepThrough(1))
        return model.state.value.stepping!!
    }

    private fun on(event: StepEvent): StepState {
        model.onEvent(ChallengeEvent.Step(event))
        return model.state.value.stepping!!
    }

    @Test
    fun anExampleStartsAtItsFirstLine() {
        val state = stepping()

        assertEquals(0, state.at)
        assertEquals(6, state.step.line)
        assertEquals(listOf("sum_to(3)", "sum_to(10)"), state.examples)
        assertFalse(state.result!!.passed)
    }

    @Test
    fun aCallCanBeSkippedOver() {
        var state = stepping()
        while (!state.canSkip) state = on(StepEvent.Next)
        val calls = state.step.calls

        val after = on(StepEvent.Skip)

        assertEquals(calls, after.step.calls)
        assertTrue(after.happened().any { it == Happening.Note(TraceNote.Returned("add(0, 1)", "1")) })
        // The value it gave back is put away by the step after.
        assertEquals(listOf("total"), on(StepEvent.Next).changed.map { it.name })
    }

    @Test
    fun aMarkStopsTheRunThere() {
        stepping()
        on(StepEvent.ToggleMark(Mark("main.hax", 10)))

        assertEquals(10, on(StepEvent.ToMark).step.line)
        assertEquals(0, on(StepEvent.Restart).at)
    }

    @Test
    fun playingStopsAtTheEnd() {
        var state = stepping()
        state = on(StepEvent.Play)
        repeat(state.last + 3) { state = on(StepEvent.Tick) }

        assertTrue(state.atEnd)
        assertFalse(state.playing)
    }

    @Test
    fun anotherExampleKeepsTheMarks() {
        stepping()
        on(StepEvent.ToggleMark(Mark("main.hax", 10)))

        val other = on(StepEvent.Example(1))

        assertEquals(1, other.example)
        assertEquals(setOf(Mark("main.hax", 10)), other.marks)
    }

    @Test
    fun closingGoesBackToTheChallenge() {
        stepping()
        model.onEvent(ChallengeEvent.Step(StepEvent.Close))

        assertNull(model.state.value.stepping)
        assertNotNull(model.state.value.verdict)
    }
}
