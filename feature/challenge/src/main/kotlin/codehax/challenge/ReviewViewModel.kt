package codehax.challenge

import androidx.lifecycle.ViewModel
import codehax.content.Challenge
import codehax.content.Principle
import codehax.content.Review
import codehax.data.InMemoryProgressStore
import codehax.data.ProgressStore
import codehax.data.SavedChallenge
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

/** The marked lines are kept like a file of the player's, as `4,6`. */
private const val LINES = "lines"

class ReviewViewModel(
    private val challenge: Challenge,
    private val store: ProgressStore = InMemoryProgressStore(),
    restored: SavedChallenge = SavedChallenge(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(restore(restored))
    val state: StateFlow<ReviewUiState> = mutableState.asStateFlow()

    private fun restore(saved: SavedChallenge): ReviewUiState {
        val solved = saved.progress.solved
        return ReviewUiState(
            challenge,
            selected =
                saved.files[LINES]
                    ?.split(',')
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.toSet()
                    .orEmpty(),
            principle = challenge.review?.principle?.takeIf { solved },
            note = if (solved) ReviewNote.OUTCOME else ReviewNote.NONE,
            outcome = ReviewOutcome.Correct.takeIf { solved },
            misses = saved.progress.misses,
            hintsShown = minOf(saved.progress.hintsShown, challenge.hints.size),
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
                saveLines(selected)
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
        saveLines(selected)
        store.update(challenge.id) {
            // The same three stars the screen shows: solved, at the first try, without hints.
            val stars = if (correct) 1 + listOf(misses, current.hintsShown).count { n -> n == 0 } else 0
            it.copy(misses = misses, bestStars = maxOf(it.bestStars, stars))
        }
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

    private fun saveLines(lines: Set<Int>) = store.saveFile(challenge.id, LINES, lines.joinToString(","))

    /** Each press shows the next hint; once all are out, it keeps showing the last one. */
    private fun hint() {
        mutableState.update {
            if (it.solved) return@update it
            val shown = minOf(it.hintsShown + 1, challenge.hints.size)
            store.update(challenge.id) { progress -> progress.copy(hintsShown = shown) }
            it.copy(hintsShown = shown, note = ReviewNote.HINT, outcome = null)
        }
    }
}
