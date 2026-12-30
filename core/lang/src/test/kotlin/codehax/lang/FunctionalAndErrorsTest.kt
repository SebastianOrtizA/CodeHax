package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Lambdas, closures, higher-order built-ins, `throw` and `try`/`catch`/`finally`. */
class FunctionalAndErrorsTest {
    private fun out(src: String): String {
        val result = Hax.run(src)
        assertTrue(result.ok, "unexpected error: ${result.error}")
        return result.output
    }

    private fun code(src: String): ErrorCode? = Hax.run(src).error?.code

    private fun ast(src: String): String {
        val result = Parser.parse(src)
        assertTrue(result.ok, "unexpected errors: ${result.errors}")
        return AstPrinter.print(result.program)
    }

    private fun parseErrors(src: String) = Parser.parse(src).errors.map { "${it.code} ${it.span.line}:${it.span.col}" }

    // ---- syntax ------------------------------------------------------------------------------

    @Test
    fun arrowLambda() {
        assertEquals("(let f (fn (x) [(return (* x 2))]))", ast("let f = fn(x) -> x * 2"))
        assertEquals("(let f (fn () [(return 1)]))", ast("let f = fn() -> 1"))
    }

    @Test
    fun blockLambda() {
        assertEquals(
            "(let f (fn (a b) [(let s (+ a b)) (return s)]))",
            ast("let f = fn(a, b)\n  let s = a + b\n  return s\nend"),
        )
    }

    @Test
    fun multiLineBlockLambdaInsideCallArguments() {
        val src =
            """
            let out = map([1, 2], fn(x)
              let y = x * 10
              return y + 1
            end)
            """.trimIndent()
        assertEquals("(let out (call map (list 1 2) (fn (x) [(let y (* x 10)) (return (+ y 1))])))", ast(src))
    }

    @Test
    fun lambdaCanBeCalledImmediately() {
        assertEquals("(expr (call (fn (x) [(return (+ x 1))]) 2))", ast("(fn(x) -> x + 1)(2)"))
    }

    @Test
    fun memberAccess() {
        assertEquals("(expr (. e message))", ast("e.message"))
        assertEquals("(expr (call (. a b)))", ast("a.b()"))
    }

    @Test
    fun tryForms() {
        assertEquals(
            "(try [(expr (call f))] catch e [(expr (call g e))])",
            ast("try\n  f()\ncatch e\n  g(e)\nend"),
        )
        assertEquals(
            "(try [(expr (call f))] catch e [(expr (call g))] finally [(expr (call h))])",
            ast("try\n  f()\ncatch e\n  g()\nfinally\n  h()\nend"),
        )
        assertEquals("(try [(expr (call f))] finally [(expr (call h))])", ast("try\n  f()\nfinally\n  h()\nend"))
        assertEquals("(try [(throw x)] catch e [])", ast("try throw x catch e end"))
    }

    @Test
    fun throwStatement() {
        assertEquals("(throw (call Error \"boom\"))", ast("throw Error(\"boom\")"))
    }

    @Test
    fun syntaxErrors() {
        assertEquals(listOf("E_TRY_WITHOUT_CATCH 1:1"), parseErrors("try\n  f()\nend"))
        assertEquals(listOf("E_STRAY_BLOCK_KEYWORD 1:1"), parseErrors("catch e"))
        assertEquals(listOf("E_STRAY_BLOCK_KEYWORD 1:1"), parseErrors("finally"))
        // A block lambda without its `end` points at the `fn`.
        assertEquals(listOf("E_MISSING_END 1:9"), parseErrors("let f = fn(x)\n  return x\n"))
        // `catch` needs the name that will hold the error.
        assertEquals(listOf("E_EXPECTED_NAME 3:7"), parseErrors("try\n  f()\ncatch 5\nend"))
    }

    // ---- closures ----------------------------------------------------------------------------

    @Test
    fun lambdasAreValues() {
        assertEquals("6\n", out("let double = fn(x) -> x * 2\nprint(double(3))"))
        assertEquals("3\n", out("print((fn(x) -> x + 1)(2))"))
        assertEquals("function\n", out("print(type(fn() -> 1))"))
    }

