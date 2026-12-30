package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.lang.Lexer
import codehax.lang.Parser
import codehax.lang.Token
import codehax.lang.TokenType

// Block mode draws the code as blocks and edits the code itself, so there is only ever one program.
// Each line is one block.

enum class BlockKind {
    STATEMENT,

    /** Opens a block that an `end` closes. */
    HEAD,

    /** `else` or `elif`. */
    BRANCH,
    END,

    /** A line that is only a comment. */
    NOTE,
}

sealed interface Part {
    data class Words(val text: String) : Part

    /** Something the player fills in: [text] is at [start] until [end] of the code, and empty for a blank. */
    data class Gap(val start: Int, val end: Int, val text: String) : Part
}

data class Block(
    /** From 0. */
    val line: Int,
    val depth: Int,
    val kind: BlockKind,
    val parts: List<Part>,
    /** The line of the head this belongs to: its own for anything but `end`, `else` and `elif`. */
    val owner: Int,
    /** The last line that goes with this one. */
    val last: Int = line,
    /** Part of the function the tests call, which stays. */
    val fixed: Boolean = false,
) {
    val gaps: List<Part.Gap> get() = parts.filterIsInstance<Part.Gap>()

    /** Something that can be moved past another. */
    val movable: Boolean get() = !fixed && (kind == BlockKind.HEAD || kind == BlockKind.STATEMENT)
}

/** True when [code] can be read, blanks aside: what it takes to go over to blocks. */
fun readable(code: String): Boolean = Parser.parse(code.replace(BLANK, 'x')).errors.isEmpty()

/**
 * The code as blocks, or null when its `end`s do not match its blocks. A half-typed gap does not stop it.
 *
 * @param fixed the name of the function the tests call
 */
fun blocksOf(
    code: String,
    fixed: String? = null,
): List<Block>? {
    val blocks = mutableListOf<Block>()
    // Places in [blocks] of the heads still open.
    val open = ArrayDeque<Int>()
    var offset = 0
    code.split('\n').forEachIndexed { i, line ->
        val start = offset
        offset += line.length + 1
        if (line.isBlank()) return@forEachIndexed
        val bare = bare(line)
        val head = open.lastOrNull()?.let(blocks::get)
        when {
            bare.isEmpty() ->
                blocks += Block(i, open.size, BlockKind.NOTE, listOf(Part.Words(line.trim())), i)
            bare == "end" -> {
                val at = open.removeLastOrNull() ?: return null
                blocks[at] = blocks[at].copy(last = i)
                val opener = blocks[at]
                blocks +=
                    Block(i, open.size, BlockKind.END, parts(line, start), opener.line, fixed = opener.fixed)
            }
            bare == "else" || bare.startsWith("elif ") -> {
                if (head == null) return null
                blocks += Block(i, open.size - 1, BlockKind.BRANCH, parts(line, start), head.line)
            }
            opensBlock(line) -> {
                open.addLast(blocks.size)
                val stays = fixed != null && Regex("""^func\s+${Regex.escape(fixed)}\s*\(""").containsMatchIn(bare)
                blocks +=
                    Block(i, open.size - 1, BlockKind.HEAD, parts(line, start, stays), i, fixed = stays)
            }
            else -> blocks += Block(i, open.size, BlockKind.STATEMENT, parts(line, start), i)
        }
    }
    return blocks.takeIf { open.isEmpty() }
}

/** Splits one line into the words that stay and the gaps that can be filled. [at] is where it starts. */
private fun parts(
    line: String,
    at: Int,
    fixed: Boolean = false,
): List<Part> {
    val comment = highlight(line).firstOrNull { it.kind == SpanKind.COMMENT }?.start
    val end = line.substring(0, comment ?: line.length).trimEnd().length
    val begin = line.length - line.trimStart().length
    val tokens =
        Lexer(line.substring(0, end).replace(BLANK, 'x'))
            .lex()
            .tokens
            .filter { it.type != TokenType.NEWLINE && it.type != TokenType.EOF }
    val result = Splitter(line, at, end, tokens).split(begin, fixed)
    return if (comment == null) result else result + Part.Words(line.substring(comment))
}

