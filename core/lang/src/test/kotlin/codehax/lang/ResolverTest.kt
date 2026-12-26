package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ResolverTest {
    private fun errors(
        src: String,
        banned: Set<String> = emptySet(),
    ) = Hax.compile(src, CompileOptions(banned)).errors.map { "${it.code} ${it.span.line}:${it.span.col}" }

    private fun clean(src: String) = assertEquals(emptyList(), errors(src), "for <$src>")

    // ---- names -------------------------------------------------------------------------------

    @Test
    fun typoInAVariableGetsASuggestion() {
        val result = Hax.compile("let count = 1\nprint(cuont)")
        val error = result.errors.single()
        assertEquals(ErrorCode.E_UNDEFINED_VAR, error.code)
        assertEquals(Span(2, 7, 5), error.span)
        assertEquals("count", error.args["suggestion"])
    }

    @Test
    fun typoInABuiltinGetsASuggestion() {
        val error = Hax.compile("prnt(1)").errors.single()
        assertEquals("print", error.args["suggestion"])
    }

    @Test
    fun unknownNameWithNothingCloseHasNoSuggestion() {
        val error = Hax.compile("print(zzzzzz)").errors.single()
        assertEquals(null, error.args["suggestion"])
        assertEquals("plain", error.args["reason"])
    }

    @Test
    fun namesMustBeDeclaredBeforeUseAtTopLevel() {
        assertEquals(listOf("E_UNDEFINED_VAR 1:7"), errors("print(x)\nlet x = 1"))
        assertEquals(listOf("E_UNDEFINED_VAR 1:9"), errors("let x = x + 1"))
    }

    @Test
    fun functionsSeeEveryTopLevelName() {
        clean("func f()\n  return later\nend\nlet later = 1\nprint(f())")
        clean("func a()\n  return b()\nend\nfunc b()\n  return 1\nend")
    }

    @Test
    fun blockVariablesDoNotEscapeTheirBlock() {
        assertEquals(listOf("E_UNDEFINED_VAR 4:7"), errors("if true then\n  let y = 1\nend\nprint(y)"))
        assertEquals(listOf("E_UNDEFINED_VAR 3:7"), errors("for i in [1] do\nend\nprint(i)"))
    }

    @Test
    fun assigningToAnUndeclaredName() {
        assertEquals(listOf("E_ASSIGN_UNDECLARED 1:1"), errors("total = 1"))
        val error = Hax.compile("let total = 0\ntotl += 1").errors.single()
        assertEquals(ErrorCode.E_ASSIGN_UNDECLARED, error.code)
        assertEquals("total", error.args["suggestion"])
        // Built-ins are not variables.
        assertEquals(listOf("E_ASSIGN_UNDECLARED 1:1"), errors("len = 1"))
    }

    @Test
    fun redeclaringInTheSameScope() {
        assertEquals(listOf("E_ALREADY_DECLARED 2:1"), errors("let a = 1\nlet a = 2"))
        assertEquals(listOf("E_ALREADY_DECLARED 1:1"), errors("func f(a, a)\nend"))
        assertEquals(listOf("E_ALREADY_DECLARED 2:3"), errors("func f(a)\n  let a = 1\nend"))
        assertEquals(listOf("E_ALREADY_DECLARED 3:1"), errors("func f()\nend\nfunc f()\nend"))
        assertEquals(listOf("E_ALREADY_DECLARED 3:1"), errors("func f()\nend\nlet f = 1"))
        assertEquals(listOf("E_ALREADY_DECLARED 2:3"), errors("for i in [1] do\n  let i = 2\nend"))
    }

    @Test
    fun shadowingOuterNamesIsFine() {
        clean("let a = 1\nif true then\n  let a = 2\nend")
        clean("let a = 1\nfunc f(a)\n  return a\nend")
        clean("let i = 1\nfor i in [1] do\nend")
    }

    // ---- control flow ------------------------------------------------------------------------

    @Test
    fun breakAndContinueNeedALoop() {
        assertEquals(listOf("E_BREAK_OUTSIDE_LOOP 1:1"), errors("break"))
        assertEquals(listOf("E_CONTINUE_OUTSIDE_LOOP 2:3"), errors("if true then\n  continue\nend"))
        assertEquals(listOf("E_BREAK_OUTSIDE_LOOP 2:3"), errors("func f()\n  break\nend"))
        clean("while true do\n  if true then break end\nend")
        clean("repeat 2 times\n  continue\nend")
    }

    @Test
    fun returnNeedsAFunction() {
        assertEquals(listOf("E_RETURN_OUTSIDE_FUNCTION 1:1"), errors("return 1"))
        assertEquals(listOf("E_RETURN_OUTSIDE_FUNCTION 2:3"), errors("while true do\n  return\nend"))
        clean("func f()\n  return 1\nend")
    }

    // ---- calls -------------------------------------------------------------------------------

    @Test
    fun wrongArgumentCountToYourOwnFunctionIsCaughtBeforeRunning() {
        val result = Hax.compile("func f(a)\nend\nf(1, 2)")
        val error = result.errors.single()
        assertEquals(ErrorCode.E_WRONG_ARG_COUNT, error.code)
        assertEquals(Span(3, 1, 1), error.span)
        assertEquals("1", error.args["expected"])
        assertEquals("2", error.args["got"])
        // Also inside other functions.
        assertEquals(
            listOf("E_WRONG_ARG_COUNT 5:10"),
            errors("func f(a)\n  return a\nend\nfunc g()\n  return f()\nend"),
        )
    }

    @Test
    fun aLocalThatShadowsAFunctionIsNotArityChecked() {
        clean("func f(a)\nend\nfunc g(f)\n  f(1, 2)\nend")
    }

    @Test
    fun bannedBuiltinsAreRejected() {
        assertEquals(listOf("E_BUILTIN_BANNED 1:7"), errors("print(sort([2, 1]))", setOf("sort")))
        // A function the player defines with the same name is theirs, so it is fine.
        assertEquals(emptyList(), errors("func sort(xs)\n  return xs\nend\nprint(sort([2, 1]))", setOf("sort")))
    }

    @Test
    fun errorsAreReportedInSourceOrder() {
        val found = errors("print(a)\nbreak\nprint(b)")
        assertEquals(listOf("E_UNDEFINED_VAR 1:7", "E_BREAK_OUTSIDE_LOOP 2:1", "E_UNDEFINED_VAR 3:7"), found)
    }

    @Test
    fun theSpecSamplesAreClean() {
        clean(
            """
            func solve(n)
              for i from 1 to n do
                if i % 15 == 0 then
                  print("FizzBuzz")
                elif i % 3 == 0 then
                  print("Fizz")
                else
                  print(i)
                end
              end
            end
            """.trimIndent(),
        )
        assertTrue(Hax.compile("").ok)
    }
}
