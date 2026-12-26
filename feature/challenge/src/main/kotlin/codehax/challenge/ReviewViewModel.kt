package codehax.challenge

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import codehax.content.Challenge
import codehax.content.Principle
import codehax.content.Review
import codehax.judge.ReviewOutcome
import codehax.judge.check
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the bar under the code is showing, besides how many lines are marked. */
enum class ReviewNote { NONE, OUTCOME, HINT }

data class ReviewUiState(
    val challenge: Challenge,
    /** 1-based line numbers. */
    val selected: Set<Int> = emptySet(),
    val principle: Principle? = null,
    val choosing: Boolean = false,
    val note: ReviewNote = ReviewNote.NONE,
    /** How the last answer did. */
    val outcome: ReviewOutcome? = null,
    /** Wrong answers given so far. */
    val misses: Int = 0,
    val hintsShown: Int = 0,
    val starsOpen: Boolean = false,
    /** An animation that still has to play once. */
    val effect: Effect? = null,
) {
    val review: Review get() = requireNotNull(challenge.review)
    val solved: Boolean get() = outcome == ReviewOutcome.Correct
}

sealed interface ReviewEvent {
    data class LineTapped(val line: Int) : ReviewEvent

    data object Choose : ReviewEvent

    data object ChooseClosed : ReviewEvent

    data class Picked(val principle: Principle) : ReviewEvent

    data object Check : ReviewEvent

    data object Hint : ReviewEvent

    data object ShowStars : ReviewEvent

    data object StarsClosed : ReviewEvent

    data object EffectShown : ReviewEvent
}

private const val LINES_KEY = "lines"
private const val MISSES_KEY = "misses"
private const val HINTS_KEY = "hints"
private const val SOLVED_KEY = "solved"

class ReviewViewModel(
    private val challenge: Challenge,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(restored())
    val state: StateFlow<ReviewUiState> = mutableState.asStateFlow()

    // Misses and hints are kept, or a restart would hand back the stars they cost.
    private fun restored(): ReviewUiState {
        val solved = saved[SOLVED_KEY] ?: false
        return ReviewUiState(
            challenge,
            selected = saved.get<IntArray>(LINES_KEY)?.toSet().orEmpty(),
            note = if (solved) ReviewNote.OUTCOME else ReviewNote.NONE,
            outcome = ReviewOutcome.Correct.takeIf { solved },
            misses = saved[MISSES_KEY] ?: 0,
            hintsShown = saved[HINTS_KEY] ?: 0,
        )
    }

    fun onEvent(event: ReviewEvent) {
        when (event) {
            is ReviewEvent.LineTapped -> mark(event.line)
            ReviewEvent.Choose -> mutableState.update { it.copy(choosing = !it.solved) }
            ReviewEvent.ChooseClosed -> mutableState.update { it.copy(choosing = false) }
            is ReviewEvent.Picked -> mutableState.update { it.copy(principle = event.principle) }
            ReviewEvent.Check -> answer()
            ReviewEvent.Hint -> hint()
            ReviewEvent.ShowStars -> mutableState.update { it.copy(starsOpen = it.solved, effect = null) }
            ReviewEvent.StarsClosed -> mutableState.update { it.copy(starsOpen = false) }
            ReviewEvent.EffectShown -> mutableState.update { it.copy(effect = null) }
        }
    }

    private fun mark(line: Int) {
        mutableState.update {
            val blank =
                it.review.code
                    .lines()
                    .getOrNull(line - 1)
                    .isNullOrBlank()
            if (it.solved || blank) {
                it
            } else {
                val selected = if (line in it.selected) it.selected - line else it.selected + line
                saved[LINES_KEY] = selected.toIntArray()
                // What was said about the last answer no longer applies.
                it.copy(selected = selected, note = ReviewNote.NONE, outcome = null)
            }
        }
    }

    private fun answer() {
        val current = state.value
        val principle = current.principle ?: return
        if (current.solved) return
        val outcome = current.review.check(current.selected, principle)
        val correct = outcome == ReviewOutcome.Correct
        val missed = !correct && outcome != ReviewOutcome.NeedLines
        val misses = current.misses + if (missed) 1 else 0
        // Show the answer itself, even if "nothing is wrong" was said with lines marked.
        val selected = if (correct) current.review.answerLines.toSet() else current.selected
        saved[LINES_KEY] = selected.toIntArray()
        saved[MISSES_KEY] = misses
        saved[SOLVED_KEY] = correct
        mutableState.update {
            it.copy(
                selected = selected,
                choosing = false,
                note = ReviewNote.OUTCOME,
                outcome = outcome,
                misses = misses,
                effect =
                    when {
                        correct -> Effect.PASSED
                        missed -> Effect.FAILED
                        else -> null
                    },
            )
        }
    }

    /** Each press shows the next hint; once all are out, it keeps showing the last one. */
    private fun hint() {
        mutableState.update {
            if (it.solved) return@update it
            val shown = minOf(it.hintsShown + 1, challenge.hints.size)
            saved[HINTS_KEY] = shown
            it.copy(hintsShown = shown, note = ReviewNote.HINT, outcome = null)
        }
    }
}
