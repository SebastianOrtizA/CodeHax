package codehax.lang

import java.util.concurrent.atomic.AtomicBoolean

/** One file of a program. */
data class SourceFile(val name: String, val source: String)

data class CompileOptions(
    /** Built-ins the challenge forbids (so the player has to build the behaviour themselves). */
    val bannedBuiltins: Set<String> = emptySet(),
    /** What `import` can bring in: the source of each tool by its name. */
    val tools: Map<String, String> = emptyMap(),
    /** Files the game adds to the program, which may use what modules declare without importing them. */
    val hostFiles: Set<String> = emptySet(),
)

data class CompileResult(val program: Program, val errors: List<HaxError>) {
    val ok: Boolean get() = errors.isEmpty()
}

/** @property value what the called function returned (only when an entry function was requested) */
data class RunResult(
    val output: String,
    val steps: Long,
    val error: HaxError?,
    val value: Any? = null,
) {
    val ok: Boolean get() = error == null
}

/** How one `test` block went. [error] is null when it passed. */
data class TestResult(
    val name: String,
    val output: String,
    val steps: Long,
    val error: HaxError?,
) {
    val passed: Boolean get() = error == null
}

/** @property error why no test could run at all (the program does not compile) */
data class TestReport(
    val tests: List<TestResult>,
    val error: HaxError? = null,
) {
    /** False when there is nothing to run, so an empty test suite never counts as a success. */
    val passed: Boolean get() = error == null && tests.isNotEmpty() && tests.all { it.passed }
}

/** Entry points of the Hax language: compile source text, run it inside the sandbox. */
object Hax {
    /** Bump when docs/language/hax-spec.md changes incompatibly. */
    const val SPEC_VERSION = 1

    /** Spans inside a tool give this as their file, followed by the tool's name. */
    const val TOOL_FILE = "tool:"

    /** The names the language provides, which a tool cannot take. */
    val builtinNames: Set<String> get() = Builtins.names

    /** Parses and statically checks [source]. Never throws. */
    fun compile(
        source: String,
        options: CompileOptions = CompileOptions(),
    ): CompileResult = compile(listOf(SourceFile("", source)), options)

    /**
     * Compiles a program made of several files, listed in order. Each file is parsed on its own,
     * so a block cannot be left open across files; together they form one program with one set of
     * top-level names. Top-level code runs file by file, so it sees the variables of earlier files;
     * functions, classes and interfaces are visible everywhere. File names must be unique, because
     * errors are located by [Span.file]. Never throws.
     */
    fun compile(
        files: List<SourceFile>,
        options: CompileOptions = CompileOptions(),
    ): CompileResult =
        try {
            val parsed = files.map { Parser.parse(it.source, it.name) }
            val modules = Modules(files.map { it.name }.zip(parsed), options.hostFiles)
            val tools = Tools(options, modules.names)
            // An `import` names a module of the program or, failing that, one of the player's tools.
            parsed.flatMap { it.imports }.filter { it.name !in modules.names }.forEach(tools::add)
            // Tools go first, so a name the player also uses is reported in the player's code.
            val program = Program(tools.body + parsed.flatMap { it.program.body })
            val errors =
                parsed.flatMap { it.errors }.ifEmpty {
                    (modules.errors + tools.errors).ifEmpty { check(program, options, modules) }
                }
            // The checks order errors by line; the sort is stable, so this groups them by file.
            val order = files.map { it.name }
            CompileResult(program, errors.sortedBy { order.indexOf(it.span.file) })
        } catch (e: StackOverflowError) {
            CompileResult(Program(emptyList()), listOf(HaxError(ErrorCode.E_NESTING_TOO_DEEP, Span(1, 1))))
        }

    /** Gathers the tools a program imports, each one once. */
    private class Tools(
        private val options: CompileOptions,
        private val modules: Set<String>,
    ) {
        val body = mutableListOf<Stmt>()
        val errors = mutableListOf<HaxError>()
        private val added = mutableSetOf<String>()

        fun add(import: Import) {
            if (!added.add(import.name)) return
            val source = options.tools[import.name]
            if (source == null) {
                errors += unknown(import)
                return
            }
            val tool = Parser.parse(source, TOOL_FILE + import.name).program
            val banned =
                Resolver(tool, options.bannedBuiltins)
                    .resolve()
                    .firstOrNull { it.code == ErrorCode.E_BUILTIN_BANNED }
            if (banned != null) {
                val details = mapOf("name" to import.name, "builtin" to banned.args.getValue("name"))
                errors += HaxError(ErrorCode.E_TOOL_BANNED, import.span, details)
            }
            body += tool.body
        }

        private fun unknown(import: Import): HaxError {
            val close = closest(import.name, options.tools.keys + modules)
            val details = mutableMapOf("name" to import.name)
            when {
                close != null -> details["suggestion"] = close
                modules.isNotEmpty() -> details["reason"] = "module"
                else -> details["reason"] = "plain"
            }
            return HaxError(ErrorCode.E_UNKNOWN_TOOL, import.span, details)
        }
    }

    /** Names are checked first; types only once every name is known to make sense. */
    private fun check(
        program: Program,
        options: CompileOptions,
        modules: Modules,
    ): List<HaxError> =
        Resolver(program, options.bannedBuiltins, modules::problem)
            .resolve()
            .ifEmpty { TypeChecker(program, modules::problem).check() }

