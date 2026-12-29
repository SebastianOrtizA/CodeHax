package codehax.challenge

import codehax.judge.CaseResult
import codehax.lang.SourceFile
import codehax.lang.Trace
import codehax.lang.TraceNote
import codehax.lang.TraceStep
import codehax.lang.TraceVariable

/** A stop mark on a line. */
data class Mark(
    val file: String,
    val line: Int,
)

/**
 * A recorded run being stepped through.
 *
 * @property result how the example came out; null for a program of the sandbox
 * @property files everything the steps can be in, as it ran
 * @property examples the call each visible example makes, or null where it has only a number
 * @property at the step being looked at
 */
data class StepState(
    val trace: Trace,
    val files: List<SourceFile>,
    val result: CaseResult? = null,
    val examples: List<String?> = emptyList(),
    /** The example is judged by what it prints, not by what it returns. */
    val checksOutput: Boolean = false,
    val example: Int = 0,
    val at: Int = 0,
    val marks: Set<Mark> = emptySet(),
    /** The output is showing, not the variables. */
    val output: Boolean = false,
    val playing: Boolean = false,
) {
    val step: TraceStep get() = trace.steps[at]
    val last: Int get() = trace.steps.lastIndex
    val atEnd: Boolean get() = at == last

    /** The next step goes into a call, which can be skipped. */
    val canSkip: Boolean get() = !atEnd && trace.steps[at + 1].calls.size > step.calls.size

    /** What this call looked like the last time it was seen, to tell what has changed since. */
    val before: TraceStep?
        get() = (at - 1 downTo 0).map { trace.steps[it] }.firstOrNull { it.calls == step.calls }

    /** Something has been printed since the step before. */
    val printed: Boolean get() = at > 0 && step.outputLength > trace.steps[at - 1].outputLength

    val shownOutput: String get() = trace.output.take(step.outputLength)

    /** Variables that are new or different since [before]; nothing when there is nothing to compare. */
    val changed: List<TraceVariable>
        get() {
            val old = before ?: return emptyList()
            val had = (old.variables + old.outer).associate { it.name to it.value }
            return (step.variables + step.outer).filter { had[it.name] != it.value }
        }
}

sealed interface StepEvent {
    data object Next : StepEvent

    data object Back : StepEvent

    /** Past the call that is about to be made. */
    data object Skip : StepEvent

    data object ToMark : StepEvent

    data object Restart : StepEvent

    data object Play : StepEvent

    /** One step of playing by itself. */
    data object Tick : StepEvent

    data class GoTo(val at: Int) : StepEvent

    data class ToggleMark(val mark: Mark) : StepEvent

    data class ShowOutput(val shown: Boolean) : StepEvent

    /** Another visible example, counted from 0. The view model records it. */
    data class Example(val index: Int) : StepEvent

    data object Close : StepEvent
}

private fun StepState.go(to: Int) = copy(at = to.coerceIn(0, last), playing = false)

private fun StepState.marked(index: Int) = trace.steps[index].let { Mark(it.file, it.line) in marks }

/** The state after [event]; [StepEvent.Example] and [StepEvent.Close] are the view model's to handle. */
fun StepState.on(event: StepEvent): StepState =
    when (event) {
        StepEvent.Next -> go(at + 1)
        StepEvent.Back -> go(at - 1)
        StepEvent.Skip -> go((at + 1..last).firstOrNull { trace.steps[it].calls.size <= step.calls.size } ?: last)
        StepEvent.ToMark -> go((at + 1..last).firstOrNull { marked(it) } ?: last)
        StepEvent.Restart -> go(0)
        StepEvent.Play -> copy(playing = !playing, at = if (!playing && atEnd) 0 else at)
        StepEvent.Tick -> {
            val next = (at + 1).coerceAtMost(last)
            copy(at = next, playing = playing && next < last && !marked(next))
        }
        is StepEvent.GoTo -> go(event.at)
        is StepEvent.ToggleMark ->
            copy(marks = if (event.mark in marks) marks - event.mark else marks + event.mark)
        is StepEvent.ShowOutput -> copy(output = event.shown)
        is StepEvent.Example, StepEvent.Close -> this
    }

/** One thing to say about what has just happened. */
sealed interface Happening {
    data class Note(val note: TraceNote) : Happening

    data class Now(val variable: TraceVariable) : Happening

    data object Printed : Happening
}

private const val MOST_CHANGES = 2

/** What the step before this one did. */
fun StepState.happened(): List<Happening> {
    val notes = step.notes
    // The turn of a loop speaks for itself once its variable is named, and a call for its parameters.
    val called = notes.any { it is TraceNote.Called }
    val told = notes.filterNot { it == TraceNote.LoopTurn && changed.isNotEmpty() }.takeLast(MOST_CHANGES)
    return told.map(Happening::Note) +
        (if (called) emptyList() else changed.take(MOST_CHANGES).map(Happening::Now)) +
        listOfNotNull(Happening.Printed.takeIf { printed })
}
