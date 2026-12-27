package codehax.toolkit

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import codehax.analysis.ToolCheck
import codehax.analysis.ToolReport
import codehax.data.SavedTool
import codehax.data.ToolStore
import codehax.editor.EditorHistory
import codehax.editor.insert
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A saved tool as the list shows it. */
data class ToolCard(
    val name: String,
    val source: String,
    val report: ToolReport,
    /** By how many challenges it is imported. */
    val uses: Int,
)

/** The tool being written. */
data class ToolDraft(
    /** The name it is saved under, or null while it is new. */
    val saved: String?,
    val code: TextFieldValue,
    /** What the last check found; null when the code has changed since. */
    val report: ToolReport? = null,
    /** The check has just refused it: shake once. */
    val refused: Boolean = false,
    /** It has just been saved under this name, which is announced until the player moves on. */
    val justSaved: String? = null,
    val askingDelete: Boolean = false,
)

data class ToolkitUiState(
    /** Null while they are being read. */
    val tools: List<ToolCard>? = null,
    val failed: Boolean = false,
    /** The player has not got far enough to make tools. */
    val locked: Boolean = false,
    val draft: ToolDraft? = null,
    /** The tool saved last, which the list points out. */
    val fresh: String? = null,
)

sealed interface ToolkitEvent {
    /** The toolkit has come on screen. [code] is something to start a new tool from. */
    data class Shown(
        val unlocked: Boolean,
        val code: String? = null,
    ) : ToolkitEvent

    data object Retry : ToolkitEvent

    data object New : ToolkitEvent

    data class Open(val name: String) : ToolkitEvent

    data class CodeChanged(val value: TextFieldValue) : ToolkitEvent

    data class KeyPressed(val text: String) : ToolkitEvent

    data object Undo : ToolkitEvent

    data object Save : ToolkitEvent

    data object RefusalShown : ToolkitEvent

    data object SavedSeen : ToolkitEvent

    data object AskDelete : ToolkitEvent

    data object KeepIt : ToolkitEvent

    data object Delete : ToolkitEvent

    /** From a tool back to the list. */
    data object CloseDraft : ToolkitEvent
}

class ToolkitViewModel(
    private val store: ToolStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ToolkitUiState())
    val state: StateFlow<ToolkitUiState> = mutableState.asStateFlow()

    private var history = EditorHistory()
    private var unlocked = false

    /** Code of a tool not yet saved, by the name it is saved under, so leaving it loses nothing. */
    private val unsaved = mutableMapOf<String?, String>()

    fun onEvent(event: ToolkitEvent) {
        when (event) {
            is ToolkitEvent.Shown -> {
                unlocked = event.unlocked
                mutableState.update { it.copy(draft = event.code?.let { code -> draft(null, code) }, fresh = null) }
                load()
            }
            ToolkitEvent.Retry -> load()
            ToolkitEvent.New -> open(null, unsaved[null].orEmpty())
            is ToolkitEvent.Open -> {
                val card = state.value.tools?.find { it.name == event.name } ?: return
                open(card.name, unsaved[card.name] ?: card.source)
            }
            is ToolkitEvent.CodeChanged -> edit(event.value)
            is ToolkitEvent.KeyPressed -> state.value.draft?.let { edit(it.code.insert(event.text)) }
            ToolkitEvent.Undo -> state.value.draft?.let { show(history.undo(it.code)) }
            ToolkitEvent.Save -> save()
            ToolkitEvent.RefusalShown -> change { it.copy(refused = false) }
            ToolkitEvent.SavedSeen -> {
                mutableState.update { it.copy(draft = null, fresh = it.draft?.justSaved) }
                load()
            }
            ToolkitEvent.AskDelete -> change { it.copy(askingDelete = true) }
            ToolkitEvent.KeepIt -> change { it.copy(askingDelete = false) }
            ToolkitEvent.Delete -> delete()
            ToolkitEvent.CloseDraft -> mutableState.update { it.copy(draft = null) }
        }
    }

    private fun change(block: (ToolDraft) -> ToolDraft) =
        mutableState.update { state -> state.copy(draft = state.draft?.let(block)) }

    private fun draft(
        saved: String?,
        code: String,
    ): ToolDraft {
        history = EditorHistory()
        // A tool already saved shows what its checks found; new code has nothing to show yet.
        val report = if (saved == null) null else check(saved, code)
        return ToolDraft(saved, TextFieldValue(code, TextRange(code.length)), report)
    }

    private fun open(
        saved: String?,
        code: String,
    ) = mutableState.update { it.copy(draft = draft(saved, code), fresh = null) }

    private fun edit(value: TextFieldValue) {
        val current = state.value.draft ?: return
        history.record(current.code, value)
        show(value)
    }

    private fun show(value: TextFieldValue) =
        change {
            val changed = value.text != it.code.text
            if (changed) unsaved[it.saved] = value.text
            it.copy(code = value, report = if (changed) null else it.report)
        }

    private fun check(
        saved: String?,
        code: String,
    ): ToolReport {
        val others =
            state.value.tools
                .orEmpty()
                .map { it.name }
                .filter { it != saved }
        return ToolCheck.check(code, others.toSet())
    }

    private fun save() {
        val draft = state.value.draft ?: return
        if (draft.justSaved != null) return
        val report = check(draft.saved, draft.code.text)
        val name = report.name
        if (!report.ok || name == null) {
            change { it.copy(report = report, refused = true) }
            return
        }
        store.saveTool(name, draft.code.text, replaces = draft.saved)
        unsaved -= draft.saved
        change { it.copy(saved = name, report = report, justSaved = name) }
    }

    private fun delete() {
        val name = state.value.draft?.saved ?: return
        store.deleteTool(name)
        unsaved -= name
        mutableState.update { it.copy(draft = null) }
        load()
    }

    private fun load() {
        mutableState.update { it.copy(failed = false) }
        viewModelScope.launch {
            try {
                val uses = store.toolUses()
                val cards =
                    store.loadTools().map { tool: SavedTool ->
                        ToolCard(tool.name, tool.source, ToolCheck.check(tool.source), uses[tool.name] ?: 0)
                    }
                mutableState.update { it.copy(tools = cards, locked = !unlocked && cards.isEmpty()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(failed = true) }
            }
        }
    }
}
