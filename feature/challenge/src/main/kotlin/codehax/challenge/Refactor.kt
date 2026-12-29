package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.Challenge
import codehax.editor.LineJump
import codehax.lang.ClassOffer
import codehax.lang.Lexer
import codehax.lang.Refactored
import codehax.lang.Refactoring
import codehax.lang.Refusal
import codehax.lang.TokenType

/** What is selected in the code that a helper can work on. */
data class Picked(
    /** A name the player made, and where in the open file it was picked. */
    val name: String? = null,
    val at: Int = 0,
    /** Whole lines, counted from 1. */
    val lines: IntRange? = null,
    /** The class whose own line or field is selected. */
    val offer: ClassOffer? = null,
) {
    val canExtractFunction: Boolean get() = lines != null && offer == null
}

enum class ChangeKind { RENAME, FUNCTION, CLASS }

/** One line of what a change will do: added, taken away or left as it was. */
data class DiffLine(
    val mark: Char,
    val text: String,
)

/** The changed lines of one file, with a line of context around them. A null stands for lines left out. */
data class FileDiff(
    val file: String,
    val lines: List<DiffLine?>,
)

/** A helper being filled in. */
data class RefactorSheet(
    val kind: ChangeKind,
    val name: String = "",
    /** The methods picked to move to a new class. */
    val chosen: Set<String> = emptySet(),
    /** Why it cannot be done as it stands. */
    val refused: Refactored.Refused? = null,
    /** What it would do; null until it can be done. */
    val done: Refactored.Done? = null,
    val diff: List<FileDiff> = emptyList(),
)

/** A change just made, which can still be taken back. */
data class Made(
    val kind: ChangeKind,
    val from: String,
    val to: String,
    /** The files it rewrote, as it left them. */
    val files: Map<String, String>,
)

data class Helpers(
    val picked: Picked? = null,
    val sheet: RefactorSheet? = null,
    val made: Made? = null,
)

sealed interface RefactorEvent {
    data class LineTapped(val line: Int) : RefactorEvent

    /** Back to the keys. */
    data object Dismiss : RefactorEvent

    data class Open(val kind: ChangeKind) : RefactorEvent

    data class NameTyped(val name: String) : RefactorEvent

    data class MethodToggled(val method: String) : RefactorEvent

    data object Apply : RefactorEvent

    data object Cancel : RefactorEvent

    /** Takes back the change just made, in every file it touched. */
    data object Undo : RefactorEvent
}

/** The names that something outside the code knows: the function the judge calls and what its tests use. */
internal fun keptNames(challenge: Challenge): Set<String> {
    val scripts =
        (challenge.visibleTests + challenge.hiddenTests).mapNotNull { it.script } +
            challenge.extensionTests.flatMap { listOf(it.inject, it.script) } +
            challenge.contracts.flatMap { listOf(it.of, it.script) }
    val used =
        scripts.flatMap { script ->
            Lexer(script)
                .lex()
                .tokens
                .filter { it.type == TokenType.IDENT }
                .map { it.text }
        }
    return used.toSet() + listOfNotNull(challenge.signature?.name)
}

private fun ChallengeUiState.refactoring() =
    Refactoring(sources, keptNames(challenge), tools.associate { it.name to it.source })

private fun lineOf(
    text: String,
    offset: Int,
) = text.take(offset).count { it == '\n' } + 1

/** What the helpers can do with the selection the player has just made. */
internal fun ChallengeUiState.pick(selection: TextRange): Picked? {
    if (locked) return null
    val text = code.text
    val first = lineOf(text, selection.min)
    // A selection that ends at the start of a line does not take that line.
    val last = lineOf(text, (selection.max - 1).coerceAtLeast(selection.min))
    if (last > first) return Picked(lines = first..last)
    val refactoring = refactoring()
    val name = refactoring.nameAt(file, selection.min)
    val offer = refactoring.classAt(file, first)
    return Picked(name, selection.min, offer = offer).takeIf { name != null || offer != null }
}

/** A tap on a line number: one line, or from the one already picked to this one. */
internal fun ChallengeUiState.pickLine(line: Int): Picked? {
    if (locked) return null
    val old = helpers.picked?.lines
    val lines =
        when {
            old == null || old.first != old.last -> line..line
            line == old.first -> return null
            else -> minOf(line, old.first)..maxOf(line, old.first)
        }
    val offer = if (lines.first == lines.last) refactoring().classAt(file, line) else null
    return Picked(lines = lines, offer = offer)
}

private const val STAND_IN = "new_part_"

/** [sheet] with what it would do as it is now filled in. */
internal fun ChallengeUiState.filled(sheet: RefactorSheet): RefactorSheet {
    val empty = sheet.copy(refused = null, done = null, diff = emptyList())
    val picked = helpers.picked ?: return empty
    val named = sheet.name.isNotEmpty()
    // Before there is a name, what else is in the way can already be said.
    val name = sheet.name.ifEmpty { STAND_IN }
    val result =
        when (sheet.kind) {
            ChangeKind.RENAME -> if (named) refactoring().rename(file, picked.at, name) else return empty
            ChangeKind.FUNCTION -> {
                val lines = picked.lines ?: return empty
                refactoring().extractFunction(file, lines.first, lines.last, name)
            }
            ChangeKind.CLASS -> {
                val offer = picked.offer ?: return empty
                if (sheet.chosen.isEmpty()) return empty
                refactoring().extractClass(file, offer.name, sheet.chosen, name)
            }
        }
    return when (result) {
        is Refactored.Refused -> empty.copy(refused = result)
        is Refactored.Done -> {
            if (!named) return empty
            val before = sources.associate { it.name to it.source }
            val diff =
                result.files
                    .filter { it.source != before[it.name] }
                    .map { FileDiff(it.name, lineDiff(before.getValue(it.name), it.source)) }
            empty.copy(done = result, diff = diff)
        }
    }
}

