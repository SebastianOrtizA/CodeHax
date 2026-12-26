package codehax.judge

import codehax.content.Challenge
import codehax.content.TestCase
import codehax.lang.CompileOptions
import codehax.lang.ErrorCode
import codehax.lang.Hax
import codehax.lang.Program
import codehax.lang.RunLimits
import codehax.lang.SourceFile
import codehax.lang.Values
import kotlin.random.Random

/**
 * Judges input/output challenges: calls the challenge's function and compares what it returns (or
 * prints) with the expected value. Each test runs on its own.
 *
 * @param reference the reference solution, which works out the expected values of generated tests
 */
class IoJudge(
    private val challenge: Challenge,
    private val reference: List<SourceFile> = emptyList(),
) {
    private val signature = requireNotNull(challenge.signature) { "an io challenge needs a signature" }

    /** "Run": the visible tests only. */
    fun run(player: List<SourceFile>): Verdict = judge(player, submit = false, seed = 0)

    /** "Submit": visible, hidden and freshly generated tests. */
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
        )
    }

    private class Case(
        val kind: TestKind,
        val number: Int,
        val args: () -> List<Any?>,
        val expected: () -> Any?,
        val category: String? = null,
    )

    private fun judge(
        player: List<SourceFile>,
        submit: Boolean,
        seed: Long,
    ): Verdict {
        val options = CompileOptions(challenge.bannedBuiltins.toSet())
        val compiled = Hax.compile(player, options)
        if (!compiled.ok) return Verdict(emptyList(), compiled.errors)

        val cases = fixed(TestKind.VISIBLE, challenge.visibleTests).toMutableList()
        if (submit) {
            cases += fixed(TestKind.HIDDEN, challenge.hiddenTests)
            cases += generated(seed)
        }
        val limits = limits(player.size)
        var timedOut = false
        return Verdict(
            cases.map { case ->
                // One timeout is enough: running the rest could keep the player waiting for minutes.
                val result =
                    if (timedOut) {
                        CaseResult(case.kind, case.number, false, 0, case.category, ErrorCode.E_TIMEOUT)
                    } else {
                        runCase(compiled.program, case, limits)
                    }
                timedOut = timedOut || result.errorCode == ErrorCode.E_TIMEOUT
                result
            },
        )
    }

    private fun limits(files: Int): RunLimits {
        val base = RunLimits.forFiles(files)
        return base.copy(
            maxSteps = challenge.limits.steps ?: base.maxSteps,
            timeoutMs = challenge.limits.timeoutMs ?: base.timeoutMs,
        )
    }

    private fun fixed(
        kind: TestKind,
        tests: List<TestCase>,
    ): List<Case> =
        tests.mapIndexed { i, test ->
            Case(kind, i + 1, { test.args.map(::toHax) }, { toHax(test.expected) }, test.category)
        }

    /** Random arguments, with the reference solution's answer as the expected value. */
    private fun generated(seed: Long): List<Case> {
        val generator = challenge.generator ?: return emptyList()
        check(reference.isNotEmpty()) { "generated tests need a reference solution" }
        val compiled = Hax.compile(reference)
        check(compiled.ok) { "the reference solution does not compile: ${compiled.errors}" }
        val random = TestGenerator(Random(seed))
        return (1..generator.count).map { number ->
            val argumentSeed = generator.args.map { random.value(it) }

            // Programs can change the lists they are given, so each run gets its own copy.
            fun args() = argumentSeed.map(::copy)
            val answer = Hax.execute(compiled.program, signature.name, args(), limits(reference.size))
            check(answer.ok) { "the reference solution fails on ${Values.show(args())}: ${answer.error}" }
            val expected: Any? = if (challenge.check == "stdout") answer.output else answer.value
            Case(TestKind.GENERATED, number, ::args, { expected })
        }
    }

    private fun copy(value: Any?): Any? = if (value is List<*>) value.mapTo(ArrayList<Any?>(), ::copy) else value

    private fun runCase(
        program: Program,
        case: Case,
        limits: RunLimits,
    ): CaseResult {
        val args = case.args()
        val shownArgs = args.joinToString(", ") { Values.show(it, quoted = true) }
        val result = Hax.execute(program, signature.name, args, limits)
        val expected = case.expected()
        val printed = challenge.check == "stdout"
        val passed =
            result.ok &&
                if (printed) {
                    normalizeOutput(result.output) == normalizeOutput(expected as String)
                } else {
                    matches(result.value, expected, challenge.compare)
                }
        val details =
            if (case.kind != TestKind.VISIBLE) {
                null
            } else {
                Details(
                    args = shownArgs,
                    expected = Values.show(expected, quoted = !printed),
                    actual =
                        when {
                            !result.ok -> null
                            printed -> result.output
                            else -> Values.show(result.value, quoted = true)
                        },
                    output = result.output,
                    error = result.error,
                )
            }
        return CaseResult(case.kind, case.number, passed, result.steps, case.category, result.error?.code, details)
    }
}
