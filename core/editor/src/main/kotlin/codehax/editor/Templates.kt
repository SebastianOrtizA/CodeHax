package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** What a template leaves for the player to fill in. It is not valid Hax, so code with one cannot run. */
const val BLANK = '▢'

enum class Branch(
    val word: String,
) {
    ELIF("elif"),
    ELSE("else"),
}

private val TEMPLATES =
    mapOf(
        "let" to "let ▢ = ▢",
        "print" to "print(▢)",
        "return" to "return ▢",
        "expect" to "expect(▢).toBe(▢)",
        "if" to "if ▢ then\n  ▢\nend",
        "for" to "for ▢ in ▢ do\n  ▢\nend",
        "while" to "while ▢ do\n  ▢\nend",
        "repeat" to "repeat ▢ times\n  ▢\nend",
        "func" to "func ▢(▢)\n  ▢\nend",
        "class" to "class ▢\n  ▢\nend",
        "init" to "init(▢)\n  ▢\nend",
        "interface" to "interface ▢\n  ▢\nend",
        "try" to "try\n  ▢\ncatch e\n  ▢\nend",
        "test" to "test \"▢\"\n  ▢\nend",
    )

/** Words that are followed by something other than a space. */
private val BARE = mapOf("self" to "self.", "expect" to "expect(", "print" to "print(")

private val TEXT_OR_COMMENT = Regex(""""(?:\\.|[^"\\])*"?|#.*""")

// `record` and `enum` open a block only with a name after them: alone they are ordinary names.
private val OPENER =
    Regex(
        """^((private\s+)?(func|if|for|while|repeat|class|interface|init|try|test)\b""" +
            """|(private\s+)?(record|enum)\s+[\p{L}_▢])""",
    )
private val LAMBDA_BLOCK = Regex("""\bfn\s*\([^)]*\)\s*$""")
private val CLOSED_ON_ITS_LINE = Regex("""\bend$""")

/** A line without its texts and comment, so that words inside them are not mistaken for code. */
internal fun bare(line: String) = line.replace(TEXT_OR_COMMENT) { if (it.value.startsWith("#")) "" else "\"\"" }.trim()

internal fun opensBlock(line: String): Boolean {
    val code = bare(line)
    return (OPENER.containsMatchIn(code) || LAMBDA_BLOCK.containsMatchIn(code)) &&
        !CLOSED_ON_ITS_LINE.containsMatchIn(code)
}

private fun indentOf(line: String) = line.takeWhile { it == ' ' || it == '\t' }

/** Puts in [word] on its own, or its whole shape with blanks and the first of them selected. */
fun TextFieldValue.addWord(
    word: String,
    template: Boolean,
): TextFieldValue {
    val shape = TEMPLATES[word].takeIf { template } ?: return insert(BARE[word] ?: "$word ")
    if ('\n' !in shape) return insert(shape).selectBlankFrom(selection.min)

    val lineStart = text.lastIndexOf('\n', selection.min - 1) + 1
    val before = text.substring(lineStart, selection.min)
    val after = text.substring(selection.max).substringBefore('\n')
    var indent = indentOf(before)
    if (before.isNotBlank() && opensBlock(before)) indent += "  "
    var block = shape.replace("\n", "\n$indent")
    // A block needs lines of its own.
    if (before.isNotBlank()) block = "\n$indent$block"
    if (after.isNotBlank()) block += "\n" + indentOf(before)
    return insert(block).selectBlankFrom(selection.min)
}

/** Selects the first blank at or after [index], going round to the start if there is none. */
private fun TextFieldValue.selectBlankFrom(index: Int): TextFieldValue {
    val next = text.indexOf(BLANK, index).takeIf { it >= 0 } ?: text.indexOf(BLANK)
    return if (next < 0) this else copy(selection = TextRange(next, next + 1))
}

fun TextFieldValue.nextBlank(): TextFieldValue = selectBlankFrom(selection.max)

/**
 * A tap beside a blank selects it, so that typing replaces it. [previous] is the value before the tap:
 * moving away from a selected blank is left alone.
 */
fun TextFieldValue.snapToBlank(previous: TextFieldValue): TextFieldValue {
    if (text != previous.text || !selection.collapsed) return this
    val at = selection.start
    val blank =
        when {
            text.getOrNull(at) == BLANK -> at
            text.getOrNull(at - 1) == BLANK -> at - 1
            else -> return this
        }
    val wasSelected = previous.selection.min == blank && previous.selection.max == blank + 1
    return if (wasSelected) this else copy(selection = TextRange(blank, blank + 1))
}

/** 1-based line of the first blank left in the code, or null. Comments do not count. */
fun blankLine(code: String): Int? {
    val comments = highlight(code).filter { it.kind == SpanKind.COMMENT }
    val first = code.indices.firstOrNull { i -> code[i] == BLANK && comments.none { i in it.start until it.end } }
    return first?.let { code.take(it).count { char -> char == '\n' } + 1 }
}

/** Selects the first blank of a 1-based [line]. */
fun TextFieldValue.selectBlankOnLine(line: Int): TextFieldValue =
    selectBlankFrom(text.split('\n').take(line - 1).sumOf { it.length + 1 })

/** Line numbers, counted from 0, of an `if` block. */
data class IfBlock(
    val start: Int,
    val end: Int,
    val elseLine: Int?,
)

private class Open(
    val line: Int,
    val code: String,
    var elseLine: Int? = null,
)

/** The innermost finished `if` block around the cursor, or null. */
fun ifAround(value: TextFieldValue): IfBlock? {
    val cursorLine = value.text.take(value.selection.min).count { it == '\n' }
    val open = ArrayDeque<Open>()
    value.text.split('\n').forEachIndexed { i, line ->
        val code = bare(line)
        // An interface only lists its methods: they have no `end`.
        val signature = open.lastOrNull()?.code?.startsWith("interface") == true && code.startsWith("func")
        when {
            !signature && opensBlock(line) -> open.addLast(Open(i, code))
            code == "else" -> open.lastOrNull()?.elseLine = i
            code == "end" -> {
                val block = open.removeLastOrNull()
                if (block != null && block.code.startsWith("if") && cursorLine in block.line..i) {
                    return IfBlock(block.line, i, block.elseLine)
                }
            }
        }
    }
    return null
}

/** Adds `elif` or `else` to the `if` around the cursor. `elif` goes before an `else` that is already there. */
fun TextFieldValue.addBranch(
    branch: Branch,
    template: Boolean,
): TextFieldValue {
    val block = ifAround(this) ?: return insert("${branch.word} ")
    if (branch == Branch.ELSE && block.elseLine != null) return this
    val lines = text.split('\n').toMutableList()
    val indent = indentOf(lines[block.start])
    val blank = if (template) BLANK.toString() else ""
    val head = if (branch == Branch.ELIF) "${indent}elif $blank then" else "${indent}else"
    val body = "$indent  $blank"
    val at = block.elseLine?.takeIf { branch == Branch.ELIF } ?: block.end
    lines.addAll(at, listOf(head, body))
    val lineStart = lines.take(at).sumOf { it.length + 1 }
    val result = TextFieldValue(lines.joinToString("\n"), TextRange(lineStart))
    return when {
        template -> result.selectBlankFrom(lineStart)
        // With no blanks the cursor waits where the next thing is to be typed.
        branch == Branch.ELIF -> result.copy(selection = TextRange(lineStart + indent.length + "elif ".length))
        else -> result.copy(selection = TextRange(lineStart + head.length + 1 + body.length))
    }
}
