package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import codehax.content.Challenge
import codehax.editor.EditorHistory
import codehax.editor.insert
import codehax.judge.IoJudge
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
    val verdict: Verdict? = null,
    val effect: Effect? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hintsShown: Int = 0,
    val hintOpen: Boolean = false,
)

sealed interface ChallengeEvent {
    data class CodeChanged(val value: TextFieldValue) : ChallengeEvent

    data class KeyPressed(val text: String) : ChallengeEvent

    data object Undo : ChallengeEvent

    data object Redo : ChallengeEvent

    data class TabSelected(val tab: Tab) : ChallengeEvent

    data object Run : ChallengeEvent

    data object Stop : ChallengeEvent

    data object Hint : ChallengeEvent

    data object HintClosed : ChallengeEvent

    data object EffectShown : ChallengeEvent
}

private const val CODE_KEY = "code"

class ChallengeViewModel(
    private val challenge: Challenge,
    starter: String,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val judge = IoJudge(challenge)
    private val history = EditorHistory()
    private var job: Job? = null

    private val mutableState =
        MutableStateFlow(
            (saved.get<String>(CODE_KEY) ?: starter).let {
                ChallengeUiState(challenge, TextFieldValue(it, TextRange(it.length)))
            },
        )
    val state: StateFlow<ChallengeUiState> = mutableState.asStateFlow()

    fun onEvent(event: ChallengeEvent) {
        val current = state.value
        when (event) {
            is ChallengeEvent.CodeChanged -> edit(event.value)
            is ChallengeEvent.KeyPressed -> edit(current.code.insert(event.text))
            ChallengeEvent.Undo -> show(history.undo(current.code))
            ChallengeEvent.Redo -> show(history.redo(current.code))
            is ChallengeEvent.TabSelected -> mutableState.update { it.copy(tab = event.tab, hintOpen = false) }
            ChallengeEvent.Run -> run()
            ChallengeEvent.Stop -> {
                job?.cancel()
                mutableState.update { it.copy(running = false) }
            }
            ChallengeEvent.Hint -> hint()
            ChallengeEvent.HintClosed -> mutableState.update { it.copy(hintOpen = false) }
            ChallengeEvent.EffectShown -> mutableState.update { it.copy(effect = null) }
        }
    }

    private fun edit(value: TextFieldValue) {
        history.record(state.value.code, value)
        show(value)
    }

    private fun show(value: TextFieldValue) {
        val changed = value.text != state.value.code.text
        saved[CODE_KEY] = value.text
        mutableState.update {
            it.copy(
                code = value,
                // Results belong to the code that produced them.
                verdict = if (changed) null else it.verdict,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
    }

    /** Each press shows the next hint; once all are out, it reopens the last one. */
    private fun hint() =
        mutableState.update {
            if (it.hintOpen) {
                it.copy(hintOpen = false)
            } else {
                it.copy(hintOpen = true, hintsShown = minOf(it.hintsShown + 1, challenge.hints.size))
            }
        }

    private fun run() {
        if (state.value.running) return
        val source = state.value.code.text
        mutableState.update { it.copy(running = true, verdict = null, effect = null, hintOpen = false) }
        job =
            viewModelScope.launch {
                // Interrupting lets Stop return at once; the run itself also ends at its own time limit.
                val verdict = runInterruptible(dispatcher) { judge.run(listOf(SourceFile("main.hax", source))) }
                mutableState.update {
                    // The player may have typed while it ran: then the result is out of date.
                    if (it.code.text != source) {
                        it.copy(running = false)
                    } else {
                        it.copy(
                            running = false,
                            verdict = verdict,
                            tab = if (verdict.compileErrors.isEmpty()) Tab.TESTS else Tab.CODE,
                            effect = if (verdict.passed) Effect.PASSED else Effect.FAILED,
                        )
                    }
                }
            }
    }
}