    @Test
    fun aClosureKeepsItsVariablesAlive() {
        val src =
            """
            func make_counter()
              let n = 0
              return fn()
                n += 1
                return n
              end
            end
            let a = make_counter()
            let b = make_counter()
            print(a(), a(), a(), b())
            """.trimIndent()
        assertEquals("1 2 3 1\n", out(src))
    }

    @Test
    fun closuresCaptureTheVariableNotACopy() {
        val src =
            """
            let x = 1
            let show = fn() -> x
            x = 2
            print(show())
            """.trimIndent()
        assertEquals("2\n", out(src))
    }

    @Test
    fun eachLoopIterationHasItsOwnVariable() {
        val src =
            """
            let fns = []
            for i from 1 to 3 do
              push(fns, fn() -> i * 10)
            end
            let results = []
            for f in fns do
              push(results, f())
            end
            print(results)
            """.trimIndent()
        assertEquals("[10, 20, 30]\n", out(src))
    }

    @Test
    fun functionsThatReturnFunctions() {
        val src =
            """
            func adder(n)
              return fn(x) -> x + n
            end
            func compose(f, g)
              return fn(x) -> f(g(x))
            end
            let add5 = adder(5)
            let times2 = fn(x) -> x * 2
            print(add5(1), compose(add5, times2)(10), compose(times2, add5)(10))
            """.trimIndent()
        assertEquals("6 25 30\n", out(src))
    }

    @Test
    fun aLambdaCanCallItselfThroughItsVariable() {
        // `if` is a statement, not an expression, so an arrow body cannot contain one.
        assertTrue(Parser.parse("let f = fn(n) -> if n then 1 end").errors.isNotEmpty())
        val recursive =
            """
            let fact = fn(n)
              if n <= 1 then return 1 end
              return n * fact(n - 1)
            end
            print(fact(5))
            """.trimIndent()
        assertEquals("120\n", out(recursive))
    }

    @Test
    fun lambdaNamesAppearInErrors() {
        val error = Hax.run("let f = fn(a) -> a\nf(1, 2)").error!!
        assertEquals(ErrorCode.E_WRONG_ARG_COUNT, error.code)
        assertEquals("f", error.args["name"])
    }

    @Test
    fun breakCannotEscapeALambda() {
        assertEquals(
            ErrorCode.E_BREAK_OUTSIDE_LOOP,
            Hax
                .compile("while true do\n  let f = fn()\n    break\n  end\nend")
                .errors
                .single()
                .code,
        )
    }

    // ---- map / filter / reduce ---------------------------------------------------------------

    @Test
    fun mapFilterReduce() {
        assertEquals("[2, 4, 6]\n", out("print(map([1, 2, 3], fn(x) -> x * 2))"))
        assertEquals("[2, 4]\n", out("print(filter([1, 2, 3, 4], fn(x) -> x % 2 == 0))"))
        assertEquals("10\n", out("print(reduce([1, 2, 3, 4], fn(a, b) -> a + b, 0))"))
        assertEquals("24\n", out("print(reduce([1, 2, 3, 4], fn(a, b) -> a * b))"))
        assertEquals("[\"1\", \"2\"]\n", out("print(map([1, 2], str))"))
    }

    @Test
    fun callbacksDoNotChangeTheirList() {
        assertEquals("[1, 2]\n[2, 4]\n", out("let xs = [1, 2]\nlet ys = map(xs, fn(x) -> x * 2)\nprint(xs)\nprint(ys)"))
    }

    @Test
    fun callbackProblemsAreReported() {
        assertEquals(ErrorCode.E_EXPECTED_BOOL, code("print(filter([1], fn(x) -> x))"))
        assertEquals(ErrorCode.E_WRONG_ARG_COUNT, code("print(map([1], fn(a, b) -> a))"))
        assertEquals(ErrorCode.E_BAD_ARG_TYPE, code("print(map([1], 5))"))
        assertEquals(ErrorCode.E_BAD_ARGUMENT, code("print(reduce([], fn(a, b) -> a))"))
        assertEquals(ErrorCode.E_DIV_ZERO, code("print(map([0], fn(x) -> 1 / x))"))
    }

