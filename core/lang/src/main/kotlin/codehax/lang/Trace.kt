package codehax.lang

/** A variable as it stood at one moment, with its value already turned into text. */
data class TraceVariable(
    val name: String,
    val value: String,
)

/** What the statement that just ran did, beyond changing variables. */
sealed interface TraceNote {
    /** @property call the function and its arguments, such as `sum_to(3)` */
    data class Called(val call: String) : TraceNote

    data class Returned(
        val call: String,
        val value: String,
    ) : TraceNote

    /** The condition of an `if` or a `while`. */
    data class Condition(val holds: Boolean) : TraceNote

    data object LoopTurn : TraceNote

    data object LoopDone : TraceNote

    data object Caught : TraceNote
}

/**
 * One moment of a run: the line about to run and everything that can be seen then.
 *
 * @property calls the functions running, outermost first. The first is the top level, named "".
 * @property variables those of the innermost call
 * @property outer the top-level variables, when inside a function
 * @property outputLength how much of [Trace.output] had been printed
 * @property notes what happened since the step before
 */
data class TraceStep(
    val file: String,
    val line: Int,
    val calls: List<String>,
    val variables: List<TraceVariable>,
    val outer: List<TraceVariable> = emptyList(),
    val outputLength: Int = 0,
    val notes: List<TraceNote> = emptyList(),
)

/**
 * A run, recorded to be stepped through. The last step is how it ended: on the line of [error],
 * or on the last line that ran.
 *
 * @property cut the run went on longer than was recorded, so steps are missing before the last
 */
data class Trace(
    val steps: List<TraceStep>,
    val output: String,
    val error: HaxError?,
    val cut: Boolean,
)

/** Collects the steps of one run. The interpreter tells it where it is. */
internal class Tracer(
    private val maxSteps: Int,
) {
    class Frame(
        val label: String,
        var env: Environment,
        /** Scopes from here outwards are not this call's own. */
        val boundary: Environment,
    )

    /** The calls of the task that is running. */
    var frames = mutableListOf<Frame>()

    /** A new task starts from the top level. */
    fun fork() {
        frames = mutableListOf(Frame("", requireNotNull(globals), requireNotNull(root)))
    }

    private val steps = mutableListOf<TraceStep>()
    private val notes = mutableListOf<TraceNote>()
    private var globals: Environment? = null
    private var root: Environment? = null

    /** Names declared at the top level: they are not variables. */
    private var declared = emptySet<String>()
    private var last = Span(1, 1)
    private var cut = false
    private var outputLength: () -> Int = { 0 }

    /** How deep the calls are, to return to after an error is caught. */
    val depth: Int get() = frames.size

    fun start(
        globals: Environment,
        root: Environment,
        declared: Set<String>,
        outputLength: () -> Int,
    ) {
        this.globals = globals
        this.root = root
        this.declared = declared
        this.outputLength = outputLength
        frames += Frame("", globals, root)
    }

    fun note(note: TraceNote) {
        // Past the limit there are no more steps to carry them.
        if (!cut) notes += note
    }

    /** The statement at [span] is about to run in [env]. */
    fun at(
        span: Span,
        env: Environment,
    ) {
        last = span
        frames.last().env = env
        if (steps.size >= maxSteps) {
            cut = true
        } else {
            steps += snapshot(span)
        }
    }

    fun enter(
        label: String,
        scope: Environment,
    ) {
        frames += Frame(label, scope, requireNotNull(globals))
        note(TraceNote.Called(label))
    }

    /**
     * The innermost call returned [value] to the statement at [caller]. With no caller, the host
     * made the call: its frame stays, to be what the run ends on.
     */
    fun exit(
        value: Any?,
        caller: Span?,
    ) {
        note(TraceNote.Returned(frames.last().label, brief(value)))
        if (caller == null) return
        frames.removeAt(frames.lastIndex)
        at(caller, frames.last().env)
    }

    /** An error was caught: the calls made inside the `try` are over. */
    fun unwind(to: Int) {
        while (frames.size > to) frames.removeAt(frames.lastIndex)
    }

    fun finish(
        output: String,
        error: HaxError?,
    ): Trace {
        // The sandbox's own failures have no place in the code, so they stay where the run got to.
        val where = error?.span?.takeIf { it != Span(1, 1) } ?: last
        val end = if (frames.isEmpty()) emptyList() else listOf(snapshot(where))
        return Trace(steps + end, output, error, cut)
    }

    private fun snapshot(span: Span): TraceStep {
        val frame = frames.last()
        val step =
            TraceStep(
                file = span.file,
                line = span.line,
                calls = frames.map { it.label },
                variables = variables(frame.env, frame.boundary),
                outer = if (frames.size > 1) variables(requireNotNull(globals), requireNotNull(root)) else emptyList(),
                outputLength = outputLength(),
                notes = notes.toList(),
            )
        notes.clear()
        return step
    }

    private fun variables(
        from: Environment,
        boundary: Environment,
    ): List<TraceVariable> {
        val scopes = generateSequence(from) { it.parent }.takeWhile { it !== boundary && it !== root }.toList()
        val found = LinkedHashMap<String, Any?>()
        // Outermost first, so names come in the order they were made and inner ones win.
        for (scope in scopes.asReversed()) {
            for ((name, value) in scope.variables) {
                if (scope !== globals || name !in declared) found[name] = value
            }
        }
        return found.map { TraceVariable(it.key, brief(it.value)) }
    }

    companion object {
        private const val MAX_ITEMS = 20
        private const val MAX_TEXT = 60
        private const val MAX_DEPTH = 2

        /**
         * A value as the debugger shows it: cut short, so recording stays cheap, and with private
         * fields, since it is the player's own code being looked into.
         */
        fun brief(
            value: Any?,
            depth: Int = 0,
        ): String =
            when (value) {
                is String -> "\"" + if (value.length > MAX_TEXT) value.take(MAX_TEXT) + "…\"" else "$value\""
                is List<*> -> items(value, value.size, "[", "]", depth) { brief(it, depth + 1) }
                is Map<*, *> ->
                    items(value.entries, value.size, "{", "}", depth) {
                        brief(it.key, depth + 1) + ": " + brief(it.value, depth + 1)
                    }
                is HaxObject ->
                    if (value.cls.isError) {
                        "${value.fields["kind"]}(${brief(value.fields["message"], depth + 1)})"
                    } else {
                        items(value.fields.entries, value.fields.size, "${value.cls.name} { ", " }", depth) {
                            "${it.key}: " + brief(it.value, depth + 1)
                        }
                    }
                else -> Values.show(value)
            }

        private fun <T> items(
            all: Iterable<T>,
            size: Int,
            open: String,
            close: String,
            depth: Int,
            show: (T) -> String,
        ): String {
            if (depth > MAX_DEPTH) return "$open…$close"
            val more = if (size > MAX_ITEMS) ", …" else ""
            return all.take(MAX_ITEMS).joinToString(", ", open, more + close, transform = show)
        }
    }
}
