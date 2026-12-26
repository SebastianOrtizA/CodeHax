package codehax.lesson

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import codehax.content.Lesson
import codehax.i18n.Messages
import codehax.lang.Hax
import codehax.lang.RunResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.util.Locale

data class LessonUiState(
    /** Null until it has been read. */
    val lesson: Lesson? = null,
    val failed: Boolean = false,
    /** The cards of the lesson, then one more for the summary. */
    val card: Int = 0,
    /** The code on the card being read, when it has some to try. */
    val code: TextFieldValue = TextFieldValue(),
    val running: Boolean = false,
    /** What the last run of [code] did; null when it has not run as it is now. */
    val result: RunResult? = null,
    /** On a before-and-after card, which of the two is shown. */
    val after: Boolean = false,
) {
    val cards: Int get() = lesson?.let { it.cards.size + 1 } ?: 0
}

sealed interface LessonEvent {
    data object Next : LessonEvent

    data object Previous : LessonEvent

    data class CodeChanged(val value: TextFieldValue) : LessonEvent

    /** One of the ready-made changes. */
    data class Changed(val index: Int) : LessonEvent

    data object Reset : LessonEvent

    data object Run : LessonEvent

    data object Stop : LessonEvent

    data class Compare(val after: Boolean) : LessonEvent

    data object Retry : LessonEvent

    /** The lesson was left: it starts from the first card next time. */
    data object Closed : LessonEvent
}

class LessonViewModel(
    private val read: () -> Lesson,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val loader: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = mutableState.asStateFlow()
    private var job: Job? = null

    init {
        load()
    }

    fun onEvent(event: LessonEvent) {
        val current = state.value
        when (event) {
            LessonEvent.Next -> show(current.card + 1)
            LessonEvent.Previous -> show(current.card - 1)
            is LessonEvent.CodeChanged -> edit(event.value)
            is LessonEvent.Changed -> {
                val change =
                    current.lesson
                        ?.cards
                        ?.getOrNull(current.card)
                        ?.tryIt
                        ?.changes
                        ?.getOrNull(event.index)
                if (change != null) edit(TextFieldValue(change.code))
            }
            LessonEvent.Reset -> show(current.card)
            LessonEvent.Run -> run()
            LessonEvent.Stop -> stop()
            is LessonEvent.Compare -> mutableState.update { it.copy(after = event.after) }
            LessonEvent.Retry -> load()
            LessonEvent.Closed -> show(0)
        }
    }

    private fun load() {
        mutableState.update { it.copy(failed = false) }
        viewModelScope.launch {
            try {
                val lesson = runInterruptible(loader) { read() }
                mutableState.update { it.copy(lesson = lesson) }
                show(0)
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                mutableState.update { it.copy(failed = true) }
            }
        }
    }

    /** Puts card [index] up as it is first seen. */
    private fun show(index: Int) {
        val lesson = state.value.lesson ?: return
        if (index !in 0..lesson.cards.size) return
        stop()
        val code =
            lesson.cards
                .getOrNull(index)
                ?.tryIt
                ?.code
                .orEmpty()
        mutableState.update { LessonUiState(lesson, card = index, code = TextFieldValue(code)) }
    }

    private fun edit(value: TextFieldValue) {
        val changed = value.text != state.value.code.text
        // A result belongs to the code that produced it.
        if (changed) stop()
        mutableState.update { it.copy(code = value, result = if (changed) null else it.result) }
    }

    private fun stop() {
        job?.cancel()
        mutableState.update { it.copy(running = false) }
    }

    private fun run() {
        if (state.value.running) return
        val source = state.value.code.text
        mutableState.update { it.copy(running = true, result = null) }
        job =
            viewModelScope.launch {
                val spoken = Locale.getDefault()
                // Interrupting lets Stop return at once; the run also ends at its own limits.
                val result =
                    runInterruptible(dispatcher) { Hax.run(source, describe = { Messages.format(it, spoken) }) }
                mutableState.update { it.copy(running = false, result = result) }
            }
    }
}
