package codehax.lang

import codehax.lang.TokenType.ARROW
import codehax.lang.TokenType.ASSIGN
import codehax.lang.TokenType.COMMA
import codehax.lang.TokenType.EOF
import codehax.lang.TokenType.IDENT
import codehax.lang.TokenType.LBRACKET
import codehax.lang.TokenType.LET
import codehax.lang.TokenType.NEWLINE
import codehax.lang.TokenType.NUMBER
import codehax.lang.TokenType.PLUS
import codehax.lang.TokenType.RBRACKET
import kotlin.test.Test
import kotlin.test.assertEquals

class LexerTest {
    private fun types(src: String) = Lexer(src).lex().tokens.map { it.type }

    private fun errors(src: String) = Lexer(src).lex().errors.map { "${it.code} ${it.span.line}:${it.span.col}" }

    @Test
    fun simpleStatement() {
        assertEquals(listOf(LET, IDENT, ASSIGN, NUMBER, NEWLINE, EOF), types("let x = 1"))
    }

    @Test
    fun emptyInputIsJustEof() {
        assertEquals(listOf(EOF), types(""))
        assertEquals(listOf(EOF), types("# only a comment\n\n"))
    }

    @Test
    fun newlinesAreIgnoredInsideBrackets() {
        assertEquals(
            listOf(LBRACKET, NUMBER, COMMA, NUMBER, RBRACKET, NEWLINE, EOF),
            types("[1,\n2]\n"),
        )
    }

    @Test
    fun newlinesStayMeaningfulInsideABlockThatSitsInsideBrackets() {
        // The block lambda's three lines are separate statements even though the call's `(` is still open.
        val src = "map(xs, fn(x)\n  let y = 1\n  return y\nend)"
        val newlines = Lexer(src).lex().tokens.count { it.type == NEWLINE }
        assertEquals(4, newlines) // after `fn(x)`, after `let y = 1`, after `return y`, and the final one
    }

    @Test
    fun arrowLambdaInsideBracketsKeepsTheLineContinuation() {
        val newlines = Lexer("map(xs, fn(x) -> x\n)").lex().tokens.count { it.type == NEWLINE }
        assertEquals(1, newlines) // only the final one
    }

    @Test
    fun lineEndingInOperatorContinues() {
        assertEquals(
            listOf(IDENT, ASSIGN, NUMBER, PLUS, NUMBER, NEWLINE, EOF),
            types("x = 1 +\n 2"),
        )
    }

    @Test
    fun blankLinesAndCommentsCollapse() {
        assertEquals(
            listOf(LET, IDENT, ASSIGN, NUMBER, NEWLINE, LET, IDENT, ASSIGN, NUMBER, NEWLINE, EOF),
            types("# c\n\nlet a = 1 # t\n\n\nlet b = 2"),
        )
    }

    @Test
    fun multiCharacterOperators() {
        val src = "a ** b // c != d <= e >= f == g += h -= i -> j"
        val ops = Lexer(src).lex().tokens.filter { it.type != IDENT && it.type != NEWLINE && it.type != EOF }
        assertEquals(
            listOf("**", "//", "!=", "<=", ">=", "==", "+=", "-=", "->"),
            ops.map { it.text },
        )
        assertEquals(ARROW, ops.last().type)
    }

    @Test
    fun numbersKeepTheirKind() {
        val tokens = Lexer("7 3.14").lex().tokens
        assertEquals(7L, tokens[0].value)
        assertEquals(3.14, tokens[1].value)
    }

    @Test
    fun stringEscapesAreDecoded() {
        val token = Lexer("\"a\\nb\\t\\\"c\\\\\"").lex().tokens.first()
        assertEquals("a\nb\t\"c\\", token.value)
    }

    @Test
    fun positionsAreOneBased() {
        val tokens = Lexer("let x\n  y").lex().tokens
        val y = tokens.first { it.text == "y" }
        assertEquals(Span(2, 3, 1), y.span)
    }

    @Test
    fun keywordsAreRecognisedButPrefixesAreNames() {
        assertEquals(listOf(IDENT, IDENT, NEWLINE, EOF), types("ending iffy"))
    }

    @Test
    fun unicodeIdentifiersAreAllowed() {
        assertEquals(listOf(IDENT, NEWLINE, EOF), types("año"))
    }

    @Test
    fun reportsUnterminatedString() {
        assertEquals(listOf("E_UNTERMINATED_STRING 1:9"), errors("let s = \"abc\nlet t = 1"))
    }

    @Test
    fun reportsUnexpectedCharacterAndKeepsGoing() {
        assertEquals(listOf("E_UNEXPECTED_CHAR 1:11"), errors("let x = 1 @"))
        assertEquals(listOf("E_UNEXPECTED_CHAR 1:3"), errors("a ! b"))
    }

    @Test
    fun reportsBadEscape() {
        assertEquals(listOf("E_BAD_ESCAPE 1:11"), errors("let s = \"a\\qb\""))
    }

    @Test
    fun reportsNumberTooBig() {
        assertEquals(listOf("E_NUMBER_TOO_BIG 1:9"), errors("let x = 99999999999999999999"))
    }
}
