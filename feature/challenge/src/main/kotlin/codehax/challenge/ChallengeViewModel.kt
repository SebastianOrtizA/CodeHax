package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import codehax.content.Challenge
import codehax.data.InMemoryProgressStore
import codehax.data.ProgressStore
import codehax.data.SavedChallenge
import codehax.editor.Branch
import codehax.editor.EditorHistory
import codehax.editor.addBranch
import codehax.editor.addWord
import codehax.editor.blankLine
import codehax.editor.insert
import codehax.editor.nextBlank
import codehax.editor.selectBlankOnLine
import codehax.editor.snapToBlank
import codehax.judge.Judge
import codehax.judge.Stars
import codehax.judge.Verdict
import codehax.lang.SourceFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

enum class Tab { PROBLEM, CODE, TESTS, OUTPUT }

/** An animation that still has to play once. */
enum class Effect { PASSED, FAILED }

data class ChallengeUiState(
    val challenge: Challenge,
    val code: TextFieldValue,
    val tab: Tab = Tab.CODE,
    val running: Boolean = false,
    /** The run in progress is a "Submit". */
    val submitting: Boolean = false,
    val verdict: Verdict? = null,
    val effect: Effect? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hintsShown: Int = 0,
    val hintOpen: Boolean = false,
    /** The verdict came from "Submit". */
    val submitted: Boolean = false,
    /** Earned by the last submit; null when it did not solve the challenge. */
    val stars: Stars? = null,
    val starsOpen: Boolean = false,
    /** A run was refused: the line of the first blank still to fill. */
    val blankLine: Int? = null,
)

sealed interface ChallengeEvent {
    data class CodeChanged(val value: TextFieldValue) : ChallengeEvent

    data class KeyPressed(val text: String) : ChallengeEvent

    /** A word of the language; with [template], its whole shape with blanks. */
    data class WordPressed(val word: String, val template: Boolean) : ChallengeEvent

    data class BranchPressed(val branch: Branch, val template: Boolean) : ChallengeEvent

    data object NextBlank : ChallengeEvent

    data object Undo : ChallengeEvent

    data object Redo : ChallengeEvent

    data class TabSelected(val tab: Tab) : ChallengeEvent

    data object Run : ChallengeEvent

    data object Submit : ChallengeEvent

    data object Stop : ChallengeEvent

    data object ShowStars : ChallengeEvent

    data object StarsClosed : ChallengeEvent

    /** From the stars back to the code. */
    data object Improve : ChallengeEvent

    data object Hint : ChallengeEvent

    data object HintClosed : ChallengeEvent

    data object EffectShown : ChallengeEvent
}

private const val FILE = "main.hax"

