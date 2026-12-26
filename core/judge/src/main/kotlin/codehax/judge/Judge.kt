package codehax.judge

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
import kotlin.random.Random

/** Compiles the player's program, runs a challenge's tests against it and scores the result. */
abstract class Judge(protected val challenge: Challenge) {
    init {
        val unknown = challenge.rules.map { it.rule }.filterNot { it in RuleEngine.names }
        require(unknown.isEmpty()) { "unknown rules: $unknown" }
    }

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

    /** The stars a submission earns. */
    fun stars(
        verdict: Verdict,
        hintsUsed: Int,
    ): Stars {
        val solved = verdict.passed && verdict.cases.any { it.kind != TestKind.VISIBLE }
        // Generated inputs differ from submit to submit, so they do not count towards efficiency.
        val steps = verdict.cases.filter { it.kind != TestKind.GENERATED }.maxOfOrNull { it.steps } ?: 0
        val target = challenge.stars.efficiency?.maxSteps
        return Stars(
            solved = solved,
            efficient = solved && (target == null || steps <= target),
            unaided = solved && hintsUsed == 0,
            steps = steps,
        )
    }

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

    protected fun options() = CompileOptions(challenge.bannedBuiltins.toSet())

    private fun judge(
        player: List<SourceFile>,
        submit: Boolean,
        seed: Long,
    ): Verdict {
        val compiled = Hax.compile(player, options())
        val errors = compiled.errors.ifEmpty { reject(compiled.program) }
        if (errors.isNotEmpty()) return Verdict(emptyList(), errors)

        val rules =
            challenge.rules.map {
                RuleResult(
                    it.message,
                    RuleEngine.check(compiled.program, it.rule).map { v ->
                        v.args
                    },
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
        return Verdict(cases, rules = rules)
    }

    companion object {
        /**
         * The judge for [challenge]'s type.
         *
         * @param reference the reference solution, needed for generated tests
         */
        fun of(
            challenge: Challenge,
            reference: List<SourceFile> = emptyList(),
        ): Judge =
            when (challenge.type) {
                "io" -> IoJudge(challenge, reference)
                "api" -> ApiJudge(challenge)
                else -> throw IllegalArgumentException("challenges of type `${challenge.type}` cannot be judged yet")
            }
    }
}
