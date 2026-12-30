package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.lang.Keywords

enum class SpanKind { KEYWORD, NUMBER, TEXT, COMMENT }

data class CodeSpan(
    val start: Int,
    val end: Int,
    val kind: SpanKind,
)

// Comments and texts come first so that keywords inside them are left alone. A text may still be open.
private val TOKEN = Regex("""(#[^\n]*)|("(?:\\.|[^"\\\n])*"?)|([\p{L}_][\p{L}\p{N}_]*)|(\d+(?:\.\d+)?)""")

/**
 * What to colour in [code]. This is deliberately not the real lexer: it has to cope with half-typed
 * programs and keep comments, which the lexer throws away.
 */
fun highlight(code: String): List<CodeSpan> =
    TOKEN
        .findAll(code)
        .mapNotNull { match ->
            val kind =
                when {
                    match.groups[1] != null -> SpanKind.COMMENT
                    match.groups[2] != null -> SpanKind.TEXT
                    match.groups[4] != null -> SpanKind.NUMBER
                    match.value in Keywords.english -> SpanKind.KEYWORD
                    match.value in Keywords.contextual && isWord(code, match) -> SpanKind.KEYWORD
                    else -> return@mapNotNull null
                }
            CodeSpan(match.range.first, match.range.last + 1, kind)
        }.toList()

/**
 * True when a contextual word is used as a word: `task` and `await` with a name right after them,
 * the others only at the start of a line, as in `record Point`.
 */
private fun isWord(
    code: String,
    match: MatchResult,
): Boolean {
    val range = match.range
    val anywhere = match.value == Keywords.TASK || match.value == Keywords.AWAIT
    val before = code.substring(0, range.first).substringAfterLast('\n')
    val after = code.substring(range.last + 1).substringBefore('\n')
    val name = after.trimStart()
    return (anywhere || before.isBlank()) && name.length < after.length && name.firstOrNull()?.let(::startsName) == true
}

private fun startsName(char: Char) = char.isLetter() || char == '_' || char == BLANK

/** Replaces the selection with [text] and puts the cursor after it. */
fun TextFieldValue.insert(text: String): TextFieldValue =
    TextFieldValue(
        this.text.replaceRange(selection.min, selection.max, text),
        TextRange(selection.min + text.length),
    )

/** Undo and redo. Only changes to the text are remembered, not cursor moves. */
class EditorHistory(
    private val capacity: Int = 100,
) {
    private val past = ArrayDeque<TextFieldValue>()
    private val future = ArrayDeque<TextFieldValue>()

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun record(
        before: TextFieldValue,
        after: TextFieldValue,
    ) {
        if (before.text == after.text) return
        past.addLast(before)
        if (past.size > capacity) past.removeAt(0)
        future.clear()
    }

    fun undo(current: TextFieldValue): TextFieldValue {
        val previous = past.removeLastOrNull() ?: return current
        future.addLast(current)
        return previous
    }

    fun redo(current: TextFieldValue): TextFieldValue {
        val next = future.removeLastOrNull() ?: return current
        past.addLast(current)
        return next
    }
}

private val IMPORT_LINE = Regex("""(?m)^[ \t]*import[ \t]+([\p{L}_][\p{L}\p{N}_]*)[^\n]*""")

/** Adds `import [name]` after the imports already there, or at the top. The cursor stays with its code. */
fun TextFieldValue.addImport(name: String): TextFieldValue {
    val imports = IMPORT_LINE.findAll(text).toList()
    if (imports.any { it.groupValues[1] == name }) return this
    val last = imports.lastOrNull()
    val at = last?.let { it.range.last + 1 } ?: 0
    val added =
        when {
            last != null -> "\nimport $name"
            text.isEmpty() || text.startsWith("\n") -> "import $name\n"
            else -> "import $name\n\n"
        }

    fun moved(offset: Int) = if (offset > at || (offset == at && last == null)) offset + added.length else offset
    return TextFieldValue(
        text.substring(0, at) + added + text.substring(at),
        TextRange(moved(selection.start), moved(selection.end)),
    )
}
