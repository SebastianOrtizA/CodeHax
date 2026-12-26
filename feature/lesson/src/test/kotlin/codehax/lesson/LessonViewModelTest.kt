package codehax.lesson

import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.Lesson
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

internal fun lesson(chapter: String) = Lesson.parse(File("../../content/lessons/$chapter.json").readText())

@OptIn(ExperimentalCoroutinesApi::class)
class LessonViewModelTest {
    private val loops = lesson("loops")

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun model(read: () -> Lesson = { loops }) =
        LessonViewModel(read, UnconfinedTestDispatcher(), UnconfinedTestDispatcher())

    /** On the second card, which has code to try. */
    private fun trying() = model().apply { onEvent(LessonEvent.Next) }

    @Test
    fun cardsGoFromTheFirstToTheSummaryAndNoFurther() {
        val model = model()
        model.onEvent(LessonEvent.Previous)
        assertEquals(0, model.state.value.card)
        repeat(20) { model.onEvent(LessonEvent.Next) }
        assertEquals(loops.cards.size, model.state.value.card)
        model.onEvent(LessonEvent.Closed)
        assertEquals(0, model.state.value.card)
    }

    @Test
    fun runningShowsWhatTheCodePrints() {
        val model = trying()
        model.onEvent(LessonEvent.Run)
        assertEquals(
            "Pulse 1\nPulse 2\nPulse 3",
            model.state.value.result
                ?.output
                ?.trim(),
        )
    }

    @Test
    fun aChangeReplacesTheCodeAndDropsTheOldResult() {
        val model = trying()
        model.onEvent(LessonEvent.Run)
        model.onEvent(LessonEvent.Changed(0))
        assertNull(model.state.value.result)
        assertTrue("to 5" in model.state.value.code.text)
        model.onEvent(LessonEvent.Reset)
        assertEquals(loops.cards[1].tryIt?.code, model.state.value.code.text)
    }

    @Test
    fun aMistakeTypedByThePlayerIsReported() {
        val model = trying()
        model.onEvent(LessonEvent.CodeChanged(TextFieldValue("print(totl)")))
        model.onEvent(LessonEvent.Run)
        assertEquals(
            ErrorCode.E_UNDEFINED_VAR,
            model.state.value.result
                ?.error
                ?.code,
        )
    }

    @Test
    fun aLessonThatCannotBeReadCanBeTriedAgain() {
        var broken = true
        val model =
            model {
                check(!broken) { "no file" }
                loops
            }
        assertTrue(model.state.value.failed)
        broken = false
        model.onEvent(LessonEvent.Retry)
        assertTrue(!model.state.value.failed && model.state.value.lesson != null)
    }
}