private class Splitter(
    private val line: String,
    private val at: Int,
    private val end: Int,
    private val tokens: List<Token>,
) {
    private val Token.from get() = span.col - 1
    private val Token.to get() = from + text.length

    private fun words(
        from: Int,
        to: Int,
    ) = Part.Words(line.substring(from, to).trim())

    private fun gap(
        from: Int,
        to: Int,
    ): Part.Gap {
        var start = from
        var stop = maxOf(from, to)
        while (start < stop && line[start] == ' ') start++
        while (stop > start && line[stop - 1] == ' ') stop--
        val text = line.substring(start, stop)
        return Part.Gap(at + start, at + stop, if (text == BLANK.toString()) "" else text)
    }

    /** The first of [types] outside any brackets, at or after [from]. */
    private fun find(
        vararg types: TokenType,
        from: Int = 0,
    ): Token? {
        var depth = 0
        for (token in tokens) {
            when (token.type) {
                TokenType.LPAREN, TokenType.LBRACKET, TokenType.LBRACE -> depth++
                TokenType.RPAREN, TokenType.RBRACKET, TokenType.RBRACE -> depth--
                else -> if (depth == 0 && token.from >= from && token.type in types) return token
            }
        }
        return null
    }

    fun split(
        begin: Int,
        fixed: Boolean,
    ): List<Part> {
        val first = tokens.firstOrNull() ?: return listOf(gap(begin, end))
        val whole = words(begin, end)
        return when (first.type) {
            TokenType.IF, TokenType.ELIF -> between(first, "then")
            TokenType.WHILE -> between(first, "do")
            TokenType.REPEAT -> between(first, "times")
            TokenType.FOR -> loop(first)
            TokenType.FUNC -> if (fixed) listOf(whole) else function(first)
            TokenType.LET -> assignment(first.to, listOf(words(begin, first.to)))
            TokenType.RETURN ->
                if (tokens.size == 1) listOf(whole) else listOf(words(begin, first.to), gap(first.to, end))
            TokenType.ELSE, TokenType.END, TokenType.BREAK, TokenType.CONTINUE -> listOf(whole)
            TokenType.IMPORT -> listOf(whole)
            else -> call(first) ?: assignment(begin, emptyList())
        }
    }

    /**
     * Where [closer] starts when the line ends with it. Read from the text, not the tokens: a quote or
     * a bracket still being typed in the gap before it would take the closer with it.
     */
    private fun closing(closer: String): Int? {
        val from = end - closer.length
        if (from < 0 || !line.startsWith(closer, from)) return null
        val apart = !closer.first().isLetter() || (from > 0 && !line[from - 1].isLetterOrDigit())
        return from.takeIf { apart }
    }

    /** `word gap closer`, as in `if x then`. */
    private fun between(
        first: Token,
        closer: String,
    ): List<Part> {
        val from = closing(closer)
        return listOfNotNull(
            Part.Words(first.text),
            gap(first.to, from ?: end),
            from?.let { words(it, end) },
        )
    }

    private fun loop(first: Token): List<Part> {
        val parts = mutableListOf<Part>(Part.Words(first.text))
        var from = first.to
        val closer = closing("do")
        // Reserved words, so they divide the line even after a bracket that is not closed yet.
        val stops = setOf(TokenType.IN, TokenType.FROM, TokenType.TO, TokenType.STEP)
        while (true) {
            val next = tokens.firstOrNull { it.from >= from && it.type in stops }
            parts += gap(from, next?.from ?: closer ?: end)
            if (next == null) return if (closer == null) parts else parts + words(closer, end)
            parts += Part.Words(next.text)
            from = next.to
        }
    }

    private fun function(first: Token): List<Part> {
        val opening = find(TokenType.LPAREN) ?: tokens.firstOrNull { it.type == TokenType.LPAREN }
        val closing = tokens.lastOrNull { it.type == TokenType.RPAREN }
        if (opening == null || closing == null) return listOf(words(first.from, end))
        return listOf(
            Part.Words(first.text),
            gap(first.to, opening.from),
            Part.Words("("),
            gap(opening.to, closing.from),
            words(closing.from, end),
        )
    }

    /** `print(...)`, the only call with a shape of its own. */
    private fun call(first: Token): List<Part>? {
        if (first.text != "print" || tokens.getOrNull(1)?.type != TokenType.LPAREN) return null
        val last = closing(")") ?: return null
        return listOf(Part.Words("print("), gap(tokens[1].to, last), Part.Words(")"))
    }

    /** `name = value` and the like; anything else is one gap. */
    private fun assignment(
        from: Int,
        before: List<Part>,
    ): List<Part> {
        val sign = find(TokenType.ASSIGN, TokenType.PLUSEQ, TokenType.MINUSEQ) ?: return before + gap(from, end)
        return before + gap(from, sign.from) + Part.Words(sign.text) + gap(sign.to, end)
    }
}

/** The shapes of the blocks that can be added, by the key that adds them. */
private val SHAPES =
    mapOf(
        "let" to "let ▢ = ▢",
        "set" to "▢ = ▢",
        "add" to "▢ += ▢",
        "print" to "print(▢)",
        "return" to "return ▢",
        "if" to "if ▢ then\nend",
        "for" to "for ▢ in ▢ do\nend",
        "from" to "for ▢ from ▢ to ▢ do\nend",
        "while" to "while ▢ do\nend",
        "repeat" to "repeat ▢ times\nend",
        "func" to "func ▢(▢)\nend",
        "break" to "break",
        "continue" to "continue",
        "call" to "▢",
    )

private fun indent(depth: Int) = "  ".repeat(depth)

/** Line number, from 0, that the cursor is on. */
val TextFieldValue.cursorLine: Int get() = text.take(selection.min).count { it == '\n' }

