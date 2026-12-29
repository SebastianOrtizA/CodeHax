package codehax.judge

import codehax.content.Challenge
import codehax.content.Localized
import codehax.content.TestCase
import codehax.lang.Hax
import codehax.lang.HaxError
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
    challenge: Challenge,
    private val reference: List<SourceFile> = emptyList(),
) : Judge(challenge) {
    private val signature = requireNotNull(challenge.signature) { "an io challenge needs a signature" }

    private class Case(
        val kind: TestKind,
        val number: Int,
        val args: () -> List<Any?>,
        val expected: () -> Any?,
        val category: Localized? = null,
    )

    override fun tests(
        player: List<SourceFile>,
        program: Program,
        submit: Boolean,
        seed: Long,
    ): List<Test> {
        val cases = fixed(TestKind.VISIBLE, challenge.visibleTests).toMutableList()
        if (submit) {
            cases += fixed(TestKind.HIDDEN, challenge.hiddenTests)
            cases += generated(seed)
        }
        val limits = limits(player.size)
        return cases.map { case ->
            Test(case.kind, case.number, case.category) { runCase(program, case, limits) }
        }
    }

    override fun traceVisible(
        player: List<SourceFile>,
        program: Program,
        number: Int,
        describe: (HaxError) -> String,
    ): Traced? {
        val case = fixed(TestKind.VISIBLE, challenge.visibleTests).getOrNull(number - 1) ?: return null
        val limits = limits(player.size)
        val trace = Hax.trace(program, signature.name, case.args(), limits = limits, describe = describe)
        return Traced(runCase(program, case, limits), trace)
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
