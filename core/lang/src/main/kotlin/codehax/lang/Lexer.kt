package codehax.lang

data class LexResult(val tokens: List<Token>, val errors: List<HaxError>)

/**
 * Turns source text into tokens.
 *
 * Statements end at a newline, so NEWLINE tokens are real tokens, except that they are
 * dropped (a) inside (), [] and {}, (b) after an operator or comma that expects more, and
 * (c) when they would repeat or lead the file.
 *
 * Rule (a) must not apply inside a block that sits within brackets, for example the body of
 * a multi-line lambda passed as an argument: `map(xs, fn(x) ... end)`. So the lexer keeps a stack
 * of open brackets and open blocks (`if`, `while`, `for`, `repeat`, `func`, `try`, `class`,
 * `interface`, `init`, `record`, `enum`, block-style `fn`, each closed by `end`), and newlines are dropped only while a bracket is innermost.
 */
class Lexer(
    private val source: String,
    private val keywords: Map<String, TokenType> = Keywords.english,
    private val file: String = "",
) {
    private var pos = 0
    private var line = 1
    private var col = 1
    private var inInterface = false
    private val open = ArrayList<Boolean>() // true = bracket, false = block
    private val tokens = mutableListOf<Token>()
    private val errors = mutableListOf<HaxError>()

    fun lex(): LexResult {
        while (!atEnd()) scanToken()
        val last = tokens.lastOrNull()
        if (last != null && last.type != TokenType.NEWLINE) {
            tokens += Token(TokenType.NEWLINE, "\n", at(line, col, 0))
        }
        tokens += Token(TokenType.EOF, "", at(line, col, 0))
        return LexResult(tokens, errors)
    }

    private fun at(
        line: Int,
        col: Int,
        length: Int = 1,
    ) = Span(line, col, length, file)

    private fun atEnd() = pos >= source.length

    private fun peek(offset: Int = 0): Char = source.getOrElse(pos + offset) { '\u0000' }

    private fun advance(): Char {
        val c = source[pos++]
        if (c == '\n') {
            line++
            col = 1
        } else {
            col++
        }
        return c
    }

    private fun match(expected: Char): Boolean {
        if (peek() != expected) return false
        advance()
        return true
    }

    private fun add(
        type: TokenType,
        text: String,
        span: Span,
        value: Any? = null,
    ) {
        tokens += Token(type, text, span, value)
    }

    private fun scanToken() {
        val c = peek()
        when {
            c == ' ' || c == '\t' || c == '\r' -> advance()
            c == '\n' -> newline()
            c == '#' -> while (!atEnd() && peek() != '\n') advance()
            c.isDigit() -> number()
            c.isLetter() || c == '_' -> word()
            c == '"' -> string()
            else -> symbol()
        }
    }

    private fun newline() {
        val span = at(line, col)
        advance()
        val last = tokens.lastOrNull() ?: return
        val insideBracket = open.lastOrNull() == true
        if (insideBracket || last.type == TokenType.NEWLINE) return
        if (last.type in CONTINUATION && !endsGenericType()) return
        add(TokenType.NEWLINE, "\n", span)
    }

    /** True when the last token is the `>` closing an annotation such as `: list<number>`. */
    private fun endsGenericType(): Boolean {
        if (tokens.last().type != TokenType.GT) return false
        var i = tokens.lastIndex
        var sawOpening = false
        while (i >= 0 && tokens[i].type in TYPE_TOKENS) {
            if (tokens[i].type == TokenType.LT) sawOpening = true
            i--
        }
        return sawOpening && tokens.getOrNull(i)?.type == TokenType.COLON
    }

    private fun openBracket() {
        open.add(true)
    }

    /** Closes the innermost bracket, together with any blocks left open inside it. */
    private fun closeBracket() {
        val at = open.lastIndexOf(true)
        if (at >= 0) while (open.size > at) open.removeAt(open.size - 1)
    }

    private fun closeBlock() {
        if (open.lastOrNull() == false) open.removeAt(open.size - 1)
    }

    /** True when the `fn` just read is `fn(params) -> expression`, which has no `end`. */
    private fun isArrowLambda(): Boolean {
        var i = pos
        while (i < source.length && (source[i] == ' ' || source[i] == '\t')) i++
        if (i >= source.length || source[i] != '(') return false
        val close = source.indexOf(')', i)
        if (close < 0) return false
        i = close + 1
        while (i < source.length && (source[i] == ' ' || source[i] == '\t')) i++
        return source.startsWith("->", i)
    }

    private fun number() {
        val startLine = line
        val startCol = col
        val start = pos
        while (peek().isDigit()) advance()
        var isFloat = false
        if (peek() == '.' && peek(1).isDigit()) {
            isFloat = true
            advance()
            while (peek().isDigit()) advance()
        }
        val text = source.substring(start, pos)
        val span = at(startLine, startCol, text.length)
        val value: Any =
            if (isFloat) {
                text.toDouble()
            } else {
                text.toLongOrNull() ?: run {
                    errors += HaxError(ErrorCode.E_NUMBER_TOO_BIG, span, mapOf("text" to text))
                    0L
                }
            }
        add(TokenType.NUMBER, text, span, value)
    }

    private fun word() {
        val startCol = col
        val start = pos
        while (peek().isLetterOrDigit() || peek() == '_') advance()
        val text = source.substring(start, pos)
        val type = keywords[text] ?: TokenType.IDENT
        when {
            type == TokenType.FUNC && inInterface -> Unit
            type in BLOCK_OPENERS || startsDeclaration(text) -> open.add(false)
            // `super.init(...)` is a call, not the start of a constructor.
            type == TokenType.INIT && tokens.lastOrNull()?.type != TokenType.DOT -> open.add(false)
            type == TokenType.FN && !isArrowLambda() -> open.add(false)
            type == TokenType.END -> {
                closeBlock()
                inInterface = false
            }
        }
        if (type == TokenType.INTERFACE) inInterface = true
        add(type, text, at(line, startCol, text.length))
    }

    /** True when [word], just read, is `record` or `enum` declaring a type. See [Keywords.contextual]. */
    private fun startsDeclaration(word: String): Boolean {
        if (word !in Keywords.contextual) return false
        if (tokens.isNotEmpty() && tokens.last().type != TokenType.NEWLINE) return false
        var next = pos
        while (next < source.length && (source[next] == ' ' || source[next] == '\t')) next++
        return next > pos && next < source.length && (source[next].isLetter() || source[next] == '_')
    }

    private fun string() {
        val startLine = line
        val startCol = col
        val start = pos
        advance() // opening quote
        val sb = StringBuilder()
        var closed = false
        while (!atEnd() && peek() != '\n') {
            val c = advance()
            if (c == '"') {
                closed = true
                break
            }
            if (c == '\\') {
                if (atEnd() || peek() == '\n') break
                val escapeCol = col - 1
                when (val e = advance()) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    else -> {
                        errors +=
                            HaxError(
                                ErrorCode.E_BAD_ESCAPE,
                                at(line, escapeCol, 2),
                                mapOf("char" to e.toString()),
                            )
                        sb.append(e)
                    }
                }
            } else {
                sb.append(c)
            }
        }
        val text = source.substring(start, pos)
        val span = at(startLine, startCol, text.length)
        if (!closed) errors += HaxError(ErrorCode.E_UNTERMINATED_STRING, span)
        add(TokenType.STRING, text, span, sb.toString())
    }

    private fun symbol() {
        val span = at(line, col)
        val c = advance()
        val type: TokenType? =
            when (c) {
                '+' -> if (match('=')) TokenType.PLUSEQ else TokenType.PLUS
                '-' ->
                    when {
                        match('=') -> TokenType.MINUSEQ
                        match('>') -> TokenType.ARROW
                        else -> TokenType.MINUS
                    }
                '*' -> if (match('*')) TokenType.STARSTAR else TokenType.STAR
                '/' -> if (match('/')) TokenType.SLASHSLASH else TokenType.SLASH
                '%' -> TokenType.PERCENT
                '=' -> if (match('=')) TokenType.EQ else TokenType.ASSIGN
                '!' -> if (match('=')) TokenType.NEQ else null
                '<' -> if (match('=')) TokenType.LE else TokenType.LT
                '>' -> if (match('=')) TokenType.GE else TokenType.GT
                '(' -> TokenType.LPAREN.also { openBracket() }
                '[' -> TokenType.LBRACKET.also { openBracket() }
                '{' -> TokenType.LBRACE.also { openBracket() }
                ')' -> TokenType.RPAREN.also { closeBracket() }
                ']' -> TokenType.RBRACKET.also { closeBracket() }
                '}' -> TokenType.RBRACE.also { closeBracket() }
                ',' -> TokenType.COMMA
                ':' -> TokenType.COLON
                '.' -> TokenType.DOT
                else -> null
            }
        if (type == null) {
            errors += HaxError(ErrorCode.E_UNEXPECTED_CHAR, span, mapOf("char" to c.toString()))
            return
        }
        val text = source.substring(pos - (col - span.col), pos)
        add(type, text, at(span.line, span.col, text.length))
    }

    private companion object {
        /** Keywords that start a block closed by `end`. (`fn` is handled separately: arrow form has no `end`.) */
        val BLOCK_OPENERS =
            setOf(
                TokenType.IF,
                TokenType.WHILE,
                TokenType.FOR,
                TokenType.REPEAT,
                TokenType.FUNC,
                TokenType.TRY,
                TokenType.TEST,
                TokenType.CLASS,
                TokenType.INTERFACE,
            )

        /** What can appear between the `:` and the end of a type such as `list<map<text, number>>`. */
        val TYPE_TOKENS = setOf(TokenType.IDENT, TokenType.LT, TokenType.GT, TokenType.COMMA)

        /** A line ending in one of these continues on the next line. */
        val CONTINUATION =
            setOf(
                TokenType.PLUS,
                TokenType.MINUS,
                TokenType.STAR,
                TokenType.SLASH,
                TokenType.SLASHSLASH,
                TokenType.PERCENT,
                TokenType.STARSTAR,
                TokenType.EQ,
                TokenType.NEQ,
                TokenType.LT,
                TokenType.LE,
                TokenType.GT,
                TokenType.GE,
                TokenType.ASSIGN,
                TokenType.PLUSEQ,
                TokenType.MINUSEQ,
                TokenType.AND,
                TokenType.OR,
                TokenType.NOT,
                TokenType.COMMA,
                TokenType.DOT,
                TokenType.ARROW,
            )
    }
}