    /** Compiles and runs [source]. Compile errors are reported as the [RunResult.error] (the first one). */
    fun run(
        source: String,
        limits: RunLimits = RunLimits(),
        options: CompileOptions = CompileOptions(),
        describe: (HaxError) -> String = { it.code.name },
    ): RunResult = run(listOf(SourceFile("", source)), limits, options, describe)

    /** Compiles and runs a program made of several files, see [compile]. */
    fun run(
        files: List<SourceFile>,
        limits: RunLimits = RunLimits.forFiles(files.size),
        options: CompileOptions = CompileOptions(),
        describe: (HaxError) -> String = { it.code.name },
    ): RunResult {
        val compiled = compile(files, options)
        compiled.errors.firstOrNull()?.let { return RunResult("", 0, it) }
        return execute(compiled.program, limits = limits, describe = describe)
    }

    /**
     * Runs an already compiled program on a dedicated thread with a large stack, enforcing
     * [limits]. If [entry] is set, that function is called with [args] after the top-level code
     * has run, and its result is returned as [RunResult.value]. Never throws.
     */
    fun execute(
        program: Program,
        entry: String? = null,
        args: List<Any?> = emptyList(),
        limits: RunLimits = RunLimits(),
        /** Text for `e.message` when a program catches a language error; pass the player's-language formatter. */
        describe: (HaxError) -> String = { it.code.name },
    ): RunResult = sandboxed(program, limits, describe) { it.execute(entry, args) }

    /**
     * Runs a compiled program as [execute] does, or one of its `test` blocks, and records up to
     * [maxSteps] moments of it to be stepped through. Never throws.
     */
    fun trace(
        program: Program,
        entry: String? = null,
        args: List<Any?> = emptyList(),
        test: TestBlock? = null,
        limits: RunLimits = RunLimits(),
        describe: (HaxError) -> String = { it.code.name },
        maxSteps: Int = TRACE_STEPS,
    ): Trace {
        val tracer = Tracer(maxSteps)
        val result = sandboxed(program, limits, describe, tracer) { it.execute(entry, args, test) }
        return tracer.finish(result.output, result.error)
    }

    const val TRACE_STEPS = 2000

    /**
     * Runs every `test` block of an already compiled program, in source order. Each test gets a
     * fresh interpreter that runs the top-level code first, so tests cannot affect each other,
     * and has the full [limits] to itself. Never throws.
     */
    fun runTests(
        program: Program,
        limits: RunLimits = RunLimits(),
        describe: (HaxError) -> String = { it.code.name },
    ): TestReport =
        TestReport(
            program.body.filterIsInstance<TestBlock>().map { test ->
                val result = sandboxed(program, limits, describe) { it.execute(test = test) }
                TestResult(test.name, result.output, result.steps, result.error)
            },
        )

    /** Compiles [source] and runs its `test` blocks. */
    fun test(
        source: String,
        limits: RunLimits = RunLimits(),
        options: CompileOptions = CompileOptions(),
        describe: (HaxError) -> String = { it.code.name },
    ): TestReport = test(listOf(SourceFile("", source)), limits, options, describe)

    /** Compiles a program made of several files and runs its `test` blocks. */
    fun test(
        files: List<SourceFile>,
        limits: RunLimits = RunLimits.forFiles(files.size),
        options: CompileOptions = CompileOptions(),
        describe: (HaxError) -> String = { it.code.name },
    ): TestReport {
        val compiled = compile(files, options)
        compiled.errors.firstOrNull()?.let { return TestReport(emptyList(), it) }
        return runTests(compiled.program, limits, describe)
    }

    private fun sandboxed(
        program: Program,
        limits: RunLimits,
        describe: (HaxError) -> String,
        tracer: Tracer? = null,
        body: (Interpreter) -> Any?,
    ): RunResult {
        // Tasks run on threads of their own, so being out of time is told to all of them here.
        val stop = AtomicBoolean()
        val interpreter =
            Interpreter(program, limits, { stop.get() }, describe).also { it.tracer = tracer }
        var outcome: RunResult? = null
        val worker =
            Thread(null, {
                outcome =
                    try {
                        val value = body(interpreter)
                        RunResult(interpreter.output, interpreter.steps, null, value)
                    } catch (e: HaxException) {
                        RunResult(interpreter.output, interpreter.steps, e.error)
                    } catch (e: StackOverflowError) {
                        failure(interpreter, ErrorCode.E_RECURSION_DEPTH)
                    } catch (e: OutOfMemoryError) {
                        failure(interpreter, ErrorCode.E_MEMORY_LIMIT, "what" to "list")
                    } catch (e: Exception) {
                        failure(interpreter, ErrorCode.E_INTERNAL, "detail" to (e::class.simpleName ?: "Exception"))
                    }
            }, "hax-run", limits.stackBytes)
        worker.isDaemon = true
        worker.start()
        worker.join(limits.timeoutMs + GRACE_MS)
        if (worker.isAlive) {
            stop.set(true)
            worker.interrupt()
            worker.join(GRACE_MS)
        }
        return outcome ?: failure(interpreter, ErrorCode.E_TIMEOUT)
    }

    private const val GRACE_MS = 500L

    private fun failure(
        interpreter: Interpreter,
        code: ErrorCode,
        vararg details: Pair<String, String>,
    ) = RunResult(interpreter.output, interpreter.steps, HaxError(code, Span(1, 1), details.toMap()))
}
