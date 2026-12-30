package codehax.challenge

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import codehax.content.Challenge
import codehax.content.Curriculum
import codehax.data.InMemoryProgressStore
import codehax.data.ProgressStore
import codehax.data.SavedChallenge
import codehax.editor.Branch
import codehax.editor.EditorHistory
import codehax.editor.LineJump
import codehax.editor.Suggestion
import codehax.editor.addBranch
import codehax.editor.addImport
import codehax.editor.addWord
import codehax.editor.blankLine
import codehax.editor.complete
import codehax.editor.insert
import codehax.editor.nextBlank
import codehax.editor.onLine
import codehax.editor.selectBlankOnLine
import codehax.editor.snapToBlank
import codehax.editor.without
import codehax.i18n.Messages
import codehax.judge.Judge
import codehax.judge.Stars
import codehax.judge.TestKind
import codehax.judge.ToolUse
import codehax.judge.Verdict
import codehax.lang.HaxError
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

/** [DESIGN] is a tab only on wide screens; on a phone the design is a panel over the code. */
enum class Tab { PROBLEM, CODE, TESTS, OUTPUT, DESIGN }

/** An animation that still has to play once. */
enum class Effect {
    PASSED,
    FAILED,

    /** "Run" passed: nothing to watch, only to hear. */
    EXAMPLES_PASSED,
}

/** One of a challenge's files, as the player has it. */
data class CodeFile(
    val name: String,
    val code: TextFieldValue,
    /** Given to read, not to change. */
    val locked: Boolean = false,
)

data class ChallengeUiState(
    val challenge: Challenge,
    val code: TextFieldValue,
    val tab: Tab = Tab.CODE,
    val running: Boolean = false,
    /** The run in progress is a "Submit". */
    val submitting: Boolean = false,
    val verdict: Verdict? = null,
    val effect: Effect? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hintsShown: Int = 0,
    val hintOpen: Boolean = false,
    /** The verdict came from "Submit". */
    val submitted: Boolean = false,
    /** Earned by the last submit; null when it did not solve the challenge. */
    val stars: Stars? = null,
    val starsOpen: Boolean = false,
    /** A run was refused: the line of the first blank still to fill. */
    val blankLine: Int? = null,
    /** The player's tools, with what each would cost here. */
    val tools: List<ToolOffer> = emptyList(),
    /** Tools can be imported here, or made from here. */
    val toolkit: Boolean = false,
    /** Every file of the challenge. The open one's text is [code], which may be ahead of its entry here. */
    val files: List<CodeFile> = emptyList(),
    /** The name of the open file. */
    val file: String = MAIN_FILE,
    /** Submits that ran and did not pass, over every visit. */
    val misses: Int = 0,
    /** The first hint was the free one. */
    val freeHint: Boolean = false,
    val nudgeDismissed: Boolean = false,
    /** The line the editor has been asked to show. */
    val jump: LineJump? = null,
    /** "What does this mean?" is open. */
    val explaining: Boolean = false,
    /** An example being stepped through, over the challenge. */
    val stepping: StepState? = null,
    /** Renaming and taking out, as far as the player has got. */
    val helpers: Helpers = Helpers(),
) {
    /** The hints that count against the star for solving without them. */
    val paidHints: Int get() = hintsShown - if (freeHint && hintsShown > 0) 1 else 0

    /** After a few misses on a challenge solved with code, the first hint costs nothing. */
    val freeHintOffered: Boolean
        get() =
            misses >= MISSES_FOR_FREE_HINT &&
                hintsShown == 0 &&
                challenge.hints.isNotEmpty() &&
                challenge.type != "tdd"

    /** The card that says so, under a submit that did not pass. */
    val nudge: Boolean get() = freeHintOffered && !nudgeDismissed && submitted && verdict?.passed == false

    val prices: Map<String, Int> get() = tools.associate { it.name to it.price }

    /** A challenge of one file shows nothing about files. */
    val manyFiles: Boolean get() = files.size > 1

    val allFiles: List<CodeFile>
        get() =
            if (files.isEmpty()) {
                listOf(CodeFile(file, code))
            } else {
                files.map { if (it.name == file) it.copy(code = code) else it }
            }

    /** The program, as it runs. */
    val sources: List<SourceFile> get() = allFiles.map { SourceFile(it.name, it.code.text) }

    val locked: Boolean get() = files.any { it.name == file && it.locked }

    /** The compile error to show under the open file. */
    val errorHere: HaxError?
        get() = verdict?.compileErrors?.firstOrNull { !manyFiles || it.span.file == file }

    /** The files to mark as having something wrong. */
    val badFiles: Set<String>
        get() =
            verdict?.compileErrors.orEmpty().mapTo(mutableSetOf()) { it.span.file } +
                listOfNotNull(file.takeIf { blankLine != null })

    /** The same program with [name] in the editor. */
    fun open(name: String): ChallengeUiState {
        val next = files.find { it.name == name }
        if (next == null || name == file) return this
        return copy(files = allFiles, file = name, code = next.code, blankLine = null, helpers = Helpers())
    }
}