/** The lines that differ between [before] and [after], each with a line around it. */
internal fun lineDiff(
    before: String,
    after: String,
): List<DiffLine?> {
    val old = before.split('\n')
    val new = after.split('\n')
    // How long the longest common run of lines is from each pair of places on.
    val common = Array(old.size + 1) { IntArray(new.size + 1) }
    for (i in old.indices.reversed()) {
        for (j in new.indices.reversed()) {
            common[i][j] =
                if (old[i] == new[j]) common[i + 1][j + 1] + 1 else maxOf(common[i + 1][j], common[i][j + 1])
        }
    }
    val all = mutableListOf<DiffLine>()
    var i = 0
    var j = 0
    while (i < old.size || j < new.size) {
        if (i < old.size && j < new.size && old[i] == new[j]) {
            all += DiffLine(' ', new[j])
            i++
            j++
        } else if (j < new.size && (i >= old.size || common[i][j + 1] > common[i + 1][j])) {
            all += DiffLine('+', new[j++])
        } else {
            all += DiffLine('−', old[i++])
        }
    }
    val shown = mutableListOf<DiffLine?>()
    all.forEachIndexed { at, line ->
        val near = (at - 1..at + 1).any { all.getOrNull(it)?.mark.let { mark -> mark != null && mark != ' ' } }
        if (near) {
            shown += line
        } else if (shown.isEmpty() || shown.last() != null) {
            shown += null
        }
    }
    return shown
}

/** The numbers, from 1, of the lines of [after] that [before] did not have. */
internal fun addedLines(
    before: String,
    after: String,
): List<Int> {
    val had =
        before
            .split('\n')
            .groupingBy { it }
            .eachCount()
            .toMutableMap()
    return after.split('\n').mapIndexedNotNull { at, line ->
        val left = had[line] ?: 0
        if (left > 0) {
            had[line] = left - 1
            null
        } else {
            at + 1
        }
    }
}

/** The text with the cursor no further than its end. */
internal fun TextFieldValue.replaced(text: String) = TextFieldValue(text, TextRange(minOf(selection.min, text.length)))

/** Whether [refusal] is about the name typed, and so says nothing before there is one. */
internal val Refusal.aboutName: Boolean
    get() = this == Refusal.BAD_NAME || this == Refusal.MEANS_SOMETHING || this == Refusal.TAKEN

/** The same program with the helpers moved on by [event], which changes no code. */
internal fun ChallengeUiState.helped(event: RefactorEvent): ChallengeUiState {
    val sheet = helpers.sheet
    return when (event) {
        is RefactorEvent.LineTapped -> copy(helpers = Helpers(pickLine(event.line)))
        RefactorEvent.Dismiss -> copy(helpers = Helpers())
        is RefactorEvent.Open ->
            copy(helpers = Helpers(helpers.picked, filled(RefactorSheet(event.kind))))
        is RefactorEvent.NameTyped ->
            if (sheet == null) this else with(sheet.copy(name = event.name.trim()))
        is RefactorEvent.MethodToggled ->
            if (sheet == null) {
                this
            } else {
                val chosen = sheet.chosen
                with(sheet.copy(chosen = if (event.method in chosen) chosen - event.method else chosen + event.method))
            }
        RefactorEvent.Cancel -> copy(helpers = helpers.copy(sheet = null))
        RefactorEvent.Apply, RefactorEvent.Undo -> this
    }
}

private fun ChallengeUiState.with(sheet: RefactorSheet) = copy(helpers = helpers.copy(sheet = filled(sheet)))

/** The files the open helper would rewrite, and what it would say once done. */
internal fun ChallengeUiState.change(): Pair<Map<String, TextFieldValue>, Made>? {
    val sheet = helpers.sheet ?: return null
    val done = sheet.done ?: return null
    val now = allFiles.associate { it.name to it.code }
    val changed =
        done.files
            .filter { it.source != now[it.name]?.text }
            .associate { it.name to now.getValue(it.name).replaced(it.source) }
    // Nothing locked is ever rewritten.
    if (changed.keys.any { name -> files.any { it.name == name && it.locked } }) return null
    val from = if (sheet.kind == ChangeKind.RENAME) helpers.picked?.name.orEmpty() else ""
    return changed to Made(sheet.kind, from, sheet.name, changed.mapValues { it.value.text })
}

internal fun ChallengeUiState.withFiles(changed: Map<String, TextFieldValue>): ChallengeUiState =
    copy(
        files = allFiles.map { it.copy(code = changed[it.name] ?: it.code) },
        code = changed[file] ?: code,
    )

/** The program after a helper has done its work, with the new lines of the open file lit up. */
internal fun ChallengeUiState.rewritten(
    changed: Map<String, TextFieldValue>,
    made: Made,
): ChallengeUiState {
    val lines = changed[file]?.let { addedLines(code.text, it.text) }.orEmpty()
    return withFiles(changed).copy(
        helpers = Helpers(made = made),
        jump = lines.firstOrNull()?.let { LineJump(it, (jump?.id ?: 0) + 1, lines.toSet()) } ?: jump,
    )
}
