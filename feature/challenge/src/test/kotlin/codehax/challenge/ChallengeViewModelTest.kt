package codehax.challenge

import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.ChallengeLoader
import codehax.lang.ErrorCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

internal val sumTo = ChallengeLoader.load(File("../../content/challenges/act1_basics/sum_to"))
internal val battery = ChallengeLoader.load(File("../../content/challenges/act2_objects/battery_cell"))

@OptIn(ExperimentalCoroutinesApi::class)
class ChallengeViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun model() =
        ChallengeViewModel(sumTo.challenge, sumTo.starter.single().source, dispatcher = Dispatchers.Unconfined)

    private fun run(code: String): ChallengeUiState {
        val model = model()
        model.onEvent(ChallengeEvent.CodeChanged(TextFieldValue(code)))
        model.onEvent(ChallengeEvent.Run)
        return model.state.value
    }

    @Test
    fun theReferenceSolutionPasses() {
        val state = run(sumTo.reference.single().source)
        assertEquals(Effect.PASSED, state.effect)
        assertEquals(Tab.TESTS, state.tab)
    }

    @Test
    fun theStarterFails() {
        val state = run(sumTo.starter.single().source)
        assertEquals(Effect.FAILED, state.effect)
        assertTrue(state.verdict!!.cases.none { it.passed })
    }

    @Test
    fun aCompileErrorStaysOnTheCode() {
        val state = run("func sum_to(n)\n  return 0\n")
        assertEquals(Tab.CODE, state.tab)
        assertEquals(
            1,
            state.verdict!!
                .compileErrors
                .first()
                .span.line,
        )
    }

    @Test
    fun anEndlessLoopIsStopped() {
        val state = run("func sum_to(n)\n  while true do\n  end\n  return 0\nend\n")
        assertEquals(
            ErrorCode.E_STEP_LIMIT,
            state.verdict!!
                .cases
                .first()
                .errorCode,
        )
        assertTrue(!state.running)
    }

    @Test
    fun editingClearsTheResultsAndCanBeUndone() {
        val model = model()
        val starter = model.state.value.code.text
        model.onEvent(ChallengeEvent.Run)
        model.onEvent(ChallengeEvent.KeyPressed("x"))
        assertNull(model.state.value.verdict)
        model.onEvent(ChallengeEvent.Undo)
        assertEquals(starter, model.state.value.code.text)
    }

    @Test
    fun hintsAreGivenOneByOne() {
        val model = model()
        repeat(9) {
            model.onEvent(ChallengeEvent.Hint)
            model.onEvent(ChallengeEvent.HintClosed)
        }
        assertEquals(3, model.state.value.hintsShown)
    }

    @Test
    fun anApiChallengeRunsItsScriptsAndRules() {
        val model =
            ChallengeViewModel(
                battery.challenge,
                battery.reference.single().source,
                dispatcher = Dispatchers.Unconfined,
            )
        model.onEvent(ChallengeEvent.Run)
        assertEquals(Effect.PASSED, model.state.value.effect)
        assertTrue(
            model.state.value.verdict!!
                .rules
                .single()
                .passed,
        )
    }
}