sealed interface ChallengeEvent {
    /** The screen has come up, perhaps back from the toolkit: the tools may have changed. */
    data object Shown : ChallengeEvent

    data class ImportPressed(val name: String) : ChallengeEvent

    data class FileSelected(val name: String) : ChallengeEvent

    data class CodeChanged(val value: TextFieldValue) : ChallengeEvent

    data class KeyPressed(val text: String) : ChallengeEvent

    /** A word of the language; with [template], its whole shape with blanks. */
    data class WordPressed(val word: String, val template: Boolean) : ChallengeEvent

    data class BranchPressed(val branch: Branch, val template: Boolean) : ChallengeEvent

    /** A change made with blocks, which is a change to the code like any other. */
    data class BlocksEdited(val value: TextFieldValue) : ChallengeEvent

    /** A block picked: the cursor goes to its line. */
    data class CursorMoved(val line: Int) : ChallengeEvent

    /** A suggestion for the name whose first part, [typed], is there. */
    data class Suggested(val typed: String, val suggestion: Suggestion, val template: Boolean) : ChallengeEvent

    data object JumpToLine : ChallengeEvent

    /** A place in the code picked in the design. [file] is empty for a challenge of one file. */
    data class ShowLine(val file: String, val line: Int) : ChallengeEvent

    data object Explain : ChallengeEvent

    data object ExplainClosed : ChallengeEvent

    data object FreeHint : ChallengeEvent

    data object NudgeDismissed : ChallengeEvent

    data object NextBlank : ChallengeEvent

    data object Undo : ChallengeEvent

    data object Redo : ChallengeEvent

    data class TabSelected(val tab: Tab) : ChallengeEvent

    data object Run : ChallengeEvent

    data object Submit : ChallengeEvent

    data object Stop : ChallengeEvent

    data object ShowStars : ChallengeEvent

    data object StarsClosed : ChallengeEvent

    /** From the stars back to the code. */
    data object Improve : ChallengeEvent

    data object Hint : ChallengeEvent

    data object HintClosed : ChallengeEvent

    data object EffectShown : ChallengeEvent

    /** Step through the visible example [number], counted from 1; a program of the sandbox has none. */
    data class StepThrough(val number: Int = 0) : ChallengeEvent

    data class Step(val event: StepEvent) : ChallengeEvent

    data class Refactor(val event: RefactorEvent) : ChallengeEvent
}

internal const val MAIN_FILE = "main.hax"
private const val MISSES_FOR_FREE_HINT = 3

