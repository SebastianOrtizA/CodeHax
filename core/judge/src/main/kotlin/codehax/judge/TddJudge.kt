package codehax.judge

import codehax.content.Challenge
import codehax.lang.ErrorCode
import codehax.lang.FuncDecl
import codehax.lang.Hax
import codehax.lang.HaxError
import codehax.lang.Let
import codehax.lang.Program
import codehax.lang.RunLimits
import codehax.lang.SourceFile
import codehax.lang.Span
import codehax.lang.TestBlock

/**
 * Judges tdd challenges, where the player writes the `test` blocks and the code under test is the
 * challenge's. "Run" runs them against the reference solution, which they must all pass. "Submit" also
 * runs them against each mutant, a copy of the reference with a bug: at least one test must fail there.
 */
class TddJudge(
    challenge: Challenge,
    private val reference: List<SourceFile>,
    private val mutants: List<SourceFile>,
) : Judge(challenge) {
    init {
        require(reference.isNotEmpty()) { "a tdd challenge needs its reference solution" }
        require(mutants.size == challenge.mutants.size) { "a tdd challenge needs the code of every mutant" }
    }

    override fun sources(player: List<SourceFile>) = reference + player

    override fun reject(program: Program): List<HaxError> {
        val mine = reference.map { it.name }.toSet()
        val own = program.body.filterNot { it.span.file in mine }
        // A player's own `expect` would let every test pass.
        val reserved =
            own
                .filter { (it is Let && it.name == EXPECT) || (it is FuncDecl && it.name == EXPECT) }
                .map { HaxError(ErrorCode.E_NAME_RESERVED, it.span, mapOf("name" to EXPECT)) }
        if (reserved.isNotEmpty()) return reserved
        if (own.any { it is TestBlock }) return emptyList()
        return listOf(HaxError(ErrorCode.E_NO_TESTS, Span(1, 1)))
    }

    override fun tests(
        player: List<SourceFile>,
        program: Program,
        submit: Boolean,
        seed: Long,
    ): List<Test> {
        val blocks = program.body.filterIsInstance<TestBlock>()
        val budget = limits(player.size)
        val runs = blocks.map { block -> lazy { run(program, block, budget) } }
        val own =
            blocks.mapIndexed { i, block ->
                Test(TestKind.VISIBLE, i + 1, null) {
                    val result = runs[i].value
                    val error = result.error
                    val details =
                        Details(
                            args = "test \"${block.name}\"",
                            expected = error?.args?.get("expected").orEmpty(),
                            actual = error?.args?.get("actual"),
                            output = result.output,
                            error = error,
                        )
                    CaseResult(TestKind.VISIBLE, i + 1, error == null, result.steps, null, error?.code, details)
                }
            }
        // Tests that are wrong about the correct code say nothing about the buggy ones.
        if (!submit || !runs.all { it.value.passed }) return own
        return own +
            mutants.mapIndexed { i, mutant ->
                val category = challenge.mutants[i].category
                Test(TestKind.MUTANT, i + 1, category) {
                    CaseResult(TestKind.MUTANT, i + 1, catches(player, mutant), 0, category)
                }
            }
    }

    /** Whether any of the player's tests fails on [mutant]. Running into a limit counts: a hang is a bug. */
    private fun catches(
        player: List<SourceFile>,
        mutant: SourceFile,
    ): Boolean {
        val compiled = Hax.compile(listOf(mutant) + player, options())
        // Tests that only compile against the reference lean on something that is not the code's contract.
        if (!compiled.ok) return false
        val program = compiled.program
        return program.body.filterIsInstance<TestBlock>().any { !run(program, it, limits(player.size)).passed }
    }

    /** Runs one `test` block by itself, so a mutant can be given up on at the first failure. */
    private fun run(
        program: Program,
        block: TestBlock,
        limits: RunLimits,
    ) = Hax.runTests(Program(program.body.filter { it !is TestBlock || it === block }), limits).tests.single()
}
