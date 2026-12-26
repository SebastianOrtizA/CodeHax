package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InterpreterTest {
    /** Runs [src] and returns its output; fails the test if it errors. */
    private fun out(src: String): String {
        val result = Hax.run(src)
        assertTrue(result.ok, "unexpected error: ${result.error}")
        return result.output
    }

    private fun code(
        src: String,
        limits: RunLimits = RunLimits(),
    ): ErrorCode? = Hax.run(src, limits).error?.code

    /** Prints one expression and returns what was printed (without the trailing newline). */
    private fun eval(expr: String) = out("print($expr)").trimEnd('\n')

    // ---- arithmetic --------------------------------------------------------------------------

    @Test
    fun arithmeticAndPrecedence() {
        assertEquals("7", eval("1 + 2 * 3"))
        assertEquals("9", eval("(1 + 2) * 3"))
        assertEquals("-4", eval("-2 ** 2"))
        assertEquals("1024", eval("2 ** 10"))
        assertEquals("0.5", eval("2 ** -1"))
        assertEquals("512", eval("2 ** 3 ** 2"))
    }

    @Test
    fun divisionKinds() {
        assertEquals("2.5", eval("10 / 4"))
        assertEquals("5", eval("10 / 2")) // a decimal that prints without ".0"
        assertEquals("3", eval("7 // 2"))
        assertEquals("-4", eval("-7 // 2")) // rounds down
        assertEquals("1", eval("7 % 3"))
        assertEquals("1", eval("-3 % 2")) // the result takes the sign of the divisor
        assertEquals("-1", eval("3 % -2"))
        assertEquals("1.5", eval("7.5 % 2"))
    }

    @Test
    fun numbersEqualRegardlessOfKind() {
        assertEquals("true", eval("2 == 2.0"))
        assertEquals("true", eval("10 / 2 == 5"))
        assertEquals("false", eval("1 == \"1\""))
        assertEquals("true", eval("nil == nil"))
    }

    @Test
    fun decimalsPrintWithoutNoise() {
        assertEquals("0.30000000000000004", eval("0.1 + 0.2"))
        assertEquals("3.14", eval("3.14"))
        assertEquals("100000000000000000000", eval("1e0 * 100000000000000000000.0".replace("1e0 * ", "")))
    }

    @Test
    fun comparisonsAndLogic() {
        assertEquals("true", eval("1 < 2 and 2 <= 2"))
        assertEquals("true", eval("\"apple\" < \"banana\""))
        assertEquals("false", eval("not true or false"))
        assertEquals("true", eval("1 > 2 or 3 >= 3"))
    }

    @Test
    fun logicShortCircuits() {
        // The right side would divide by zero if it were evaluated.
        assertEquals("false", eval("false and 1 / 0 > 1"))
        assertEquals("true", eval("true or 1 / 0 > 1"))
    }

    @Test
    fun integersAreExactAndOverflowIsAnError() {
        assertEquals("9223372036854775807", eval("9223372036854775807"))
        assertEquals("2000000000000", eval("2000000 * 1000000"))
        assertEquals(ErrorCode.E_INT_OVERFLOW, code("print(9223372036854775807 + 1)"))
        assertEquals(ErrorCode.E_INT_OVERFLOW, code("print(2 ** 64)"))
        assertEquals(ErrorCode.E_INT_OVERFLOW, code("print(-9223372036854775807 - 2)"))
    }

    // ---- text, lists, maps -------------------------------------------------------------------

    @Test
    fun text() {
        assertEquals("ab", eval("\"a\" + \"b\""))
        assertEquals("e", eval("\"hello\"[1]"))
        assertEquals("5", eval("len(\"hello\")"))
        assertEquals("a\tb", eval("\"a\\tb\""))
    }

    @Test
    fun listsAreMutableAndSharedByReference() {
        val src =
            """
            let xs = [1, 2, 3]
            let ys = xs
            push(ys, 4)
            xs[0] = 10
            xs[1] += 5
            print(xs)
            print(len(ys))
            """.trimIndent()
        assertEquals("[10, 7, 3, 4]\n4\n", out(src))
    }

    @Test
    fun nestedValuesPrintWithQuotedText() {
        assertEquals("[1, \"a\", [true, nil]]", eval("[1, \"a\", [true, nil]]"))
        assertEquals("{\"a\": 1, \"b\": [2, 3]}", eval("{\"a\": 1, \"b\": [2, 3]}"))
    }

    @Test
    fun maps() {
        val src =
            """
            let m = {"a": 1}
            m["b"] = 2
            m["a"] += 10
            print(m)
            print(keys(m))
            print(values(m))
            print(has(m, "a"), has(m, "z"))
            m[2.0] = "two"
            print(m[2])
            """.trimIndent()
        assertEquals("{\"a\": 11, \"b\": 2}\n[\"a\", \"b\"]\n[11, 2]\ntrue false\ntwo\n", out(src))
    }

    // ---- control flow ------------------------------------------------------------------------

    @Test
    fun ifElifElse() {
        val src =
            """
            func grade(n)
              if n >= 90 then return "A" elif n >= 80 then return "B" else return "C" end
            end
            print(grade(95), grade(85), grade(10))
            """.trimIndent()
        assertEquals("A B C\n", out(src))
    }

    @Test
    fun whileWithBreakAndContinue() {
        val src =
            """
            let i = 0
            let total = 0
            while true do
              i += 1
              if i > 10 then break end
              if i % 2 == 0 then continue end
              total += i
            end
            print(total)
            """.trimIndent()
        assertEquals("25\n", out(src))
    }

    @Test
    fun forRangeIsInclusiveAndSupportsSteps() {
        assertEquals("1 2 3\n", out("for i from 1 to 3 do\n print(i)\nend").replace("\n", " ").trim() + "\n")
        assertEquals("[1, 3, 5]\n", collectRange("1 to 6 step 2"))
        assertEquals("[5, 4, 3]\n", collectRange("5 to 3 step -1"))
        assertEquals("[]\n", collectRange("5 to 1"))
        assertEquals("[0.5, 1, 1.5]\n", collectRange("0.5 to 1.5 step 0.5"))
    }

    private fun collectRange(spec: String) = out("let xs = []\nfor i from $spec do\n push(xs, i)\nend\nprint(xs)")

    @Test
    fun forInOverListTextAndMap() {
        assertEquals("[2, 4, 6]\n", out("let o = []\nfor x in [1, 2, 3] do push(o, x * 2) end\nprint(o)"))
        assertEquals("[\"a\", \"b\"]\n", out("let o = []\nfor c in \"ab\" do push(o, c) end\nprint(o)"))
        assertEquals("[\"k\", \"j\"]\n", out("let o = []\nfor k in {\"k\": 1, \"j\": 2} do push(o, k) end\nprint(o)"))
    }

    @Test
    fun repeatLoop() {
        assertEquals("xxx\n", out("let s = \"\"\nrepeat 3 times\n s += \"x\"\nend\nprint(s)"))
    }

    @Test
    fun nestedLoopsBreakOnlyTheInnerOne() {
        val src =
            """
            let n = 0
            for i from 1 to 3 do
              for j from 1 to 3 do
                if j == 2 then break end
                n += 1
              end
            end
            print(n)
            """.trimIndent()
        assertEquals("3\n", out(src))
    }

    @Test
    fun returnLeavesLoopsInsideFunctions() {
        val src =
            """
            func first_even(xs)
              for x in xs do
                if x % 2 == 0 then return x end
              end
              return nil
            end
            print(first_even([1, 3, 4, 6]), first_even([1]))
            """.trimIndent()
        assertEquals("4 nil\n", out(src))
    }

    // ---- functions and scope -----------------------------------------------------------------

    @Test
    fun recursion() {
        val src =
            """
            func fib(n)
              if n < 2 then return n end
              return fib(n - 1) + fib(n - 2)
            end
            print(fib(15))
            """.trimIndent()
        assertEquals("610\n", out(src))
    }

    @Test
    fun functionsCanBeUsedBeforeTheirDefinition() {
        val src =
            """
            print(is_even(10), is_odd(7))
            func is_even(n)
              if n == 0 then return true end
              return is_odd(n - 1)
            end
            func is_odd(n)
              if n == 0 then return false end
              return is_even(n - 1)
            end
            """.trimIndent()
        assertEquals("true true\n", out(src))
    }

    @Test
    fun functionsSeeAndChangeGlobals() {
        val src =
            """
            let counter = 0
            func bump()
              counter += 1
            end
            bump()
            bump()
            print(counter)
            """.trimIndent()
        assertEquals("2\n", out(src))
    }

    @Test
    fun functionWithoutReturnGivesNil() {
        assertEquals("nil\n", out("func f() end\nprint(f())"))
    }

    @Test
    fun localsDoNotLeakBetweenCalls() {
        val src =
            """
            func f(n)
              let local = n * 2
              return local
            end
            print(f(1), f(2))
            """.trimIndent()
        assertEquals("2 4\n", out(src))
    }

    @Test
    fun shadowingInInnerScopeIsAllowed() {
        val src =
            """
            let x = 1
            if true then
              let x = 2
              print(x)
            end
            print(x)
            """.trimIndent()
        assertEquals("2\n1\n", out(src))
    }

    @Test
    fun userFunctionsMayShadowBuiltins() {
        assertEquals("mine\n", out("func len(x)\n return \"mine\"\nend\nprint(len([1]))"))
    }

    @Test
    fun entryFunctionResultIsReturned() {
        val program = Hax.compile("func solve(a, b)\n return a + b\nend").program
        val result = Hax.execute(program, "solve", listOf(2L, 3L))
        assertTrue(result.ok)
        assertEquals(5L, result.value)
    }

    @Test
    fun entryFunctionSeesTopLevelCodeAndKeepsOutput() {
        val program = Hax.compile("let base = 10\nprint(\"loaded\")\nfunc solve(n)\n return base + n\nend").program
        val result = Hax.execute(program, "solve", listOf(5L))
        assertEquals(15L, result.value)
        assertEquals("loaded\n", result.output)
    }

    @Test
    fun missingEntryFunctionIsReported() {
        val program = Hax.compile("let x = 1").program
        assertEquals(ErrorCode.E_ENTRY_NOT_FOUND, Hax.execute(program, "solve").error?.code)
    }

    // ---- built-ins ---------------------------------------------------------------------------

    @Test
    fun conversions() {
        assertEquals("42", eval("num(\"42\")"))
        assertEquals("3.5", eval("num(\" 3.5 \")"))
        assertEquals("42", eval("int(\"42\")"))
        assertEquals("3", eval("int(3.9)"))
        assertEquals("-3", eval("int(-3.9)"))
        assertEquals("12!", eval("str(12) + \"!\""))
        assertEquals(
            "number text bool list map nil",
            eval("type(1), type(\"a\"), type(true), type([]), type({}), type(nil)").replace(",", ""),
        )
    }

    @Test
    fun mathFunctions() {
        assertEquals("5", eval("abs(-5)"))
        assertEquals("1", eval("min(3, 1, 2)"))
        assertEquals("9", eval("max([4, 9, 1])"))
        assertEquals("3", eval("round(2.5)"))
        assertEquals("-3", eval("round(-2.5)"))
        assertEquals("3.14", eval("round(3.14159, 2)"))
        assertEquals("-2", eval("floor(-1.5)"))
        assertEquals("2", eval("ceil(1.2)"))
        assertEquals("4", eval("sqrt(16)"))
        assertEquals("8", eval("pow(2, 3)"))
        assertEquals("6.5", eval("sum([1, 2, 3.5])"))
    }

    @Test
    fun textFunctions() {
        assertEquals("HI", eval("upper(\"hi\")"))
        assertEquals("hi", eval("lower(\"HI\")"))
        assertEquals("a b", eval("trim(\"  a b  \")"))
        assertEquals("[\"a\", \"b\", \"c\"]", eval("split(\"a,b,c\", \",\")"))
        assertEquals("a-b", eval("join([\"a\", \"b\"], \"-\")"))
        assertEquals("true false", eval("contains(\"hello\", \"ell\"), contains([1, 2], 3)").replace(",", ""))
        assertEquals("ell", eval("substr(\"hello\", 1, 3)"))
        assertEquals("llo", eval("substr(\"hello\", 2)"))
        assertEquals("bonono", eval("replace(\"banana\", \"a\", \"o\")"))
        assertEquals("[\"h\", \"i\"]", eval("chars(\"hi\")"))
        assertEquals("2 -1", eval("index_of(\"hello\", \"l\"), index_of([5, 6], 7)").replace(",", ""))
    }

    @Test
    fun listFunctions() {
        assertEquals("[1, 2, 3]", eval("sort([3, 1, 2])"))
        assertEquals("[\"a\", \"b\"]", eval("sort([\"b\", \"a\"])"))
        assertEquals("[3, 2, 1]", eval("reverse([1, 2, 3])"))
        assertEquals("cba", eval("reverse(\"abc\")"))
        assertEquals("[0, 1, 2]", eval("range(3)"))
        assertEquals("[2, 3, 4]", eval("range(2, 5)"))
        assertEquals("[10, 7, 4, 1]", eval("range(10, 0, -3)"))
        assertEquals("[]", eval("range(5, 5, -1)"))
    }

    @Test
    fun listMutators() {
        val src =
            """
            let xs = [1, 2, 3]
            let top = pop(xs)
            insert(xs, 0, 9)
            let gone = remove_at(xs, 1)
            print(xs, top, gone)
            """.trimIndent()
        assertEquals("[9, 2] 3 1\n", out(src))
    }

    @Test
    fun sortAndReverseDoNotChangeTheirArgument() {
        assertEquals("[3, 1, 2]\n[1, 2, 3]\n", out("let xs = [3, 1, 2]\nlet ys = sort(xs)\nprint(xs)\nprint(ys)"))
    }

    @Test
    fun copyIsShallow() {
        assertEquals("[1, 2]\n[1, 2, 3]\n", out("let a = [1, 2]\nlet b = copy(a)\npush(b, 3)\nprint(a)\nprint(b)"))
    }

    @Test
    fun printJoinsArgumentsWithSpaces() {
        assertEquals("1 two [3]\n", out("print(1, \"two\", [3])"))
        assertEquals("\n", out("print()"))
    }

    // ---- errors the player can make ----------------------------------------------------------

    @Test
    fun runtimeErrorsHaveCodes() {
        val cases =
            mapOf(
                "print(1 / 0)" to ErrorCode.E_DIV_ZERO,
                "print(1 // 0)" to ErrorCode.E_DIV_ZERO,
                "print(5 % 0)" to ErrorCode.E_DIV_ZERO,
                "print([1][3])" to ErrorCode.E_INDEX_OUT_OF_RANGE,
                "print([1][-1])" to ErrorCode.E_INDEX_OUT_OF_RANGE,
                "print(\"ab\"[2])" to ErrorCode.E_INDEX_OUT_OF_RANGE,
                "print({}[\"x\"])" to ErrorCode.E_KEY_NOT_FOUND,
                "print(1[0])" to ErrorCode.E_CANNOT_INDEX,
                "let s = \"abc\"\ns[0] = \"x\"" to ErrorCode.E_CANNOT_ASSIGN_INDEX,
                "print(\"a\" + 1)" to ErrorCode.E_TYPE_MISMATCH,
                "print(1 < \"a\")" to ErrorCode.E_TYPE_MISMATCH,
                "print(-\"a\")" to ErrorCode.E_TYPE_MISMATCH,
                "if 1 then\nend" to ErrorCode.E_EXPECTED_BOOL,
                "print(not 0)" to ErrorCode.E_EXPECTED_BOOL,
                "print(1 and true)" to ErrorCode.E_EXPECTED_BOOL,
                "let x = 1\nx()" to ErrorCode.E_NOT_CALLABLE,
                "print(len())" to ErrorCode.E_WRONG_ARG_COUNT,
                "print(len(1))" to ErrorCode.E_BAD_ARG_TYPE,
                "print(num(\"abc\"))" to ErrorCode.E_BAD_ARGUMENT,
                "print(max([]))" to ErrorCode.E_BAD_ARGUMENT,
                "print(sqrt(-1))" to ErrorCode.E_BAD_ARGUMENT,
                "print(range(0, 5, 0))" to ErrorCode.E_BAD_ARGUMENT,
                "print(split(\"a\", \"\"))" to ErrorCode.E_BAD_ARGUMENT,
                "print(pop([]))" to ErrorCode.E_BAD_ARGUMENT,
                "print(sort([1, \"a\"]))" to ErrorCode.E_BAD_ARGUMENT,
                "print(range(2.5))" to ErrorCode.E_EXPECTED_INTEGER,
                "for i from \"a\" to 3 do\nend" to ErrorCode.E_EXPECTED_NUMBER,
                "for x in 5 do\nend" to ErrorCode.E_NOT_ITERABLE,
                "let m = {}\nm[[1]] = 2" to ErrorCode.E_UNHASHABLE_KEY,
                "for i from 1 to 5 step 0 do\nend" to ErrorCode.E_BAD_ARGUMENT,
                "repeat -1 times\nend" to ErrorCode.E_BAD_ARGUMENT,
            )
        for ((src, expected) in cases) {
            assertEquals(expected, code(src), "for <$src>")
        }
    }

    @Test
    fun runtimeErrorsCarryAPosition() {
        val error = Hax.run("let a = 1\nprint(a / 0)").error!!
        assertEquals(ErrorCode.E_DIV_ZERO, error.code)
        assertEquals(2, error.span.line)
        assertEquals(9, error.span.col) // the `/`
    }

    @Test
    fun textPlusNumberSuggestsStr() {
        assertEquals("use_str", Hax.run("print(\"a\" + 1)").error!!.args["reason"])
        assertNull(Hax.run("print(1 < \"a\")").error!!.args["reason"])
    }

    @Test
    fun outputBeforeAnErrorIsKept() {
        val result = Hax.run("print(1)\nprint(2)\nprint(1 / 0)")
        assertEquals("1\n2\n", result.output)
        assertEquals(ErrorCode.E_DIV_ZERO, result.error?.code)
    }

    // ---- sandbox limits ----------------------------------------------------------------------

    @Test
    fun infiniteLoopIsStopped() {
        val started = System.nanoTime()
        assertEquals(ErrorCode.E_STEP_LIMIT, code("while true do\nend"))
        assertTrue((System.nanoTime() - started) / 1_000_000 < 2_000, "should stop well inside 2 s")
    }

    @Test
    fun infiniteRecursionIsStopped() {
        assertEquals(ErrorCode.E_RECURSION_DEPTH, code("func f(n)\n return f(n + 1)\nend\nf(0)"))
    }

    @Test
    fun recursionWithinTheLimitWorks() {
        val src = "func d(n)\n if n == 0 then return 0 end\n return 1 + d(n - 1)\nend\nprint(d(200))"
        assertEquals("200\n", out(src))
    }

    @Test
    fun growingListsAreCapped() {
        assertEquals(ErrorCode.E_MEMORY_LIMIT, code("let xs = []\nwhile true do\n push(xs, 1)\nend"))
        assertEquals(ErrorCode.E_MEMORY_LIMIT, code("print(range(10000000))"))
    }

    @Test
    fun growingTextIsCapped() {
        assertEquals(ErrorCode.E_MEMORY_LIMIT, code("let s = \"a\"\nwhile true do\n s = s + s\nend"))
        assertEquals(
            ErrorCode.E_MEMORY_LIMIT,
            code(
                "let s = replace(\"aaaaaaaaaa\", \"a\", \"bbbbbbbbbb\")\nwhile true do\n s = replace(s, \"b\", s)\nend",
            ),
        )
    }

    @Test
    fun floodingOutputIsCapped() {
        val result = Hax.run("while true do\n print(\"x\")\nend")
        assertEquals(ErrorCode.E_OUTPUT_LIMIT, result.error?.code)
        assertTrue(result.output.length < 70_000)
    }

    @Test
    fun wallClockTimeoutStopsRunawayWork() {
        val limits = RunLimits(maxSteps = Long.MAX_VALUE, timeoutMs = 200)
        val started = System.nanoTime()
        val result = Hax.run("print(1)\nwhile true do\nend", limits)
        assertEquals(ErrorCode.E_TIMEOUT, result.error?.code)
        assertEquals("1\n", result.output)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000)
    }

    @Test
    fun hugelyNestedSourceDoesNotCrash() {
        val src = "print(" + "(".repeat(50_000) + "1" + ")".repeat(50_000) + ")"
        val result = Hax.run(src)
        assertTrue(result.error != null || result.output == "1\n")
    }
}