class ChallengeViewModel(
    private val challenge: Challenge,
    /** The files as the challenge gives them. */
    starter: List<SourceFile>,
    private val store: ProgressStore = InMemoryProgressStore(),
    restored: SavedChallenge = SavedChallenge(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val reference: List<SourceFile> = emptyList(),
    private val mutants: List<SourceFile> = emptyList(),
    now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val judge = Judge.of(challenge, reference, mutants)

    /** Undo goes back through the changes of the open file only. */
    private val histories = mutableMapOf<String, EditorHistory>()
    private val history get() = histories.getOrPut(state.value.file) { EditorHistory() }
    private var job: Job? = null
    private var recording: Job? = null

    /** When the player first opened this challenge: tools older than that cost less here. */
    private val openedAt =
        restored.progress.openedAt.takeIf { it > 0 }
            ?: now().also { at ->
                store.update(challenge.id) { if (it.openedAt == 0L) it.copy(openedAt = at) else it }
            }

    private val mutableState = MutableStateFlow(start(starter, restored))

    val state: StateFlow<ChallengeUiState> = mutableState.asStateFlow()

    private fun start(
        starter: List<SourceFile>,
        restored: SavedChallenge,
    ): ChallengeUiState {
        val locked =
            challenge.files
                .filter { it.readonly }
                .map { it.name }
                .toSet()
        val files =
            starter.map {
                // A locked file is always the challenge's own, whatever was once saved under its name.
                val text = if (it.name in locked) it.source else restored.files[it.name] ?: it.source
                CodeFile(it.name, TextFieldValue(text, TextRange(text.length)), it.name in locked)
            }
        val first = files.firstOrNull { !it.locked } ?: files.first()
        // The task comes first. Someone back at code they have changed has read it.
        val begun = files.zip(starter).any { (file, given) -> file.code.text != given.source }
        return ChallengeUiState(
            challenge,
            first.code,
            tab = if (begun) Tab.CODE else Tab.PROBLEM,
            hintsShown = minOf(restored.progress.hintsShown, challenge.hints.size),
            misses = restored.progress.misses,
            freeHint = restored.progress.freeHint,
            files = files,
            file = first.name,
        )
    }

    fun onEvent(event: ChallengeEvent) {
        val current = state.value
        when (event) {
            ChallengeEvent.Shown -> loadTools()
            is ChallengeEvent.FileSelected -> open(event.name)
            is ChallengeEvent.ImportPressed -> edit(current.code.addImport(event.name))
            is ChallengeEvent.CodeChanged -> edit(event.value.snapToBlank(current.code))
            is ChallengeEvent.KeyPressed -> edit(current.code.insert(event.text))
            is ChallengeEvent.WordPressed -> edit(current.code.addWord(event.word, event.template))
            is ChallengeEvent.BranchPressed -> edit(current.code.addBranch(event.branch, event.template))
            is ChallengeEvent.BlocksEdited -> edit(event.value)
            is ChallengeEvent.CursorMoved -> show(current.code.onLine(event.line))
            is ChallengeEvent.Suggested -> edit(current.code.suggested(event))
            ChallengeEvent.JumpToLine -> jumpToError()
            is ChallengeEvent.ShowLine -> showLine(event.file, event.line)
            ChallengeEvent.Explain -> mutableState.update { it.copy(explaining = true) }
            ChallengeEvent.ExplainClosed -> mutableState.update { it.copy(explaining = false) }
            ChallengeEvent.FreeHint -> {
                mutableState.update { it.copy(tab = Tab.CODE, hintOpen = false) }
                hint()
            }
            ChallengeEvent.NudgeDismissed -> mutableState.update { it.copy(nudgeDismissed = true) }
            ChallengeEvent.NextBlank -> show(current.code.nextBlank())
            ChallengeEvent.Undo -> show(history.undo(current.code))
            ChallengeEvent.Redo -> show(history.redo(current.code))
            is ChallengeEvent.TabSelected ->
                mutableState.update {
                    it.copy(
                        tab = event.tab,
                        helpers = Helpers(),
                        hintOpen = false,
                        jump = null,
                    )
                }
            ChallengeEvent.Run -> run(submit = false)
            ChallengeEvent.Submit -> run(submit = true)
            ChallengeEvent.ShowStars -> mutableState.update { it.copy(starsOpen = it.stars != null) }
            ChallengeEvent.StarsClosed -> mutableState.update { it.copy(starsOpen = false) }
            ChallengeEvent.Improve -> mutableState.update { it.copy(starsOpen = false, tab = Tab.CODE) }
            ChallengeEvent.Stop -> {
                job?.cancel()
                mutableState.update { it.copy(running = false, submitting = false) }
            }
            ChallengeEvent.Hint -> hint()
            ChallengeEvent.HintClosed -> mutableState.update { it.copy(hintOpen = false) }
            // The stars come up once the celebration is over.
            ChallengeEvent.EffectShown ->
                mutableState.update {
                    it.copy(effect = null, starsOpen = it.starsOpen || (it.effect == Effect.PASSED && it.stars != null))
                }
            is ChallengeEvent.StepThrough -> record(event.number)
            is ChallengeEvent.Step -> onStep(event.event)
            is ChallengeEvent.Refactor -> onRefactor(event.event)
        }
    }

    private fun onStep(event: StepEvent) {
        val stepping = state.value.stepping ?: return
        when (event) {
            is StepEvent.Example -> record(event.index + 1)
            StepEvent.Close -> {
                recording?.cancel()
                mutableState.update { it.copy(stepping = null) }
            }
            else -> mutableState.update { it.copy(stepping = stepping.on(event)) }
        }
    }

    /** Runs one visible example again, recording it. */
    private fun record(number: Int) {
        if (state.value.running || recording?.isActive == true) return
        val files = state.value.sources
        val tools = state.value.tools
        val uses = tools.map { ToolUse(it.name, it.source, it.price) }
        val judge = Judge.of(challenge, reference, mutants, uses)
        val spoken = Locale.getDefault()
        recording =
            viewModelScope.launch {
                val traced =
                    runInterruptible(dispatcher) {
                        judge.trace(files, number) { Messages.format(it, spoken) }
                    } ?: return@launch
                mutableState.update {
                    // The code may have changed while it ran: then the recording is of something else.
                    if (it.sources != files) return@update it
                    val function = challenge.signature?.name
                    val results =
                        it.verdict
                            ?.cases
                            .orEmpty()
                            .filter { case -> case.kind == TestKind.VISIBLE }
                    val calls =
                        results.map { case ->
                            function?.let { name -> case.details?.let { details -> "$name(${details.args})" } }
                        }
                    val sources = files + listOfNotNull(traced.script) + tools.map { tool -> tool.asFile() }
                    it.copy(
                        stepping =
                            StepState(
                                trace = traced.trace,
                                files = sources,
                                result = traced.result,
                                examples = calls,
                                checksOutput = challenge.check == "stdout",
                                example = number - 1,
                                marks = it.stepping?.marks.orEmpty(),
                            ),
                    )
                }
            }
    }

    private fun loadTools() {
        // A tdd challenge is about the tests the player writes, so it takes no tools.
        if (challenge.type == "tdd") return
        val taught = Curriculum.position(challenge.chapter) > Curriculum.position("functions")
        viewModelScope.launch {
            val uses = store.toolUses()
            val tools = store.loadTools().map { offer(it, challenge, openedAt).copy(uses = uses[it.name] ?: 0) }
            mutableState.update {
                // Results that imported a tool which is no longer the same are out of date.
                val changed = it.tools.map(ToolOffer::source) != tools.map(ToolOffer::source)
                it.copy(
                    tools = tools,
                    toolkit = taught || tools.isNotEmpty(),
                    verdict = if (changed) null else it.verdict,
                    stars = if (changed) null else it.stars,
                    jump = if (changed) null else it.jump,
                    explaining = it.explaining && !changed,
                )
            }
        }
    }

    private fun open(name: String) {
        mutableState.update { it.open(name) }
        mutableState.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    private fun edit(value: TextFieldValue) {
        // A locked file can be read and selected from, never changed.
        if (state.value.locked && value.text != state.value.code.text) return
        val before = state.value.code
        history.record(before, value)
        show(value)
        if (value.text == before.text && value.selection != before.selection) {
            mutableState.update { it.copy(helpers = Helpers(it.pick(value.selection))) }
        }
    }

    private fun show(value: TextFieldValue) {
        val changed = value.text != state.value.code.text
        // Moving the cursor saves nothing, so an untouched challenge keeps following its starter.
        if (changed) store.saveFile(challenge.id, state.value.file, value.text)
        mutableState.update {
            it.copy(
                code = value,
                // Results belong to the code that produced them.
                verdict = if (changed) null else it.verdict,
                blankLine = if (changed) null else it.blankLine,
                stars = if (changed) null else it.stars,
                starsOpen = it.starsOpen && !changed,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
                helpers = if (changed) Helpers() else it.helpers,
            )
        }
    }

    private fun onRefactor(event: RefactorEvent) {
        val current = state.value
        when (event) {
            RefactorEvent.Apply -> apply()
            RefactorEvent.Undo -> takeBack()
            else -> mutableState.update { current.helped(event) }
        }
    }

    /** Makes the change the helper shows, as one step of undo in each file it touches. */
    private fun apply() {
        val current = state.value
        val (changed, made) = current.change() ?: return
        changed.forEach { (name, value) ->
            val before = current.allFiles.first { it.name == name }.code
            histories.getOrPut(name) { EditorHistory() }.record(before, value)
            store.saveFile(challenge.id, name, value.text)
        }
        mutableState.update {
            it.rewritten(changed, made).copy(
                verdict = null,
                blankLine = null,
                stars = null,
                starsOpen = false,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
    }

    private fun takeBack() {
        val made = state.value.helpers.made ?: return
        val restored =
            state.value.allFiles
                .filter { made.files[it.name] == it.code.text }
                .associate { it.name to histories.getOrPut(it.name) { EditorHistory() }.undo(it.code) }
        restored.forEach { (name, value) -> store.saveFile(challenge.id, name, value.text) }
        mutableState.update {
            it.withFiles(restored).copy(
                helpers = Helpers(),
                verdict = null,
                stars = null,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
    }

    private fun keepBest(stars: Stars) {
        if (stars.solved) {
            store.update(challenge.id) { it.copy(bestStars = maxOf(it.bestStars, stars.count)) }
        }
    }

    /** Each press shows the next hint; once all are out, it reopens the last one. */
    private fun hint() =
        mutableState.update {
            if (it.hintOpen) {
                it.copy(hintOpen = false)
            } else {
                val shown = minOf(it.hintsShown + 1, challenge.hints.size)
                val free = it.freeHint || it.freeHintOffered
                store.update(challenge.id) { progress -> progress.copy(hintsShown = shown, freeHint = free) }
                it.copy(hintOpen = true, hintsShown = shown, freeHint = free)
            }
        }

    private fun countMiss() {
        store.update(challenge.id) { it.copy(misses = it.misses + 1) }
        mutableState.update { it.copy(misses = it.misses + 1) }
    }

    private fun TextFieldValue.suggested(event: ChallengeEvent.Suggested): TextFieldValue {
        val suggestion = event.suggestion
        if (!suggestion.keyword) return complete(event.typed, suggestion)
        // A word goes in as its own key would put it.
        val rest = without(event.typed)
        val branch = Branch.entries.find { it.word == suggestion.name }
        return if (branch != null) {
            rest.addBranch(branch, event.template)
        } else {
            rest.addWord(suggestion.name, event.template)
        }
    }

    /** Puts the cursor after what is wrong and asks the editor to show that line. */
    private fun showLine(
        file: String,
        line: Int,
    ) {
        open(file)
        mutableState.update {
            // Beside the code on a wide screen, the design stays where it is.
            val tab = if (it.tab == Tab.DESIGN) it.tab else Tab.CODE
            it.copy(tab = tab, jump = LineJump(line, (it.jump?.id ?: 0) + 1))
        }
    }

    private fun jumpToError() =
        mutableState.update {
            val blank = it.blankLine
            val span = it.errorHere?.span
            val line = blank ?: span?.line ?: return@update it
            val code =
                if (blank != null || span == null) {
                    it.code.selectBlankOnLine(line)
                } else {
                    val lines = it.code.text.split('\n')
                    val row = (line - 1).coerceIn(lines.indices)
                    val column = (span.col - 1 + span.length).coerceIn(0, lines[row].length)
                    it.code.copy(selection = TextRange(lines.take(row).sumOf { text -> text.length + 1 } + column))
                }
            it.copy(code = code, tab = Tab.CODE, jump = LineJump(line, (it.jump?.id ?: 0) + 1), explaining = false)
        }

    /** Code with a blank cannot run: go to the blank instead. */
    private fun refuse(line: Int) =
        mutableState.update {
            it.copy(
                code = it.code.selectBlankOnLine(line),
                tab = Tab.CODE,
                blankLine = line,
                verdict = null,
                stars = null,
                hintOpen = false,
                effect = Effect.FAILED,
            )
        }

    private fun run(submit: Boolean) {
        if (state.value.running) return
        // The open file first, so the player is not sent away while it still has a blank.
        val blank =
            state.value.allFiles
                .filterNot { it.locked }
                .sortedBy { it.name != state.value.file }
                .firstNotNullOfOrNull { file -> blankLine(file.code.text)?.let { file.name to it } }
        if (blank != null) {
            open(blank.first)
            return refuse(blank.second)
        }
        val files = state.value.sources
        mutableState.update {
            it.copy(
                running = true,
                submitting = submit,
                verdict = null,
                stars = null,
                starsOpen = false,
                effect = null,
                hintOpen = false,
                blankLine = null,
                tab = if (submit) Tab.TESTS else it.tab,
            )
        }
        val uses = state.value.tools.map { ToolUse(it.name, it.source, it.price) }
        val judge = Judge.of(challenge, reference, mutants, uses)
        job =
            viewModelScope.launch {
                // Interrupting lets Stop return at once; the run itself also ends at its own time limit.
                val verdict = runInterruptible(dispatcher) { if (submit) judge.submit(files) else judge.run(files) }
                // Saved even if the code has changed since: what was submitted did solve it.
                if (submit) keepBest(judge.stars(verdict, state.value.paidHints))
                if (submit && verdict.compileErrors.isEmpty() && !verdict.passed) countMiss()
                // A compile error in a file that is not open takes the player to it.
                val errors = verdict.compileErrors.map { it.span.file }
                if (state.value.sources == files && errors.isNotEmpty() && state.value.file !in errors) {
                    open(errors.first())
                }
                mutableState.update {
                    // The player may have typed while it ran: then the result is out of date.
                    if (it.sources != files) {
                        it.copy(running = false, submitting = false)
                    } else {
                        it.copy(
                            running = false,
                            submitting = false,
                            submitted = submit,
                            verdict = verdict,
                            stars = judge.stars(verdict, it.paidHints).takeIf { stars -> stars.solved },
                            tab = if (verdict.compileErrors.isEmpty()) Tab.TESTS else Tab.CODE,
                            // Only a submit is worth celebrating: passing the examples is not solving it.
                            effect =
                                when {
                                    !verdict.passed -> Effect.FAILED
                                    submit -> Effect.PASSED
                                    else -> Effect.EXAMPLES_PASSED
                                },
                        )
                    }
                }
            }
    }
}
