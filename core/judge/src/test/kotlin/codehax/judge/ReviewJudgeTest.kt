package codehax.judge

import codehax.content.Localized
import codehax.content.Principle
import codehax.content.Review
import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewJudgeTest {
    private val text = Localized("t", "t")
    private val review = Review("a\nb\nc\nd", listOf(2, 4), Principle.OCP, text, text)
    private val fine = review.copy(answerLines = emptyList(), principle = Principle.NONE)

    @Test
    fun theLinesAndThePrincipleMustBothMatch() {
        assertEquals(ReviewOutcome.Correct, review.check(setOf(4, 2), Principle.OCP))
        assertEquals(ReviewOutcome.WrongPrinciple, review.check(setOf(2, 4), Principle.DRY))
        assertEquals(ReviewOutcome.WrongLines(1, 1, 1), review.check(setOf(2, 3), Principle.OCP))
        assertEquals(ReviewOutcome.WrongLines(2, 1, 0), review.check(setOf(1, 2, 4), Principle.OCP))
    }

    @Test
    fun aPrincipleWithoutLinesIsNotAnAnswerYet() {
        assertEquals(ReviewOutcome.NeedLines, review.check(emptySet(), Principle.OCP))
    }

    @Test
    fun sayingThatNothingIsWrongIgnoresTheLines() {
        assertEquals(ReviewOutcome.MissedProblem, review.check(setOf(2, 4), Principle.NONE))
        assertEquals(ReviewOutcome.Correct, fine.check(setOf(1), Principle.NONE))
        assertEquals(ReviewOutcome.NoProblem, fine.check(setOf(1), Principle.SRP))
    }
}
