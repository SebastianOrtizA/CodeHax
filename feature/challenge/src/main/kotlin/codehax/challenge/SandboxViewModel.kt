package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import codehax.content.Challenge
import codehax.content.Curriculum
import codehax.content.Localized
import codehax.data.InMemoryProgressStore
import codehax.data.InMemorySandboxStore
import codehax.data.PROGRAM_MAIN
import codehax.data.ProgramFile
import codehax.data.ProgramInfo
import codehax.data.SandboxStore
import codehax.data.ToolStore
import codehax.editor.Branch
import codehax.editor.EditorHistory
import codehax.editor.LineJump
import codehax.editor.addBranch
import codehax.editor.addImport
import codehax.editor.addWord
import codehax.editor.blankLine
import codehax.editor.complete
import codehax.editor.insert
import codehax.editor.nextBlank
import codehax.editor.selectBlankOnLine
import codehax.editor.snapToBlank
import codehax.editor.without
import codehax.i18n.Messages
import codehax.judge.Verdict
import codehax.lang.CompileOptions
import codehax.lang.Hax
import codehax.lang.RunLimits
import codehax.lang.RunResult
import codehax.lang.SourceFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.util.Locale

private val FILE_NAME = Regex("""[\p{L}\p{N}_-]+""")
private const val EXTENSION = ".hax"

/** How a program's run went. [output] is what it printed, also when it then failed. */
data class SandboxRun(
    val output: String,
    val steps: Long,
    val failed: Boolean,
)

data class SandboxUiState(
    /** Null until they have been read. */
    val programs: List<ProgramInfo>? = null,
    /** The program being written; null while the list shows. */
    val id: Long? = null,
    val name: String = "",
    /** The code of the open program, in the shape the editor's parts take. */
    val editor: ChallengeUiState? = null,
    /** The output is in front, on a screen too narrow to show it beside the code. */
    val outputShown: Boolean = false,
    /** The last run of the code as it stands. */
    val run: SandboxRun? = null,
)

sealed interface SandboxEvent {
    /**
     * The sandbox has come up. [chapter] is how far the player has got, which decides the words on
     * the keys, and [canMakeTools] whether the toolkit is open.
     */
    data class Shown(
        val chapter: String,
        val canMakeTools: Boolean,
    ) : SandboxEvent

    data class Create(
        val name: String,
        val files: List<ProgramFile>,
    ) : SandboxEvent

    data class Open(val id: Long) : SandboxEvent

    data object Close : SandboxEvent

    data class Rename(
        val id: Long,
        val name: String,
    ) : SandboxEvent

    data class Copy(
        val id: Long,
        val name: String,
    ) : SandboxEvent

    data class Delete(val id: Long) : SandboxEvent

    data class AddFile(val name: String) : SandboxEvent

    data class RenameFile(
        val name: String,
        val newName: String,
    ) : SandboxEvent

    data class DeleteFile(val name: String) : SandboxEvent

    data class OutputShown(val shown: Boolean) : SandboxEvent

    /** Anything done in the editor, which works as it does in a challenge. */
    data class Editor(val event: ChallengeEvent) : SandboxEvent
}

/** The full name for what the player [typed], or null if it cannot name a file beside [taken]. */
internal fun fileName(
    typed: String,
    taken: List<String>,
): String? {
    val stem = typed.trim().removeSuffix(EXTENSION)
    if (!FILE_NAME.matches(stem)) return null
    val name = stem + EXTENSION
    return name.takeIf { taken.none { it.equals(name, ignoreCase = true) } }
}

/** A challenge with nothing to solve, which is what the editor's parts need to know about the player. */
private fun freePlay(chapter: String) =
    Challenge(
        id = "sandbox",
        act = 1,
        chapter = chapter,
        order = 0,
        version = 1,
        type = "io",
        title = Localized("Sandbox", "Taller"),
        description = Localized("", ""),
        hints = emptyList(),
    )

