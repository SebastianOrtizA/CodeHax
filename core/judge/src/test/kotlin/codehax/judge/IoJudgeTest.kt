package codehax.judge

import codehax.content.ChallengeLoader
import codehax.lang.ErrorCode
import codehax.lang.SourceFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IoJudgeTest {
    private fun challenge(
        extra: String = "",
        visible: String = """{"args": [[3, 1, 2]], "expected": [1, 2, 3]}""",
        hidden: String = """{"args": [[5, 4]], "expected": [4, 5], "category": {"en": "pair", "es": "par"}}""",
    ) = ChallengeLoader.parse(
        """
        {"id": "t", "act": 1, "chapter": "c", "order": 1, "version": 1, "type": "io",
         "title": {"en": "t", "es": "t"}, "description": {"en": "d", "es": "d"}, "hints": [],
         "signature": {"name": "solve", "params": ["xs"]},
         "visibleTests": [$visible], "hiddenTests": [$hidden] $extra}
        """,
    )

    private fun code(source: String) = listOf(SourceFile("main.hax", source))

    private val good = code("func solve(xs) return sort(xs) end")

    @Test
    fun runUsesOnlyVisibleTestsAndSubmitUsesAll() {
        val judge = IoJudge(challenge())
        assertEquals(listOf(TestKind.VISIBLE), judge.run(good).cases.map { it.kind })
        assertEquals(listOf(TestKind.VISIBLE, TestKind.HIDDEN), judge.submit(good).cases.map { it.kind })
        assertTrue(judge.submit(good).passed)
    }

    @Test
    fun aWrongAnswerShowsDetailsOnlyForVisibleTests() {
        val verdict = IoJudge(challenge()).submit(code("func solve(xs) return xs end"))
        val (visible, hidden) = verdict.cases
        assertEquals("[1, 2, 3]", visible.details?.expected)
        assertEquals("[3, 1, 2]", visible.details?.actual)
        assertEquals("[[3, 1, 2]]", "[${visible.details?.args}]")
        assertNull(hidden.details)
        assertEquals("pair", hidden.category?.en)
        assertFalse(verdict.passed)
    }

    @Test
    fun hiddenDataCannotLeakThroughErrorMessages() {
        val verdict = IoJudge(challenge()).submit(code("func solve(xs) throw Error(str(xs)) end"))
        val hidden = verdict.cases[1]
        assertEquals(ErrorCode.E_UNCAUGHT, hidden.errorCode)
        assertNull(hidden.details)
        assertFalse("5" in hidden.toString())
    }

    @Test
    fun aProgramThatDoesNotCompileRunsNothing() {
        val verdict = IoJudge(challenge(""", "bannedBuiltins": ["sort"]""")).submit(good)
        assertEquals(ErrorCode.E_BUILTIN_BANNED, verdict.compileErrors.single().code)
        assertTrue(verdict.cases.isEmpty())
    }

    @Test
    fun aMissingFunctionAndAnEndlessLoopFail() {
        val judge = IoJudge(challenge())
        assertEquals(
            ErrorCode.E_ENTRY_NOT_FOUND,
            judge
                .run(code("print(1)"))
                .cases
                .single()
                .errorCode,
        )
        val endless = judge.run(code("func solve(xs) while true do end end"))
        assertEquals(ErrorCode.E_STEP_LIMIT, endless.cases.single().errorCode)
    }

    @Test
    fun generatedTestsCatchHardcodedAnswers() {
        val judge =
            IoJudge(
                challenge(
                    """, "generator": {"count": 4, "args": [{"type": "list", "len": [3, 6],
                       "of": {"type": "int", "range": [0, 99]}}]}""",
                ),
                good,
            )
        val hardcoded = code("func solve(xs)\n  if len(xs) == 2 then return [4, 5] end\n  return [1, 2, 3]\nend")
        val verdict = judge.submit(hardcoded, seed = 1)
        assertTrue(verdict.cases.filter { it.kind != TestKind.GENERATED }.all { it.passed })
        assertFalse(verdict.passed)
        // A solution that changes its argument in place still gets fair expected values.
        assertTrue(judge.submit(code("func solve(xs)\n  let s = sort(xs)\n  push(xs, 0)\n  return s\nend")).passed)
    }

    @Test
    fun floatAndUnorderedComparison() {
        val float =
            challenge(
                """, "compare": {"mode": "float", "floatTolerance": 0.01}""",
                visible = """{"args": [[1]], "expected": [0.333]}""",
            )
        assertTrue(IoJudge(float).run(code("func solve(xs) return [1 / 3] end")).passed)
        val unordered = challenge(""", "compare": {"unordered": true}""")
        assertTrue(IoJudge(unordered).run(code("func solve(xs) return [2, 3, 1] end")).passed)
        assertFalse(IoJudge(unordered).run(code("func solve(xs) return [2, 2, 1] end")).passed)
    }

    @Test
    fun printedOutputCanBeChecked() {
        val printing =
            challenge(""", "check": "stdout"""", visible = """{"args": [[1, 2]], "expected": "1\n2\n"}""")
        assertTrue(IoJudge(printing).run(code("func solve(xs)\n  for x in xs do print(x) end\nend")).passed)
        assertFalse(IoJudge(printing).run(code("func solve(xs) print(xs) end")).passed)
    }

    @Test
    fun stars() {
        val judge = IoJudge(challenge(""", "stars": {"efficiency": {"maxSteps": 20}}"""))
        assertEquals(3, judge.stars(judge.submit(good), hintsUsed = 0).count)
        assertEquals(2, judge.stars(judge.submit(good), hintsUsed = 1).count)
        val slow =
            code(
                "func solve(xs)\n  repeat 50 times end\n  repeat 50 times\n    let a = 1\n  end\n  return sort(xs)\nend",
            )
        assertFalse(judge.stars(judge.submit(slow), hintsUsed = 0).efficient)
        assertEquals(0, judge.stars(judge.submit(code("func solve(xs) return 0 end")), hintsUsed = 0).count)
        // Passing the visible tests with "Run" earns nothing.
        assertEquals(0, judge.stars(judge.run(good), hintsUsed = 0).count)
    }
}
