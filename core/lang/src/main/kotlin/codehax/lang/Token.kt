package codehax.lang

enum class TokenType {
    // Literals and names
    NUMBER, STRING, IDENT,

    // Keywords
    LET, FUNC, RETURN, IF, THEN, ELIF, ELSE, END, WHILE, DO, FOR, IN, FROM, TO, STEP,
    REPEAT, TIMES, BREAK, CONTINUE, AND, OR, NOT, TRUE, FALSE, NIL,
    CLASS, INTERFACE, EXTENDS, IMPLEMENTS, PRIVATE, INIT, SELF, SUPER,
    TRY, CATCH, FINALLY, THROW, FN, TEST, IMPORT,

    // Operators and punctuation
    PLUS, MINUS, STAR, SLASH, SLASHSLASH, PERCENT, STARSTAR,
    EQ, NEQ, LT, LE, GT, GE,
    ASSIGN, PLUSEQ, MINUSEQ,
    LPAREN, RPAREN, LBRACKET, RBRACKET, LBRACE, RBRACE,
    COMMA, COLON, DOT, ARROW,

    // Structure
    NEWLINE, EOF,
}

/**
 * @property text the source text of the token (the keyword, the identifier, ...)
 * @property value the decoded value: [Long] or [Double] for numbers, [String] for text, otherwise null
 */
data class Token(
    val type: TokenType,
    val text: String,
    val span: Span,
    val value: Any? = null,
) {
    /** How the token is named in error messages. */
    fun describe(): String =
        when (type) {
            TokenType.NEWLINE -> "end of line"
            TokenType.EOF -> "end of file"
            else -> text
        }
}

/**
 * Keyword lookup is table-driven so that keyword aliases (for example Spanish) can be added
 * later by supplying a different table, without touching the grammar.
 */
object Keywords {
    val english: Map<String, TokenType> =
        mapOf(
            "let" to TokenType.LET,
            "func" to TokenType.FUNC,
            "return" to TokenType.RETURN,
            "if" to TokenType.IF,
            "then" to TokenType.THEN,
            "elif" to TokenType.ELIF,
            "else" to TokenType.ELSE,
            "end" to TokenType.END,
            "while" to TokenType.WHILE,
            "do" to TokenType.DO,
            "for" to TokenType.FOR,
            "in" to TokenType.IN,
            "from" to TokenType.FROM,
            "to" to TokenType.TO,
            "step" to TokenType.STEP,
            "repeat" to TokenType.REPEAT,
            "times" to TokenType.TIMES,
            "break" to TokenType.BREAK,
            "continue" to TokenType.CONTINUE,
            "and" to TokenType.AND,
            "or" to TokenType.OR,
            "not" to TokenType.NOT,
            "true" to TokenType.TRUE,
            "false" to TokenType.FALSE,
            "nil" to TokenType.NIL,
            "class" to TokenType.CLASS,
            "interface" to TokenType.INTERFACE,
            "extends" to TokenType.EXTENDS,
            "implements" to TokenType.IMPLEMENTS,
            "private" to TokenType.PRIVATE,
            "init" to TokenType.INIT,
            "self" to TokenType.SELF,
            "super" to TokenType.SUPER,
            "try" to TokenType.TRY,
            "catch" to TokenType.CATCH,
            "finally" to TokenType.FINALLY,
            "throw" to TokenType.THROW,
            "fn" to TokenType.FN,
            "test" to TokenType.TEST,
            "import" to TokenType.IMPORT,
        )

    /**
     * Words that start a declaration only at the start of a line with a name after them, so that
     * programs can still call a variable or a method `record` or `enum`.
     */
    const val RECORD = "record"
    const val ENUM = "enum"

    /** `module name`, only as the first line of a file. */
    const val MODULE = "module"

    /** `task f()` and `await t`: words of their own only with a name right after them. */
    const val TASK = "task"
    const val AWAIT = "await"
    val contextual: Set<String> = setOf(RECORD, ENUM, MODULE, TASK, AWAIT)

    /** True for tokens that are reserved words (used for friendlier "pick another name" errors). */
    fun isKeyword(type: TokenType): Boolean = english.containsValue(type)
}
