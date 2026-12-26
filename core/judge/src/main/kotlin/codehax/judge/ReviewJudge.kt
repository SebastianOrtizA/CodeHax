package codehax.judge

import codehax.content.Principle
import codehax.content.Review

/** How an answer to a review challenge did. A wrong one never says which lines were right. */
sealed interface ReviewOutcome {
    data object Correct : ReviewOutcome

    /** A principle was named without marking any line: an unfinished answer, not a wrong one. */
    data object NeedLines : ReviewOutcome

    data class WrongLines(val right: Int, val extra: Int, val missing: Int) : ReviewOutcome

    data object WrongPrinciple : ReviewOutcome

    /** "Nothing is wrong", but something is. */
    data object MissedProblem : ReviewOutcome

    /** A problem was reported in code that is fine. */
    data object NoProblem : ReviewOutcome
}

/**
 * Checks the marked [lines] and the named [principle]. No code runs. With [Principle.NONE] the
 * marked lines do not matter.
 */
fun Review.check(
    lines: Set<Int>,
    principle: Principle,
): ReviewOutcome {
    val answer = answerLines.toSet()
    val right = lines.count { it in answer }
    return when {
        principle == Principle.NONE ->
            if (this.principle == Principle.NONE) ReviewOutcome.Correct else ReviewOutcome.MissedProblem
        lines.isEmpty() -> ReviewOutcome.NeedLines
        this.principle == Principle.NONE -> ReviewOutcome.NoProblem
        lines != answer -> ReviewOutcome.WrongLines(right, lines.size - right, answer.size - right)
        principle != this.principle -> ReviewOutcome.WrongPrinciple
        else -> ReviewOutcome.Correct
    }
}
