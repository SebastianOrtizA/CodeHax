package codehax.analysis

import codehax.lang.Binary
import codehax.lang.BinaryOp
import codehax.lang.ClassDecl
import codehax.lang.ForIn
import codehax.lang.ForRange
import codehax.lang.FuncDecl
import codehax.lang.If
import codehax.lang.Lexer
import codehax.lang.Node
import codehax.lang.Program
import codehax.lang.Repeat
import codehax.lang.SourceFile
import codehax.lang.TokenType
import codehax.lang.Try
import codehax.lang.While

/** Numbers about code, measured without running it. */
object Metrics {
    /** How big [files] are: every token except line breaks, so layout and comments are free. */
    fun tokens(files: List<SourceFile>): Int =
        files.sumOf { file ->
            Lexer(file.source, file = file.name)
                .lex()
                .tokens
                .count { it.type != TokenType.NEWLINE && it.type != TokenType.EOF }
        }

    /**
     * The size of [files] when they import tools: each tool in [prices] costs its price once, however
     * it is brought in, and its `import` lines are part of that price.
     */
    fun size(
        files: List<SourceFile>,
        prices: Map<String, Int>,
    ): Int {
        if (prices.isEmpty()) return tokens(files)
        val imported = mutableSetOf<String>()
        var importTokens = 0
        files.forEach { file ->
            Lexer(file.source, file = file.name).lex().tokens.zipWithNext().forEach { (keyword, name) ->
                if (keyword.type == TokenType.IMPORT && name.text in prices) {
                    imported += name.text
                    importTokens += 2
                }
            }
        }
        return tokens(files) - importTokens + imported.sumOf { prices.getValue(it) }
    }

    /** Lines of the body that hold code; the lines with the header and `end` do not count. */
    internal fun lines(function: FuncDecl): Int =
        function.body
            .asSequence()
            .flatMap { it.walk() }
            .map { it.span.line }
            .distinct()
            .count()

    /** Cyclomatic complexity: one path through the function, plus one for each way to branch. */
    internal fun complexity(function: FuncDecl): Int =
        1 +
            function.body
                .asSequence()
                .flatMap { it.walk() }
                .sumOf(::branches)

    private fun branches(node: Node): Int =
        when (node) {
            is If -> node.branches.size
            is While, is ForIn, is ForRange, is Repeat -> 1
            is Try -> if (node.catchBody == null) 0 else 1
            is Binary -> if (node.op == BinaryOp.AND || node.op == BinaryOp.OR) 1 else 0
            else -> 0
        }

    /** Every function, method and constructor, with the name the player knows it by. */
    internal fun functions(program: Program): List<Pair<String, FuncDecl>> =
        program.body.flatMap { stmt ->
            when (stmt) {
                is FuncDecl -> listOf(stmt.name to stmt)
                is ClassDecl ->
                    listOfNotNull(stmt.init?.let { "${stmt.name}.init" to it }) +
                        stmt.methods.map { "${stmt.name}.${it.function.name}" to it.function }
                else -> emptyList()
            }
        }
}