class ChallengeViewModel(
    private val challenge: Challenge,
    starter: String,
    private val store: ProgressStore = InMemoryProgressStore(),
    restored: SavedChallenge = SavedChallenge(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    reference: List<SourceFile> = emptyList(),
    mutants: List<SourceFile> = emptyList(),
) : ViewModel() {
    private val judge = Judge.of(challenge, reference, mutants)
    private val history = EditorHistory()
    private var job: Job? = null

    private val mutableState =
        MutableStateFlow(
            (restored.files[FILE] ?: starter).let {
                ChallengeUiState(
                    challenge,
                    TextFieldValue(it, TextRange(it.length)),
                    hintsShown = minOf(restored.progress.hintsShown, challenge.hints.size),
                )
            },
        )
    val state: StateFlow<ChallengeUiState> = mutableState.asStateFlow()

    fun onEvent(event: ChallengeEvent) {
        val current = state.value
        when (event) {
            is ChallengeEvent.CodeChanged -> edit(event.value.snapToBlank(current.code))
            is ChallengeEvent.KeyPressed -> edit(current.code.insert(event.text))
            is ChallengeEvent.WordPressed -> edit(current.code.addWord(event.word, event.template))
            is ChallengeEvent.BranchPressed -> edit(current.code.addBranch(event.branch, event.template))
            ChallengeEvent.NextBlank -> show(current.code.nextBlank())
            ChallengeEvent.Undo -> show(history.undo(current.code))
            ChallengeEvent.Redo -> show(history.redo(current.code))
            is ChallengeEvent.TabSelected -> mutableState.update { it.copy(tab = event.tab, hintOpen = false) }
            ChallengeEvent.Run -> run(submit = false)
            ChallengeEvent.Submit -> run(submit = true)
            ChallengeEvent.ShowStars -> mutableState.update { it.copy(starsOpen = it.stars != null) }
            ChallengeEvent.StarsClosed -> mutableState.update { it.copy(starsOpen = false) }
            ChallengeEvent.Improve -> mutableState.update { it.copy(starsOpen = false, tab = Tab.CODE) }
            ChallengeEvent.Stop -> {
                job?.cancel()
                mutableState.update { it.copy(running = false, submitting = false) }
            }
            ChallengeEvent.Hint -> hint()
            ChallengeEvent.HintClosed -> mutableState.update { it.copy(hintOpen = false) }
            // The stars come up once the celebration is over.
            ChallengeEvent.EffectShown ->
                mutableState.update {
                    it.copy(effect = null, starsOpen = it.starsOpen || (it.effect == Effect.PASSED && it.stars != null))
                }
        }
    }

    private fun edit(value: TextFieldValue) {
        history.record(state.value.code, value)
        show(value)
    }

    private fun show(value: TextFieldValue) {
        val changed = value.text != state.value.code.text
        // Moving the cursor saves nothing, so an untouched challenge keeps following its starter.
        if (changed) store.saveFile(challenge.id, FILE, value.text)
        mutableState.update {
            it.copy(
                code = value,
                // Results belong to the code that produced them.
                verdict = if (changed) null else it.verdict,
                blankLine = if (changed) null else it.blankLine,
                stars = if (changed) null else it.stars,
                starsOpen = it.starsOpen && !changed,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
    }

    private fun keepBest(stars: Stars) {
        if (stars.solved) {
            store.update(challenge.id) { it.copy(bestStars = maxOf(it.bestStars, stars.count)) }
        }
    }

    /** Each press shows the next hint; once all are out, it reopens the last one. */
    private fun hint() =
        mutableState.update {
            if (it.hintOpen) {
                it.copy(hintOpen = false)
            } else {
                val shown = minOf(it.hintsShown + 1, challenge.hints.size)
                store.update(challenge.id) { progress -> progress.copy(hintsShown = shown) }
                it.copy(hintOpen = true, hintsShown = shown)
            }
        }

    /** Code with a blank cannot run: go to the blank instead. */
    private fun refuse(line: Int) =
        mutableState.update {
            it.copy(
                code = it.code.selectBlankOnLine(line),
                tab = Tab.CODE,
                blankLine = line,
                verdict = null,
                stars = null,
                hintOpen = false,
                effect = Effect.FAILED,
            )
        }

    private fun run(submit: Boolean) {
        if (state.value.running) return
        val source = state.value.code.text
        blankLine(source)?.let { line -> return refuse(line) }
        mutableState.update {
            it.copy(
                running = true,
                submitting = submit,
                verdict = null,
                stars = null,
                starsOpen = false,
                effect = null,
                hintOpen = false,
                blankLine = null,
                tab = if (submit) Tab.TESTS else it.tab,
            )
        }
        job =
            viewModelScope.launch {
                val files = listOf(SourceFile(FILE, source))
                // Interrupting lets Stop return at once; the run itself also ends at its own time limit.
                val verdict = runInterruptible(dispatcher) { if (submit) judge.submit(files) else judge.run(files) }
                // Saved even if the code has changed since: what was submitted did solve it.
                if (submit) keepBest(judge.stars(verdict, state.value.hintsShown))
                mutableState.update {
                    // The player may have typed while it ran: then the result is out of date.
                    if (it.code.text != source) {
                        it.copy(running = false, submitting = false)
                    } else {
                        it.copy(
                            running = false,
                            submitting = false,
                            submitted = submit,
                            verdict = verdict,
                            stars = judge.stars(verdict, it.hintsShown).takeIf { stars -> stars.solved },
                            tab = if (verdict.compileErrors.isEmpty()) Tab.TESTS else Tab.CODE,
                            // Only a submit is worth celebrating: passing the examples is not solving it.
                            effect =
                                when {
                                    !verdict.passed -> Effect.FAILED
                                    submit -> Effect.PASSED
                                    else -> null
                                },
                        )
                    }
                }
            }
    }
}
