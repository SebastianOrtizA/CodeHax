package codehax.codex

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class CodexSection(
    @StringRes val title: Int,
) {
    WORDS(R.string.codex_words),
    IDEAS(R.string.codex_ideas),
    LESSONS(R.string.codex_lessons),
    ERRORS(R.string.codex_errors),
}

/**
 * @property query what is being searched for, in every section at once
 * @property open the entry showing what is under it
 * @property locked the chapter a locked entry was just asked about
 */
data class CodexUiState(
    val section: CodexSection = CodexSection.WORDS,
    val query: String = "",
    val open: String? = null,
    val locked: String? = null,
)

sealed interface CodexEvent {
    data class SectionSelected(
        val section: CodexSection,
    ) : CodexEvent

    data class Searched(
        val query: String,
    ) : CodexEvent

    data class Toggled(
        val id: String,
    ) : CodexEvent

    data class LockedTapped(
        val chapter: String,
    ) : CodexEvent

    data object NoticeShown : CodexEvent
}

/** Keeps the player's place in the Codex while they are away from it. */
class CodexViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(CodexUiState())
    val state: StateFlow<CodexUiState> = mutableState.asStateFlow()

    fun onEvent(event: CodexEvent) =
        mutableState.update {
            when (event) {
                is CodexEvent.SectionSelected -> it.copy(section = event.section, open = null)
                is CodexEvent.Searched -> it.copy(query = event.query, open = null)
                is CodexEvent.Toggled -> it.copy(open = event.id.takeIf { id -> id != it.open })
                is CodexEvent.LockedTapped -> it.copy(locked = event.chapter)
                CodexEvent.NoticeShown -> it.copy(locked = null)
            }
        }
}