    @Test
    fun resolverSeesInsideLambdas() {
        assertEquals(
            ErrorCode.E_UNDEFINED_VAR,
            Hax
                .compile("let f = fn(x) -> y")
                .errors
                .single()
                .code,
        )
        // Lambdas see locals from around them and every top-level name, wherever it is declared.
        assertTrue(Hax.compile("let f = fn() -> later\nlet later = 1").ok)
        assertTrue(Hax.compile("func g(a)\n  return map([1], fn(x) -> x + a)\nend").ok)
        // A lambda's own variables are its own.
        assertEquals(
            ErrorCode.E_UNDEFINED_VAR,
            Hax
                .compile("let f = fn()\n  let inner = 1\nend\nprint(inner)")
                .errors
                .single()
                .code,
        )
    }

    // ---- errors and try/catch ----------------------------------------------------------------

    @Test
    fun catchAUserError() {
        val src =
            """
            try
              throw Error("bad input")
            catch e
              print("caught:", e.message)
            end
            """.trimIndent()
        assertEquals("caught: bad input\n", out(src))
    }

    @Test
    fun errorValuesPrintAndHaveAKind() {
        assertEquals("Error: boom\n", out("print(Error(\"boom\"))"))
        assertEquals("error Error\n", out("let e = Error(\"x\")\nprint(type(e), e.kind)"))
    }

    @Test
    fun catchALanguageError() {
        val src =
            """
            try
              print(1 / 0)
            catch e
              print(e.kind)
              print(e.message)
            end
            """.trimIndent()
        assertEquals("E_DIV_ZERO\nE_DIV_ZERO\n", out(src))
    }

    @Test
    fun theMessageUsesTheSuppliedFormatter() {
        val result =
            Hax.run(
                "try\n  print(1 / 0)\ncatch e\n  print(e.message)\nend",
                describe = { "custom: ${it.code}" },
            )
        assertEquals("custom: E_DIV_ZERO\n", result.output)
    }

    @Test
    fun finallyAlwaysRuns() {
        val src =
            """
            func f(fail)
              try
                if fail then throw Error("x") end
                print("body done")
              catch e
                print("handled")
              finally
                print("cleanup")
              end
            end
            f(false)
            f(true)
            """.trimIndent()
        assertEquals("body done\ncleanup\nhandled\ncleanup\n", out(src))
    }

    @Test
    fun finallyRunsOnReturnAndBreak() {
        val src =
            """
            func f()
              try
                return "value"
              finally
                print("cleanup")
              end
            end
            print(f())
            for i from 1 to 3 do
              try
                if i == 2 then break end
                print(i)
              finally
                print("f", i)
              end
            end
            """.trimIndent()
        assertEquals("cleanup\nvalue\n1\nf 1\nf 2\n", out(src))
    }

    @Test
    fun finallyRunsWhenTheErrorIsNotCaught() {
        val result = Hax.run("try\n  throw Error(\"x\")\nfinally\n  print(\"cleanup\")\nend")
        assertEquals("cleanup\n", result.output)
        assertEquals(ErrorCode.E_UNCAUGHT, result.error?.code)
        assertEquals("x", result.error?.args?.get("message"))
    }

    @Test
    fun anUncaughtUserErrorIsReportedWithItsMessage() {
        val error = Hax.run("print(\"a\")\nthrow Error(\"nope\")").error!!
        assertEquals(ErrorCode.E_UNCAUGHT, error.code)
        assertEquals("Error", error.args["kind"])
        assertEquals("nope", error.args["message"])
        assertEquals(2, error.span.line)
    }

