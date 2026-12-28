package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.ChallengeLoader
import codehax.data.InMemoryProgressStore
import codehax.lang.ErrorCode
import codehax.lang.SourceFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.io.File

internal val sumTo = ChallengeLoader.load(File("../../content/challenges/act1_basics/sum_to"))
internal val battery = ChallengeLoader.load(File("../../content/challenges/act2_objects/battery_cell"))

internal val relay = ChallengeLoader.load(File("../../content/challenges/act3_solid/ocp_shape_relay"))

@OptIn(ExperimentalCoroutinesApi::class)
class ChallengeViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val store = InMemoryProgressStore()

    private fun model() =
        ChallengeViewModel(
            sumTo.challenge,
            sumTo.starter,
            store,
            store.saved(sumTo.challenge.id),
            dispatcher = Dispatchers.Unconfined,
            reference = sumTo.reference,
        )

    private fun run(code: String): ChallengeUiState {
        val model = model()
        model.onEvent(ChallengeEvent.CodeChanged(TextFieldValue(code)))
        model.onEvent(ChallengeEvent.Run)
        return model.state.value
    }

    @Test
    fun aNewChallengeOpensOnItsProblem() {
        assertEquals(Tab.PROBLEM, model().state.value.tab)
    }

    @Test
    fun comingBackToChangedCodeOpensTheCode() {
        model().onEvent(ChallengeEvent.CodeChanged(TextFieldValue("# mine")))

        assertEquals(Tab.CODE, model().state.value.tab)
    }

    @Test
    fun passingTheExamplesIsNotCelebrated() {
        val state = run(sumTo.reference.single().source)
        // Heard, not celebrated.
        assertEquals(Effect.EXAMPLES_PASSED, state.effect)
        assertNull(state.stars)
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
                listOf(SourceFile("main.hax", battery.reference.single().source)),
                dispatcher = Dispatchers.Unconfined,
            )
        model.onEvent(ChallengeEvent.Submit)
        assertEquals(Effect.PASSED, model.state.value.effect)
        assertTrue(
            model.state.value.verdict!!
                .rules
                .single()
                .passed,
        )
    }

    private fun submit(
        code: String,
        hints: Int = 0,
    ): ChallengeViewModel {
        val model = model()
        repeat(hints) { model.onEvent(ChallengeEvent.Hint) }
        model.onEvent(ChallengeEvent.CodeChanged(TextFieldValue(code)))
        model.onEvent(ChallengeEvent.Submit)
        return model
    }

    @Test
    fun solvingShowsTheStarsAfterTheCelebration() {
        val model = submit(sumTo.reference.single().source)
        assertEquals(Effect.PASSED, model.state.value.effect)
        assertEquals(
            3,
            model.state.value.stars!!
                .count,
        )
        assertFalse(model.state.value.starsOpen)
        model.onEvent(ChallengeEvent.EffectShown)
        assertTrue(model.state.value.starsOpen)
        model.onEvent(ChallengeEvent.Improve)
        assertFalse(model.state.value.starsOpen)
        assertEquals(Tab.CODE, model.state.value.tab)
    }

    @Test
    fun aHardcodedAnswerFailsSubmit() {
        val code = "func sum_to(n)\n  if n == 3 then\n    return 6\n  end\n  return 55\nend"
        val state = submit(code).state.value
        assertEquals(Effect.FAILED, state.effect)
        assertNull(state.stars)
    }

    @Test
    fun aHintCostsAStar() {
        val stars = submit(sumTo.reference.single().source, hints = 1).state.value.stars!!
        assertFalse(stars.unaided)
        assertEquals(2, stars.count)
    }

    @Test
    fun hintsSurviveARestart() {
        model().onEvent(ChallengeEvent.Hint)
        assertEquals(1, model().state.value.hintsShown)
    }

    @Test
    fun theCodeSurvivesARestart() {
        model().onEvent(ChallengeEvent.KeyPressed("x"))
        assertEquals(
            sumTo.starter.single().source + "x",
            model()
                .state.value.code.text,
        )
    }

    @Test
    fun anUntouchedChallengeSavesNoDraft() {
        val model = model()
        model.onEvent(
            ChallengeEvent.CodeChanged(
                model.state.value.code
                    .copy(selection = TextRange.Zero),
            ),
        )
        assertTrue(store.saved(sumTo.challenge.id).files.isEmpty())
    }

    @Test
    fun replayingKeepsTheBestStars() {
        submit(sumTo.reference.single().source)
        submit(sumTo.reference.single().source, hints = 1)
        assertEquals(3, store.saved(sumTo.challenge.id).progress.bestStars)
    }
}
