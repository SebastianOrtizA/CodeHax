package codehax.challenge

import codehax.content.ChallengeLoader
import codehax.content.Principle
import codehax.data.InMemoryProgressStore
import codehax.judge.ReviewOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

internal val smell = ChallengeLoader.load(File("../../content/challenges/act3_solid/review_shape_smell")).challenge

class ReviewViewModelTest {
    private val store = InMemoryProgressStore()
    private val model = ReviewViewModel(smell, store)
    private val state get() = model.state.value

    private fun answer(
        principle: Principle,
        vararg lines: Int,
    ) {
        state.selected.forEach { model.onEvent(ReviewEvent.LineTapped(it)) }
        lines.forEach { model.onEvent(ReviewEvent.LineTapped(it)) }
        model.onEvent(ReviewEvent.Choose)
        model.onEvent(ReviewEvent.Picked(principle))
        model.onEvent(ReviewEvent.Check)
    }

    @Test
    fun aRightAnswerSolvesItAndLocksTheLines() {
        answer(Principle.OCP, 4, 6)
        assertTrue(state.solved)
        assertEquals(Effect.PASSED, state.effect)
        assertFalse(state.choosing)
        model.onEvent(ReviewEvent.LineTapped(1))
        assertEquals(setOf(4, 6), state.selected)
        model.onEvent(ReviewEvent.ShowStars)
        assertTrue(state.starsOpen)
    }

    @Test
    fun wrongAnswersAreCountedButUnfinishedOnesAreNot() {
        answer(Principle.OCP)
        assertEquals(ReviewOutcome.NeedLines, state.outcome)
        assertEquals(0, state.misses)
        answer(Principle.DRY, 4, 6)
        assertEquals(1, state.misses)
        assertEquals(Effect.FAILED, state.effect)
        answer(Principle.OCP, 4, 6)
        assertEquals(1, state.misses)
    }

    @Test
    fun aRestartDoesNotHandBackStars() {
        model.onEvent(ReviewEvent.Hint)
        answer(Principle.OCP, 5)
        val restored = ReviewViewModel(smell, store, store.saved(smell.id)).state.value
        assertEquals(1, restored.misses)
        assertEquals(1, restored.hintsShown)
        assertEquals(setOf(5), restored.selected)
        assertFalse(restored.solved)
    }

    @Test
    fun aSolvedOneStaysSolvedWithItsStars() {
        answer(Principle.DRY, 4, 6)
        answer(Principle.OCP, 4, 6)
        assertEquals(2, store.saved(smell.id).progress.bestStars)
        val restored = ReviewViewModel(smell, store, store.saved(smell.id)).state.value
        assertTrue(restored.solved)
        assertEquals(Principle.OCP, restored.principle)
        assertEquals(setOf(4, 6), restored.selected)
    }
}