    @Test
    fun rethrowingKeepsTheOriginalLanguageError() {
        val error = Hax.run("try\n  print(1 / 0)\ncatch e\n  throw e\nend").error!!
        assertEquals(ErrorCode.E_DIV_ZERO, error.code)
        assertEquals(2, error.span.line)
    }

    @Test
    fun errorsPropagateOutOfFunctionsAndNestedTries() {
        val src =
            """
            func risky(n)
              if n < 0 then throw Error("negative") end
              return n
            end
            func safe(n)
              try
                return risky(n)
              catch e
                return "failed: " + e.message
              end
            end
            print(safe(5), safe(-1))
            try
              try
                throw Error("inner")
              catch e
                throw Error("outer from " + e.message)
              end
            catch e2
              print(e2.message)
            end
            """.trimIndent()
        assertEquals("5 failed: negative\nouter from inner\n", out(src))
    }

    @Test
    fun anErrorInTheHandlerStillRunsFinally() {
        val result =
            Hax.run(
                "try\n  throw Error(\"a\")\ncatch e\n  throw Error(\"b\")\nfinally\n  print(\"cleanup\")\nend",
            )
        assertEquals("cleanup\n", result.output)
        assertEquals("b", result.error?.args?.get("message"))
    }

    @Test
    fun catchVariableIsScopedToTheHandler() {
        assertEquals(
            ErrorCode.E_UNDEFINED_VAR,
            Hax
                .compile("try\n  f()\ncatch e\n  print(e)\nend\nprint(e)\nfunc f()\nend")
                .errors
                .single()
                .code,
        )
    }

    @Test
    fun onlyErrorsCanBeThrown() {
        assertEquals(ErrorCode.E_THROW_NOT_ERROR, code("throw \"text\""))
        assertEquals(ErrorCode.E_THROW_NOT_ERROR, code("throw 5"))
    }

    @Test
    fun membersOfOtherValuesAreRejected() {
        assertEquals(ErrorCode.E_NO_SUCH_MEMBER, code("print([1].size)"))
        assertEquals(ErrorCode.E_NO_SUCH_MEMBER, code("print(Error(\"x\").nothing)"))
        assertEquals(ErrorCode.E_CANNOT_ASSIGN_MEMBER, code("let e = Error(\"x\")\ne.message = \"y\""))
    }

    // ---- limits cannot be caught -------------------------------------------------------------

    @Test
    fun theStepLimitCannotBeCaught() {
        val result = Hax.run("while true do\n  try\n    let x = 1\n  catch e\n    print(\"swallowed\")\n  end\nend")
        assertEquals(ErrorCode.E_STEP_LIMIT, result.error?.code)
        assertEquals("", result.output)
    }

    @Test
    fun infiniteRecursionCannotBeCaught() {
        val src = "func f(n)\n  try\n    return f(n + 1)\n  catch e\n    return 0\n  end\nend\nf(0)"
        assertEquals(ErrorCode.E_RECURSION_DEPTH, code(src))
    }

    @Test
    fun memoryAndOutputLimitsCannotBeCaught() {
        assertEquals(
            ErrorCode.E_MEMORY_LIMIT,
            code("let xs = []\ntry\n  while true do\n    push(xs, 1)\n  end\ncatch e\n  print(\"no\")\nend"),
        )
        assertEquals(
            ErrorCode.E_OUTPUT_LIMIT,
            code("try\n  while true do\n    print(\"x\")\n  end\ncatch e\n  print(\"no\")\nend"),
        )
    }

    @Test
    fun theLimitSetsErrorCatchabilityCorrectly() {
        val uncatchable =
            setOf(
                ErrorCode.E_STEP_LIMIT,
                ErrorCode.E_RECURSION_DEPTH,
                ErrorCode.E_MEMORY_LIMIT,
                ErrorCode.E_OUTPUT_LIMIT,
                ErrorCode.E_TIMEOUT,
                ErrorCode.E_INTERNAL,
                ErrorCode.E_TASK_LIMIT,
            )
        for (c in ErrorCode.entries) assertEquals(c !in uncatchable, c.isCatchable, "$c")
    }
}