/** The block the cursor is on, or the one before a cursor on an empty line. */
fun List<Block>.at(line: Int): Block? = lastOrNull { it.line <= line }

/** The cursor at the end of a line. */
fun TextFieldValue.onLine(line: Int): TextFieldValue {
    val lines = text.split('\n')
    val row = line.coerceIn(lines.indices)
    return copy(selection = TextRange(lines.take(row).sumOf { it.length + 1 } + lines[row].length))
}

private fun written(
    lines: List<String>,
    cursor: Int,
) = TextFieldValue(lines.joinToString("\n")).onLine(cursor)

/** Puts a new block under the cursor's one: inside it when that one opens a block. */
fun TextFieldValue.addBlock(shape: String): TextFieldValue {
    val blocks = blocksOf(text) ?: return this
    val under = blocks.at(cursorLine)
    val inside = under?.kind == BlockKind.HEAD || under?.kind == BlockKind.BRANCH
    val depth = under?.let { it.depth + if (inside) 1 else 0 } ?: 0
    val row = under?.let { it.line + 1 } ?: 0
    val added = SHAPES.getValue(shape).split('\n').map { indent(depth) + it }
    val lines = text.split('\n').toMutableList()
    lines.addAll(row, added)
    return written(lines, row)
}

/** Adds `elif` or `else` to the `if` that starts on line [head]. `elif` goes before an `else`. */
fun TextFieldValue.addBlockBranch(
    head: Int,
    branch: Branch,
): TextFieldValue {
    val blocks = blocksOf(text) ?: return this
    val opener = blocks.find { it.line == head && it.kind == BlockKind.HEAD } ?: return this
    val last = blocks.find { it.kind == BlockKind.BRANCH && it.owner == head && it.words == "else" }
    if (branch == Branch.ELSE && last != null) return this
    val row = last?.line ?: opener.last
    val added = if (branch == Branch.ELIF) "elif $BLANK then" else "else"
    val lines = text.split('\n').toMutableList()
    lines.add(row, indent(opener.depth) + added)
    return written(lines, row)
}

/** The words of a block without its gaps. */
val Block.words: String get() = parts.filterIsInstance<Part.Words>().joinToString(" ") { it.text }

/** The lines that go when [block] is deleted: an `else` takes what is under it, up to the next branch. */
private fun List<Block>.span(block: Block): IntRange {
    if (block.kind != BlockKind.BRANCH) return block.line..block.last
    val next =
        first { it.line > block.line && it.owner == block.owner && it.kind != BlockKind.HEAD }
    return block.line until next.line
}

/** The block that [block] would change places with, or null at the edge of what holds it. */
fun List<Block>.neighbour(
    block: Block,
    down: Boolean,
): Block? {
    if (!block.movable) return null
    if (down) {
        return firstOrNull { it.line > block.last }?.takeIf { it.depth == block.depth && !it.isEdge }
    }
    val before = lastOrNull { it.line < block.line } ?: return null
    if (before.depth < block.depth) return null
    return lastOrNull { it.line < block.line && it.depth == block.depth && !it.isEdge }
}

private val Block.isEdge get() = kind == BlockKind.END || kind == BlockKind.BRANCH

/** Changes the block on [line] with the one above or below it. */
fun TextFieldValue.moveBlock(
    line: Int,
    down: Boolean,
    fixed: String? = null,
): TextFieldValue {
    val blocks = blocksOf(text, fixed) ?: return this
    val block = blocks.find { it.line == line } ?: return this
    val other = blocks.neighbour(block, down) ?: return this
    val (first, second) = if (down) block to other else other to block
    val lines = text.split('\n')
    val upper = lines.subList(first.line, first.last + 1)
    val between = lines.subList(first.last + 1, second.line)
    val lower = lines.subList(second.line, second.last + 1)
    val result =
        lines.take(first.line) + lower + between + upper + lines.drop(second.last + 1)
    return written(result, if (down) first.line + lower.size + between.size else first.line)
}

/** Takes out the block on [line], with everything inside it, and leaves the cursor on the one before. */
fun TextFieldValue.deleteBlock(
    line: Int,
    fixed: String? = null,
): TextFieldValue {
    val blocks = blocksOf(text, fixed) ?: return this
    val block = blocks.find { it.line == line && !it.fixed } ?: return this
    val span = blocks.span(block)
    val lines = text.split('\n').filterIndexed { i, _ -> i !in span }
    return written(lines.ifEmpty { listOf("") }, blocks.at(line - 1)?.line ?: 0)
}

/** Writes [value] in a gap; nothing leaves a blank there. */
fun TextFieldValue.fill(
    gap: Part.Gap,
    value: String,
): TextFieldValue {
    val written = value.replace('\n', ' ').trim().ifEmpty { BLANK.toString() }
    return TextFieldValue(
        text.replaceRange(gap.start, gap.end, written),
        TextRange(gap.start + written.length),
    )
}
