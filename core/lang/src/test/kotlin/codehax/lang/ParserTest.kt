package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ParserTest {
    /** Parses [src], asserts there are no errors, and returns the printed AST. */
    private fun ast(src: String): String {
        val result = Parser.parse(src)
        assertTrue(result.ok, "unexpected errors: ${result.errors}")
        return AstPrinter.print(result.program)
    }

    private fun errors(src: String) = Parser.parse(src).errors.map { "${it.code} ${it.span.line}:${it.span.col}" }

    // ---- expressions ------------------------------------------------------------------------

    @Test
    fun multiplicationBindsTighterThanAddition() {
        assertEquals("(let x (+ 1 (* 2 3)))", ast("let x = 1 + 2 * 3"))
    }

    @Test
    fun parenthesesOverridePrecedence() {
        assertEquals("(let x (* (+ 1 2) 3))", ast("let x = (1 + 2) * 3"))
    }

    @Test
    fun subtractionIsLeftAssociative() {
        assertEquals("(let x (- (- 10 3) 2))", ast("let x = 10 - 3 - 2"))
    }

    @Test
    fun powerIsRightAssociativeAndBindsTighterThanNegation() {
        assertEquals("(let x (** 2 (** 3 2)))", ast("let x = 2 ** 3 ** 2"))
        assertEquals("(let x (neg (** 2 2)))", ast("let x = -2 ** 2"))
        assertEquals("(let x (** 2 (neg 1)))", ast("let x = 2 ** -1"))
    }

    @Test
    fun logicalOperatorsHaveTheRightPrecedence() {
        assertEquals("(let x (or a (and b (not c))))", ast("let x = a or b and not c"))
        assertEquals("(let x (and (< a b) (== c d)))", ast("let x = a < b and c == d"))
    }

    @Test
    fun allMultiplicativeOperators() {
        assertEquals("(let x (% (// (/ a b) c) d))", ast("let x = a / b // c % d"))
    }

    @Test
    fun callsAndIndexingChain() {
        assertEquals("(expr (index (call f 1 (call g 2)) 0))", ast("f(1, g(2))[0]"))
        assertEquals("(expr (call f))", ast("f()"))
    }

    @Test
    fun listAndMapLiterals() {
        assertEquals("(let xs (list 1 2 3))", ast("let xs = [1, 2, 3]"))
        assertEquals("(let e (list))", ast("let e = []"))
        assertEquals("(let m (map (\"a\" 1) (\"b\" (list 2 3))))", ast("let m = {\"a\": 1, \"b\": [2, 3]}"))
        assertEquals("(let m (map))", ast("let m = {}"))
    }

    @Test
    fun literals() {
        val src = "let a = 1\nlet b = 2.5\nlet c = true\nlet d = false\nlet e = nil\nlet f = \"hi\""
        val expected = "(let a 1)\n(let b 2.5)\n(let c true)\n(let d false)\n(let e nil)\n(let f \"hi\")"
        assertEquals(expected, ast(src))
    }

    @Test
    fun expressionsContinueAcrossLines() {
        assertEquals("(let x (+ 1 2))", ast("let x = 1 +\n  2"))
        assertEquals("(let xs (list 1 2))", ast("let xs = [\n  1,\n  2\n]"))
        assertEquals("(expr (call f 1 2))", ast("f(\n  1,\n  2\n)"))
    }

    // ---- statements -------------------------------------------------------------------------

    @Test
    fun assignments() {
        assertEquals("(set x 2)", ast("x = 2"))
        assertEquals("(set+ x 1)", ast("x += 1"))
        assertEquals("(set- x 2)", ast("x -= 2"))
        assertEquals("(set (index xs 0) 5)", ast("xs[0] = 5"))
    }

    @Test
    fun ifElifElse() {
        val src = "if a then\n  print(1)\nelif b then\n  print(2)\nelse\n  print(3)\nend"
        assertEquals(
            "(if a [(expr (call print 1))] elif b [(expr (call print 2))] else [(expr (call print 3))])",
            ast(src),
        )
    }

    @Test
    fun singleLineIf() {
        assertEquals("(if (< n 2) [(return n)])", ast("if n < 2 then return n end"))
    }

    @Test
    fun whileLoop() {
        assertEquals("(while (< i 3) [(set+ i 1)])", ast("while i < 3 do\n  i += 1\nend"))
    }

    @Test
    fun forLoops() {
        assertEquals("(for x in xs [(expr (call print x))])", ast("for x in xs do print(x) end"))
        assertEquals("(for i from 1 to 10 [(break)])", ast("for i from 1 to 10 do break end"))
        assertEquals("(for i from 1 to 10 step 2 [(continue)])", ast("for i from 1 to 10 step 2 do continue end"))
    }

    @Test
    fun repeatLoop() {
        assertEquals("(repeat 3 [(expr (call tick))])", ast("repeat 3 times\n  tick()\nend"))
    }

    @Test
    fun functions() {
        assertEquals("(func add (a b) [(return (+ a b))])", ast("func add(a, b)\n  return a + b\nend"))
        assertEquals("(func f () [])", ast("func f()\nend"))
        assertEquals("(func f () [(return)])", ast("func f()\n  return\nend"))
    }

    @Test
    fun nestedBlocksAndBlankLinesAndComments() {
        val src =
            """
            # sum of evens
            func solve(xs)
              let total = 0

              for x in xs do
                if x % 2 == 0 then   # even?
                  total += x
                end
              end
              return total
            end
            """.trimIndent()
        assertEquals(
            "(func solve (xs) [(let total 0) " +
                "(for x in xs [(if (== (% x 2) 0) [(set+ total x)])]) (return total)])",
            ast(src),
        )
    }

    @Test
    fun emptyProgram() {
        assertEquals("", ast(""))
        assertEquals("", ast("# nothing here\n\n"))
    }

    // ---- errors and recovery ----------------------------------------------------------------

    @Test
    fun missingEndNamesTheOpeningLine() {
        val result = Parser.parse("if x then\n  print(1)\n")
        assertEquals(listOf(ErrorCode.E_MISSING_END), result.errors.map { it.code })
        assertEquals(Span(1, 1, 2), result.errors.single().span)
        assertEquals("1", result.errors.single().args["line"])
        assertEquals("if", result.errors.single().args["keyword"])
    }

    @Test
    fun everyUnclosedBlockIsReported() {
        assertEquals(
            listOf("E_MISSING_END 1:1", "E_MISSING_END 2:2"),
            errors("while a do\n if b then\n print(1)\n"),
        )
    }

    @Test
    fun strayEnd() {
        assertEquals(listOf("E_STRAY_BLOCK_KEYWORD 1:1"), errors("end"))
        assertEquals(listOf("E_STRAY_BLOCK_KEYWORD 1:1"), errors("else"))
    }

    @Test
    fun assignmentInsteadOfComparison() {
        assertEquals(listOf("E_ASSIGN_IN_CONDITION 1:6"), errors("if x = 1 then\nend"))
        assertEquals(listOf("E_ASSIGN_IN_CONDITION 1:9"), errors("while x = 1 do\nend"))
    }

    @Test
    fun headerErrorDoesNotBreakBlockStructure() {
        // Only the real mistake is reported; the `end` is still matched with its `if`.
        assertEquals(
            listOf("E_ASSIGN_IN_CONDITION 2:8"),
            errors("func f(n)\n  if n = 1 then\n    return 1\n  end\nend"),
        )
        assertEquals(listOf("E_UNEXPECTED_TOKEN 1:12"), errors("for i in 1 2 do\nend"))
    }

    @Test
    fun missingThenIsReportedWithWhatWasExpected() {
        val error = Parser.parse("if x\n  print(1)\nend").errors.single()
        assertEquals(ErrorCode.E_UNEXPECTED_TOKEN, error.code)
        assertEquals("then", error.args["expected"])
        assertEquals("end of line", error.args["found"])
    }

    @Test
    fun chainedComparison() {
        assertEquals(listOf("E_CHAINED_COMPARISON 1:15"), errors("let a = 1 < 2 < 3"))
    }

    @Test
    fun invalidAssignmentTarget() {
        assertEquals(listOf("E_BAD_ASSIGN_TARGET 1:1"), errors("f(x) = 3"))
        assertEquals(listOf("E_BAD_ASSIGN_TARGET 1:1"), errors("1 += 3"))
    }

    @Test
    fun twoStatementsOnOneLine() {
        val error = Parser.parse("let a = 1 let b = 2").errors.single()
        assertEquals(ErrorCode.E_UNEXPECTED_TOKEN, error.code)
        assertEquals(Span(1, 11, 3), error.span)
        assertEquals("end of line", error.args["expected"])
        assertEquals("let", error.args["found"])
    }

    @Test
    fun reservedWordUsedAsName() {
        val error = Parser.parse("let step = 1").errors.single()
        assertEquals(ErrorCode.E_EXPECTED_NAME, error.code)
        assertEquals("reserved", error.args["reason"])
        assertEquals(Span(1, 5, 4), error.span)
    }

    @Test
    fun missingExpression() {
        val error = Parser.parse("let x = ").errors.single()
        assertEquals(ErrorCode.E_EXPECTED_EXPRESSION, error.code)
        assertEquals("end of line", error.args["found"])
    }

    @Test
    fun functionsMustBeTopLevel() {
        assertEquals(listOf("E_FUNC_NOT_TOP_LEVEL 2:2"), errors("if true then\n func f()\n end\nend"))
    }

    @Test
    fun parserKeepsGoingAfterAnError() {
        val result = Parser.parse("let = 5\nlet y = 2")
        assertEquals(listOf("E_EXPECTED_NAME 1:5"), result.errors.map { "${it.code} ${it.span.line}:${it.span.col}" })
        assertEquals("(let y 2)", AstPrinter.print(result.program))
    }

    @Test
    fun lexerAndParserErrorsAreMergedInSourceOrder() {
        assertEquals(
            listOf("E_UNEXPECTED_CHAR 1:11", "E_EXPECTED_NAME 2:5"),
            errors("let a = 1 @\nlet = 3"),
        )
    }

    @Test
    fun garbageNeverThrows() {
        val inputs =
            listOf("(((", ")))", "[", "{\"a\"", "if", "for", "func", "let", "\"", "a[", "1 +", "end end end", "@@@")
        for (src in inputs) {
            val result = Parser.parse(src)
            assertTrue(result.errors.isNotEmpty(), "expected errors for <$src>")
        }
    }
}
