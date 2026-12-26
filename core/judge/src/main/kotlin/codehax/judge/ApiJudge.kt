package codehax.judge

import codehax.content.Challenge
import codehax.content.TestCase
import codehax.lang.ClassDecl
import codehax.lang.ErrorCode
import codehax.lang.FuncDecl
import codehax.lang.Hax
import codehax.lang.HaxError
import codehax.lang.InterfaceDecl
import codehax.lang.Let
import codehax.lang.Program
import codehax.lang.SourceFile
import codehax.lang.Span
import codehax.lang.TestBlock

/** The file name test scripts are compiled under; player files cannot be called this. */
private const val SCRIPT_FILE = "<test>"

/** The built-in the scripts check with. A player's own `expect` would let every test pass. */
private const val EXPECT = "expect"

/**
 * Judges api challenges: each test is a Hax script, written by the challenge author, that uses the
 * player's classes and functions and checks them with `expect`. The script runs as a `test` block
 * of its own, so its variables cannot clash with the player's and no test affects another.
 */
class ApiJudge(challenge: Challenge) : Judge(challenge) {
    override fun reject(program: Program): List<HaxError> =
        program.body.mapNotNull { stmt ->
            val name =
                when (stmt) {
                    is Let -> stmt.name
                    is FuncDecl -> stmt.name
                    is ClassDecl -> stmt.name
                    is InterfaceDecl -> stmt.name
                    else -> null
                }
            if (name == EXPECT) HaxError(ErrorCode.E_ALREADY_DECLARED, stmt.span, mapOf("name" to EXPECT)) else null
        }

    override fun tests(
        player: List<SourceFile>,
        program: Program,
        submit: Boolean,
        seed: Long,
    ): List<Test> {
        fun of(
            kind: TestKind,
            tests: List<TestCase>,
        ) = tests.mapIndexed { i, test ->
            Test(kind, i + 1, test.category) { runScript(player, kind, i + 1, test) }
        }
        val visible = of(TestKind.VISIBLE, challenge.visibleTests)
        return if (submit) visible + of(TestKind.HIDDEN, challenge.hiddenTests) else visible
    }

    private fun runScript(
        player: List<SourceFile>,
        kind: TestKind,
        number: Int,
        test: TestCase,
    ): CaseResult {
        val script = requireNotNull(test.script) { "an api test needs a script" }
        val wrapped = SourceFile(SCRIPT_FILE, "test \"script\"\n$script\nend")
        // Bans apply to the player only, who was already compiled with them: scripts may use any built-in.
        val compiled = Hax.compile(player + wrapped)
        var steps = 0L
        var output = ""
        var error = compiled.errors.firstOrNull()
        if (error == null) {
            // The player's own `test` blocks are not part of the challenge.
            val body = compiled.program.body.filter { it !is TestBlock || it.span.file == SCRIPT_FILE }
            val result = Hax.runTests(Program(body), limits(player.size)).tests.single()
            steps = result.steps
            output = result.output
            error = result.error
        }
        val details =
            if (kind != TestKind.VISIBLE) {
                null
            } else {
                Details(
                    args = script,
                    expected = error?.args?.get("expected").orEmpty(),
                    actual = error?.args?.get("actual"),
                    output = output,
                    error = error?.copy(span = authorSpan(error.span)),
                    scriptLine = error?.span?.takeIf { it.file == SCRIPT_FILE }?.let { authorSpan(it).line },
                )
            }
        return CaseResult(kind, number, error == null, steps, test.category, error?.code, details)
    }

    /** Positions inside a script are reported as the author wrote it, without the line that wraps it. */
    private fun authorSpan(span: Span) = if (span.file == SCRIPT_FILE) span.copy(line = span.line - 1) else span
}
