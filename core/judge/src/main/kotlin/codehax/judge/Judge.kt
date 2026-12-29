package codehax.judge

import codehax.analysis.Metrics
import codehax.analysis.RuleEngine
import codehax.content.Challenge
import codehax.content.Localized
import codehax.lang.CompileOptions
import codehax.lang.ErrorCode
import codehax.lang.Hax
import codehax.lang.HaxError
import codehax.lang.Program
import codehax.lang.RunLimits
import codehax.lang.SourceFile
import codehax.lang.Trace
import kotlin.random.Random

/** One of the player's tools, as a challenge sees it: its [source], and the pieces importing it costs. */
data class ToolUse(
    val name: String,
    val source: String,
    val price: Int,
)

/**
 * A visible test run again and recorded, to be stepped through.
 *
 * @property script an api test's own code, as the author wrote it
 */
data class Traced(
    val result: CaseResult,
    val trace: Trace,
    val script: SourceFile? = null,
)

/** Compiles the player's program, runs a challenge's tests against it and scores the result. */
abstract class Judge(protected val challenge: Challenge) {
    init {
        val unknown = challenge.rules.map { it.rule }.filterNot { it in RuleEngine.names }
        require(unknown.isEmpty()) { "unknown rules: $unknown" }
        val incomplete = challenge.rules.filterNot { it.params.keys.containsAll(RuleEngine.parameters(it.rule)) }
        require(incomplete.isEmpty()) { "rules without their parameters: ${incomplete.map { it.rule }}" }
    }

    /** What the player's program can `import`. */
    private var tools: List<ToolUse> = emptyList()

    /** One test that is ready to run. */
    protected class Test(
        val kind: TestKind,
        val number: Int,
        val category: Localized?,
        val run: () -> CaseResult,
    )

    /** "Run": the visible tests only. */
    fun run(player: List<SourceFile>): Verdict = judge(player, submit = false, seed = 0)

    /** "Submit": every test, including hidden and freshly generated ones. */
    fun submit(
        player: List<SourceFile>,
        seed: Long = Random.nextLong(),
    ): Verdict = judge(player, submit = true, seed = seed)

    /**
     * The visible test [number], counted from 1, recorded step by step. Only visible tests can be:
     * the others' data must not be seen.
     *
     * @param describe turns a language error into the text `catch` sees
     * @return null if the program does not compile, or this kind of challenge cannot be stepped through
     */
    fun trace(
        player: List<SourceFile>,
        number: Int,
        describe: (HaxError) -> String = { it.code.name },
    ): Traced? {
        val compiled = Hax.compile(sources(player), options())
        if (compiled.errors.isNotEmpty() || reject(compiled.program).isNotEmpty()) return null
        return traceVisible(player, compiled.program, number, describe)
    }

    protected open fun traceVisible(
        player: List<SourceFile>,
        program: Program,
        number: Int,
        describe: (HaxError) -> String,
    ): Traced? = null

    /** The stars a submission earns. */
    fun stars(
        verdict: Verdict,
        hintsUsed: Int,
    ): Stars {
        val solved = verdict.passed && verdict.cases.any { it.kind != TestKind.VISIBLE }
        // Generated inputs differ from submit to submit, so they do not count towards efficiency.
        val steps = verdict.cases.filter { it.kind != TestKind.GENERATED }.maxOfOrNull { it.steps } ?: 0
        val maxSteps = challenge.stars.efficiency?.maxSteps
        val maxTokens = challenge.stars.quality?.maxTokens
        return Stars(
            solved = solved,
            efficient =
                solved &&
                    (maxSteps == null || steps <= maxSteps) &&
                    (maxTokens == null || verdict.tokens <= maxTokens),
            unaided = solved && hintsUsed == 0,
            steps = steps,
            tokens = verdict.tokens,
        )
    }

    /** The files that make up the program: the player's, and any the challenge adds to them. */
    protected open fun sources(player: List<SourceFile>): List<SourceFile> = player

    /** Problems a challenge type finds in a program that compiles; any of them stops the run. */
    protected open fun reject(program: Program): List<HaxError> = emptyList()

    /**
     * The tests to run against a player program that compiled.
     *
     * @param program [player] compiled
     */
    protected abstract fun tests(
        player: List<SourceFile>,
        program: Program,
        submit: Boolean,
        seed: Long,
    ): List<Test>

    protected fun limits(files: Int): RunLimits {
        val base = RunLimits.forFiles(files)
        return base.copy(
            maxSteps = challenge.limits.steps ?: base.maxSteps,
            timeoutMs = challenge.limits.timeoutMs ?: base.timeoutMs,
        )
    }

    protected fun options() = CompileOptions(challenge.bannedBuiltins.toSet(), tools.associate { it.name to it.source })

    private fun judge(
        player: List<SourceFile>,
        submit: Boolean,
        seed: Long,
    ): Verdict {
        val compiled = Hax.compile(sources(player), options())
        val errors = compiled.errors.ifEmpty { reject(compiled.program) }
        if (errors.isNotEmpty()) return Verdict(emptyList(), errors)

        val rules =
            challenge.rules.map {
                RuleResult(
                    it.message,
                    RuleEngine.check(compiled.program, it.rule, it.params).map { v -> v.args },
                    it.params.mapValues { (_, value) -> "$value" },
                )
            }
        var timedOut = false
        val cases =
            tests(player, compiled.program, submit, seed).map { test ->
                // One timeout is enough: running the rest could keep the player waiting for minutes.
                val result =
                    if (timedOut) {
                        CaseResult(test.kind, test.number, false, 0, test.category, ErrorCode.E_TIMEOUT)
                    } else {
                        test.run()
                    }
                timedOut = timedOut || result.errorCode == ErrorCode.E_TIMEOUT
                result
            }
        val size = Metrics.size(player, tools.associate { it.name to it.price })
        return Verdict(cases, rules = rules, tokens = size)
    }

    companion object {
        /** The file an api test's script is reported in. */
        const val SCRIPT_FILE = "<test>"

        /**
         * The judge for [challenge]'s type.
         *
         * @param reference the reference solution, needed for generated tests and by tdd challenges
         * @param mutants tdd only, in the order of [Challenge.mutants]
         * @param tools what the player can import; a tdd challenge takes none
         */
        fun of(
            challenge: Challenge,
            reference: List<SourceFile> = emptyList(),
            mutants: List<SourceFile> = emptyList(),
            tools: List<ToolUse> = emptyList(),
        ): Judge =
            when (challenge.type) {
                "io" -> IoJudge(challenge, reference)
                // A refactor is judged like an api challenge; its rules and par are what set it apart.
                "api", "refactor" -> ApiJudge(challenge)
                "tdd" -> TddJudge(challenge, reference, mutants)
                else -> throw IllegalArgumentException("challenges of type `${challenge.type}` cannot be judged yet")
            }.also { if (challenge.type != "tdd") it.tools = tools }
    }
}