class SandboxViewModel(
    private val store: SandboxStore = InMemorySandboxStore(),
    private val tools: ToolStore = InMemoryProgressStore(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SandboxUiState())
    val state: StateFlow<SandboxUiState> = mutableState.asStateFlow()

    private var chapter = Curriculum.chapters.first()
    private var canMakeTools = false
    private val histories = mutableMapOf<String, EditorHistory>()
    private var job: Job? = null
    private var recording: Job? = null

    private val editor get() = state.value.editor
    private val history get() = histories.getOrPut(editor?.file.orEmpty()) { EditorHistory() }

    fun onEvent(event: SandboxEvent) {
        when (event) {
            is SandboxEvent.Shown -> shown(event)
            is SandboxEvent.Create -> create(event.name, event.files)
            is SandboxEvent.Open -> open(event.id)
            SandboxEvent.Close -> close()
            is SandboxEvent.Rename -> {
                store.renameProgram(event.id, event.name.trim())
                reload()
            }
            is SandboxEvent.Copy -> copy(event.id, event.name)
            is SandboxEvent.Delete -> {
                store.deleteProgram(event.id)
                reload()
            }
            is SandboxEvent.AddFile -> addFile(event.name)
            is SandboxEvent.RenameFile -> renameFile(event.name, event.newName)
            is SandboxEvent.DeleteFile -> deleteFile(event.name)
            is SandboxEvent.OutputShown -> mutableState.update { it.copy(outputShown = event.shown) }
            is SandboxEvent.Editor -> onEditor(event.event)
        }
    }

    private fun onEditor(event: ChallengeEvent) {
        val current = editor ?: return
        when (event) {
            is ChallengeEvent.FileSelected -> select(event.name)
            is ChallengeEvent.ImportPressed -> edit(current.code.addImport(event.name))
            is ChallengeEvent.CodeChanged -> edit(event.value.snapToBlank(current.code))
            is ChallengeEvent.KeyPressed -> edit(current.code.insert(event.text))
            is ChallengeEvent.WordPressed -> edit(current.code.addWord(event.word, event.template))
            is ChallengeEvent.BranchPressed -> edit(current.code.addBranch(event.branch, event.template))
            is ChallengeEvent.Suggested -> edit(current.code.suggested(event))
            ChallengeEvent.NextBlank -> show(current.code.nextBlank())
            ChallengeEvent.Undo -> show(history.undo(current.code))
            ChallengeEvent.Redo -> show(history.redo(current.code))
            ChallengeEvent.JumpToLine -> jumpToError()
            is ChallengeEvent.ShowLine -> showLine(event.file, event.line)
            ChallengeEvent.Explain -> update { it.copy(explaining = true) }
            ChallengeEvent.ExplainClosed -> update { it.copy(explaining = false) }
            ChallengeEvent.Run -> run()
            ChallengeEvent.Stop -> {
                job?.cancel()
                update { it.copy(running = false) }
            }
            is ChallengeEvent.StepThrough -> record()
            is ChallengeEvent.Step -> onStep(event.event)
            is ChallengeEvent.Refactor -> onRefactor(event.event)
            // The rest belongs to challenges: tests, hints and stars.
            else -> Unit
        }
    }

    private fun update(change: (ChallengeUiState) -> ChallengeUiState) =
        mutableState.update { state -> state.copy(editor = state.editor?.let(change)) }

    private fun reload() {
        viewModelScope.launch {
            val programs = store.loadPrograms()
            mutableState.update { it.copy(programs = programs) }
        }
    }

    private fun shown(event: SandboxEvent.Shown) {
        chapter = event.chapter
        canMakeTools = event.canMakeTools
        reload()
        loadTools()
    }

    private fun loadTools() {
        val challenge = freePlay(chapter)
        viewModelScope.launch {
            // Nothing is measured here, so what a tool would cost does not matter.
            val offers = tools.loadTools().map { offer(it, challenge, openedAt = 0) }
            update { it.copy(challenge = challenge, tools = offers, toolkit = canMakeTools || offers.isNotEmpty()) }
        }
    }

    private fun create(
        name: String,
        files: List<ProgramFile>,
    ) {
        viewModelScope.launch {
            val id = store.createProgram(name.trim(), files)
            load(id)
            reload()
        }
    }

    private fun open(id: Long) {
        viewModelScope.launch { load(id) }
    }

    private suspend fun load(id: Long) {
        val program = store.loadProgram(id) ?: return
        job?.cancel()
        histories.clear()
        val files =
            program.files.map {
                CodeFile(it.name, TextFieldValue(it.content, TextRange(it.content.length)))
            }
        val main = files.lastOrNull { it.name == PROGRAM_MAIN } ?: files.lastOrNull() ?: return
        val opened = ChallengeUiState(freePlay(chapter), main.code, files = files, file = main.name)
        mutableState.update {
            it.copy(id = id, name = program.name, editor = opened, outputShown = false, run = null)
        }
        loadTools()
    }

    private fun close() {
        job?.cancel()
        mutableState.update { it.copy(id = null, editor = null, run = null, outputShown = false) }
        reload()
    }

    private fun copy(
        id: Long,
        name: String,
    ) {
        viewModelScope.launch {
            val program = store.loadProgram(id) ?: return@launch
            store.createProgram(name, program.files)
            reload()
        }
    }

    private fun addFile(typed: String) {
        val id = state.value.id ?: return
        val current = editor ?: return
        val name = fileName(typed, current.files.map { it.name }) ?: return
        store.saveProgramFile(id, name, "")
        val files = current.allFiles.toMutableList()
        // Before the main file, which runs last.
        val main = files.indexOfFirst { it.name == PROGRAM_MAIN }
        files.add(if (main < 0) files.size else main, CodeFile(name, TextFieldValue()))
        changed { it.copy(files = files).open(name) }
    }

    private fun renameFile(
        name: String,
        typed: String,
    ) {
        val id = state.value.id ?: return
        val current = editor ?: return
        if (name == PROGRAM_MAIN) return
        val newName = fileName(typed, current.files.map { it.name } - name) ?: return
        store.renameProgramFile(id, name, newName)
        histories.remove(name)?.let { histories[newName] = it }
        changed { editor ->
            editor.copy(
                files = editor.allFiles.map { if (it.name == name) it.copy(name = newName) else it },
                file = if (editor.file == name) newName else editor.file,
            )
        }
    }

    private fun deleteFile(name: String) {
        val id = state.value.id ?: return
        val current = editor ?: return
        if (name == PROGRAM_MAIN) return
        store.deleteProgramFile(id, name)
        histories -= name
        changed { editor ->
            val files = current.allFiles.filterNot { it.name == name }
            if (editor.file != name) {
                editor.copy(files = files)
            } else {
                val main = files.last()
                editor.copy(files = files, file = main.name, code = main.code)
            }
        }
    }

    /** A change to the files, after which the last results say nothing. */
    private fun changed(change: (ChallengeUiState) -> ChallengeUiState) {
        job?.cancel()
        update { change(it).copy(verdict = null, blankLine = null, jump = null, running = false) }
        update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }
        mutableState.update { it.copy(run = null) }
    }

    private fun select(name: String) {
        update { it.open(name) }
        update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    private fun edit(value: TextFieldValue) {
        val current = editor ?: return
        history.record(current.code, value)
        show(value)
        if (value.text == current.code.text && value.selection != current.code.selection) {
            update { it.copy(helpers = Helpers(it.pick(value.selection))) }
        }
    }

    private fun onRefactor(event: RefactorEvent) {
        when (event) {
            RefactorEvent.Apply -> apply()
            RefactorEvent.Undo -> takeBack()
            else -> update { it.helped(event) }
        }
    }

    private fun apply() {
        val id = state.value.id ?: return
        val current = editor ?: return
        val (files, made) = current.change() ?: return
        files.forEach { (name, value) ->
            val before = current.allFiles.first { it.name == name }.code
            histories.getOrPut(name) { EditorHistory() }.record(before, value)
            store.saveProgramFile(id, name, value.text)
        }
        changed { it.rewritten(files, made) }
    }

    private fun takeBack() {
        val id = state.value.id ?: return
        val current = editor ?: return
        val made = current.helpers.made ?: return
        val restored =
            current.allFiles
                .filter { made.files[it.name] == it.code.text }
                .associate { it.name to histories.getOrPut(it.name) { EditorHistory() }.undo(it.code) }
        restored.forEach { (name, value) -> store.saveProgramFile(id, name, value.text) }
        changed { it.withFiles(restored).copy(helpers = Helpers()) }
    }

    private fun show(value: TextFieldValue) {
        val id = state.value.id ?: return
        val current = editor ?: return
        val changed = value.text != current.code.text
        if (changed) store.saveProgramFile(id, current.file, value.text)
        update {
            it.copy(
                code = value,
                verdict = if (changed) null else it.verdict,
                blankLine = if (changed) null else it.blankLine,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                helpers = if (changed) Helpers() else it.helpers,
            )
        }
        if (changed) mutableState.update { it.copy(run = null) }
    }

    private fun TextFieldValue.suggested(event: ChallengeEvent.Suggested): TextFieldValue {
        val suggestion = event.suggestion
        if (!suggestion.keyword) return complete(event.typed, suggestion)
        val rest = without(event.typed)
        val branch = Branch.entries.find { it.word == suggestion.name }
        return if (branch != null) {
            rest.addBranch(branch, event.template)
        } else {
            rest.addWord(suggestion.name, event.template)
        }
    }

    private fun showLine(
        file: String,
        line: Int,
    ) {
        select(file)
        update { it.copy(jump = LineJump(line, (it.jump?.id ?: 0) + 1)) }
        mutableState.update { it.copy(outputShown = false) }
    }

    private fun jumpToError() {
        val current = editor ?: return
        val span = current.errorHere?.span
        val line = current.blankLine ?: span?.line ?: return
        val code =
            if (current.blankLine != null || span == null) {
                current.code.selectBlankOnLine(line)
            } else {
                val lines = current.code.text.split('\n')
                val row = (line - 1).coerceIn(lines.indices)
                val column = (span.col - 1 + span.length).coerceIn(0, lines[row].length)
                current.code.copy(selection = TextRange(lines.take(row).sumOf { it.length + 1 } + column))
            }
        update { it.copy(code = code, jump = LineJump(line, (it.jump?.id ?: 0) + 1), explaining = false) }
        mutableState.update { it.copy(outputShown = false) }
    }

    private fun run() {
        val current = editor ?: return
        if (current.running) return
        // Code with a blank cannot run: go to the blank instead, in the open file first.
        val blank =
            current.allFiles
                .sortedBy { it.name != current.file }
                .firstNotNullOfOrNull { file -> blankLine(file.code.text)?.let { file.name to it } }
        if (blank != null) {
            select(blank.first)
            update { it.copy(code = it.code.selectBlankOnLine(blank.second), blankLine = blank.second) }
            mutableState.update { it.copy(outputShown = false, run = null) }
            return
        }
        val files = current.sources
        val options = CompileOptions(tools = current.tools.associate { it.name to it.source })
        update { it.copy(running = true, verdict = null, blankLine = null) }
        mutableState.update { it.copy(run = null, outputShown = true) }
        job =
            viewModelScope.launch {
                val (result, compiled) =
                    runInterruptible(dispatcher) { execute(files, options, Locale.getDefault()) }
                finish(files, result, compiled)
            }
    }

    private fun onStep(event: StepEvent) {
        if (event == StepEvent.Close) recording?.cancel()
        update { it.copy(stepping = it.stepping?.takeIf { event != StepEvent.Close }?.on(event)) }
    }

    /** Runs the program recording it. One that cannot run is run instead, to show why. */
    private fun record() {
        val current = editor ?: return
        if (current.running || recording?.isActive == true) return
        val files = current.sources
        val options = CompileOptions(tools = current.tools.associate { it.name to it.source })
        val compiled = Hax.compile(files, options)
        if (compiled.errors.isNotEmpty() || current.allFiles.any { blankLine(it.code.text) != null }) return run()
        val spoken = Locale.getDefault()
        val limits = RunLimits.forFiles(files.size)
        recording =
            viewModelScope.launch {
                val trace =
                    runInterruptible(dispatcher) {
                        Hax.trace(compiled.program, limits = limits, describe = { Messages.format(it, spoken) })
                    }
                val shown = files + current.tools.map { it.asFile() }
                update { if (it.sources != files) it else it.copy(stepping = StepState(trace, shown)) }
            }
    }

    private fun finish(
        files: List<SourceFile>,
        result: RunResult,
        compiled: Boolean,
    ) {
        val error = result.error
        // An error in a file that is not open takes the player to it.
        val where = error?.span?.file
        if (where != null && files.size > 1 && files.any { it.name == where }) select(where)
        update {
            val verdict = error?.let { found -> Verdict(emptyList(), compileErrors = listOf(found)) }
            it.copy(running = false, verdict = verdict)
        }
        mutableState.update {
            it.copy(
                // A program that could not start has printed nothing, and its error is in the code.
                run = SandboxRun(result.output, result.steps, error != null).takeIf { compiled },
                outputShown = compiled,
            )
        }
    }
}

/** The result, and whether the program compiled and so got as far as running. */
private fun execute(
    files: List<SourceFile>,
    options: CompileOptions,
    locale: Locale,
): Pair<RunResult, Boolean> {
    val compiled = Hax.compile(files, options)
    compiled.errors.firstOrNull()?.let { return RunResult("", 0, it) to false }
    val limits = RunLimits.forFiles(files.size)
    return Hax.execute(compiled.program, limits = limits, describe = { Messages.format(it, locale) }) to true
}
