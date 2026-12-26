package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TestBlocksTest {
    private fun report(source: String): TestReport {
        val report = Hax.test(source.trimIndent())
        assertEquals(null, report.error, "should compile")
        return report
    }

    /** The reason the single expectation in a test failed, or null when it passed. */
    private fun failure(expectation: String): String? {
        val result = report("test \"t\"\n  $expectation\nend").tests.single()
        return result.error?.let {
            assertEquals(ErrorCode.E_EXPECT_FAILED, it.code)
            it.args["reason"]
        }
    }

    private fun compileError(source: String) =
        Hax
            .compile(source.trimIndent())
            .errors
            .firstOrNull()
            ?.code

    @Test
    fun matchersThatPass() {
        assertEquals(null, failure("expect([1, 2]).toBe([1, 2])"))
        assertEquals(null, failure("expect(3.14159 * 4).toBeNear(12.566)"))
        assertEquals(null, failure("expect(10).toBeNear(12, 3)"))
        assertEquals(null, failure("expect(\"moss\").toContain(\"os\")"))
        assertEquals(null, failure("expect([1, 2]).toContain(2)"))
        assertEquals(null, failure("expect({\"a\": 1}).toContain(\"a\")"))
        assertEquals(null, failure("expect(fn() -> 1 / 0).toThrow()"))
    }

    @Test
    fun matchersThatFail() {
        assertEquals("be", failure("expect(1).toBe(2)"))
        assertEquals("near", failure("expect(1).toBeNear(1.5)"))
        assertEquals("near", failure("expect(\"1\").toBeNear(1)"))
        assertEquals("contain", failure("expect([1]).toContain(2)"))
        assertEquals("not_a_container", failure("expect(1).toContain(1)"))
        assertEquals("throw", failure("expect(fn() -> 1).toThrow()"))
        assertEquals("not_a_function", failure("expect(1).toThrow()"))
    }

    @Test
    fun aFailureSaysWhatWasExpectedAndWhere() {
        val error = report("test \"t\"\n  expect(\"a\").toBe(\"b\")\nend").tests.single().error!!
        assertEquals("\"b\"", error.args["expected"])
        assertEquals("\"a\"", error.args["actual"])
        assertEquals(2, error.span.line)
    }

    @Test
    fun aNormalRunSkipsTests() {
        val result = Hax.run("print(1)\ntest \"t\"\n  print(2)\n  expect(1).toBe(2)\nend")
        assertEquals(null, result.error)
        assertEquals("1\n", result.output)
    }

    @Test
    fun eachTestStartsFresh() {
        val report =
            report(
                """
                let seen = []
                test "first"
                  push(seen, 1)
                  expect(len(seen)).toBe(1)
                end
                test "second"
                  push(seen, 2)
                  expect(seen).toBe([2])
                end
                """,
            )
        assertEquals(listOf("first", "second"), report.tests.map { it.name })
        assertTrue(report.passed)
    }

    @Test
    fun oneFailingTestDoesNotStopTheOthers() {
        val report = report("test \"loop\"\n  while true do end\nend\ntest \"ok\"\n  expect(1).toBe(1)\nend")
        assertEquals(listOf(ErrorCode.E_STEP_LIMIT, null), report.tests.map { it.error?.code })
        assertFalse(report.passed)
    }

    @Test
    fun toThrowCannotSwallowASandboxLimit() {
        val report = report("func spin() while true do end end\ntest \"t\"\n  expect(spin).toThrow()\nend")
        assertEquals(
            ErrorCode.E_STEP_LIMIT,
            report.tests
                .single()
                .error
                ?.code,
        )
    }

    @Test
    fun anEmptySuiteDoesNotPass() {
        assertFalse(report("print(1)").passed)
        assertEquals(ErrorCode.E_UNDEFINED_VAR, Hax.test("print(nope)").error?.code)
    }

    @Test
    fun expectAlsoWorksOutsideTests() {
        assertEquals(ErrorCode.E_EXPECT_FAILED, Hax.run("expect(1).toBe(2)").error?.code)
    }

    @Test
    fun mistakesFoundBeforeRunning() {
        assertEquals(ErrorCode.E_EXPECT_WITHOUT_MATCHER, compileError("expect(1 == 2)"))
        assertEquals(ErrorCode.E_EXPECT_WITHOUT_MATCHER, compileError("expect(1).toBe"))
        assertEquals(ErrorCode.E_UNKNOWN_MATCHER, compileError("expect(1).toEqual(1)"))
        assertEquals(ErrorCode.E_TEST_NOT_TOP_LEVEL, compileError("if true then\n  test \"t\"\n  end\nend"))
        assertEquals(ErrorCode.E_RETURN_OUTSIDE_FUNCTION, compileError("test \"t\"\n  return\nend"))
        assertEquals(ErrorCode.E_ALREADY_DECLARED, compileError("test \"t\"\nend\ntest \"t\"\nend"))
        assertEquals(ErrorCode.E_WRONG_TYPE, compileError("test \"t\"\n  let x: number = \"a\"\nend"))
    }

    @Test
    fun aPlayerFunctionCalledExpectIsNotTheBuiltin() {
        assertEquals(null, compileError("func expect(x) return x end\nexpect(1)"))
    }

    @Test
    fun parses() {
        val parsed = Parser.parse("test \"a b\"\n  expect(1).toBe(1)\nend")
        assertEquals(
            "(test \"a b\" [(expr (call (. (call expect 1) toBe) 1))])",
            AstPrinter.print(parsed.program),
        )
    }
}
