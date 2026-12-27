package codehax.analysis

import codehax.lang.SourceFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val CLAMP = "func clamp(n, low, high)\n  return max(low, min(n, high))\nend"

class ToolsTest {
    private fun failed(
        source: String,
        taken: Set<String> = emptySet(),
    ) = ToolCheck
        .check(source, taken)
        .results
        .filterNot { it.ok }
        .map { it.rule }

    @Test
    fun aSmallFunctionPasses() {
        val report = ToolCheck.check(CLAMP)
        assertTrue(report.ok)
        assertEquals("clamp(n, low, high)", report.signature)
        assertEquals(1, report.lines)
        assertEquals(22, report.pieces)
    }

    @Test
    fun aSmallClassPasses() {
        val report = ToolCheck.check("class Stack\n  items = []\n  func add(x)\n    push(self.items, x)\n  end\nend")
        assertTrue(report.ok)
        assertEquals(ToolKind.CLASS, report.kind)
        assertEquals("Stack()", report.signature)
        assertEquals(2, report.lines)
    }

    @Test
    fun onlyOneFunctionOrClass() {
        assertEquals(listOf(ToolRule.ONE_THING), failed("$CLAMP\nlet x = 1"))
    }

    @Test
    fun theNameMustBeFree() {
        assertEquals(listOf(ToolRule.NAME), failed(CLAMP, taken = setOf("clamp")))
        assertEquals(listOf(ToolRule.NAME), failed("func len(x)\n  return 0\nend"))
    }

    @Test
    fun codeThatDoesNotCompileHasErrorsInsteadOfResults() {
        val report = ToolCheck.check("func f()\n  return missing\nend")
        assertFalse(report.ok)
        assertTrue(report.results.isEmpty())
        assertEquals(
            2,
            report.errors
                .single()
                .span.line,
        )
    }

    @Test
    fun theLimitsAreEnforced() {
        val long = "func f(a, b, c, d, e)\n" + "  print(1)\n".repeat(13) + "end"
        assertEquals(listOf(ToolRule.LINES, ToolRule.PARAMETERS), failed(long))
        val branchy = "func f(a)\n" + "  if a then print(1) end\n".repeat(5) + "end"
        assertEquals(listOf(ToolRule.COMPLEXITY), failed(branchy))
        val methods = (1..6).joinToString("") { "  func m$it()\n  end\n" }
        assertEquals(listOf(ToolRule.METHODS), failed("class C\n${methods}end"))
    }

    @Test
    fun anImportCostsItsPriceAndNothingElse() {
        fun size(
            code: String,
            prices: Map<String, Int>,
        ) = Metrics.size(listOf(SourceFile("main.hax", code)), prices)

        val without = Metrics.tokens(listOf(SourceFile("main.hax", "print(1)")))
        assertEquals(without + 5, size("import clamp\nprint(1)", mapOf("clamp" to 5)))
        assertEquals(without + 5, size("import clamp\nimport clamp\nprint(1)", mapOf("clamp" to 5)))
        // A tool that is not imported costs nothing.
        assertEquals(without, size("print(1)", mapOf("clamp" to 5)))
    }
}
