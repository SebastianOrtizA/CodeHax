package codehax.judge

import codehax.content.ChallengeLoader
import codehax.lang.SourceFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TraceTest {
    private fun challenge(
        type: String,
        rest: String,
    ) = ChallengeLoader.parse(
        """
        {"id": "t", "act": 1, "chapter": "c", "order": 1, "version": 1, "type": "$type",
         "title": {"en": "t", "es": "t"}, "description": {"en": "d", "es": "d"}, "hints": [], $rest}
        """,
    )

    private fun code(source: String) = listOf(SourceFile("main.hax", source))

    private val io =
        challenge(
            "io",
            """"signature": {"name": "twice", "params": ["n"]},
               "visibleTests": [{"args": [1], "expected": 2}, {"args": [4], "expected": 8}],
               "hiddenTests": [{"args": [9], "expected": 18, "category": {"en": "nine", "es": "nueve"}}]""",
        )

    private val api =
        challenge(
            "api",
            """"visibleTests": [{"script": "let x = one()\nexpect(x).toBe(2)"}], "hiddenTests": []""",
        )

    @Test
    fun anIoExampleIsRecordedWithItsResult() {
        val traced = assertNotNull(IoJudge(io).trace(code("func twice(n)\n  return n\nend"), 2))

        assertEquals("4", traced.result.details?.args)
        assertEquals("4", traced.result.details?.actual)
        assertEquals(
            "4",
            traced.trace.steps
                .first()
                .variables
                .single()
                .value,
        )
    }

    @Test
    fun onlyVisibleExamplesCanBeStepped() {
        assertNull(IoJudge(io).trace(code("func twice(n)\n  return n\nend"), 3))
    }

    @Test
    fun codeThatDoesNotCompileIsNotRecorded() {
        assertNull(IoJudge(io).trace(code("func twice(n)"), 1))
    }

    @Test
    fun anApiExampleStepsThroughItsScriptAsWritten() {
        val traced = assertNotNull(Judge.of(api).trace(code("func one()\n  return 1\nend"), 1))

        assertEquals("let x = one()\nexpect(x).toBe(2)", traced.script?.source)
        val end = traced.trace.steps.last()
        assertEquals(Judge.SCRIPT_FILE, end.file)
        assertEquals(2, end.line)
        assertEquals(
            2,
            traced.trace.error
                ?.span
                ?.line,
        )
        assertTrue(traced.trace.steps.any { it.file == "main.hax" && it.line == 2 })
        assertEquals(
            1,
            traced.trace.steps
                .first()
                .line,
        )
    }
}
