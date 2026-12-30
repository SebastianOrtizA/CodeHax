package codehax.challenge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import codehax.content.Challenge
import codehax.content.Curriculum
import codehax.design.LocalAppSettings
import codehax.editor.Block
import codehax.editor.BlockKind
import codehax.editor.blocksOf
import codehax.editor.readable

/** Blocks are for Act I, where the words of the language are still new. */
internal fun offersBlocks(challenge: Challenge): Boolean =
    challenge.act == 1 && challenge.type == "io" && Curriculum.sideTrack(challenge.chapter) == null

/** A gap to fill: the [index]th of the block on [line]. */
internal data class GapAt(val line: Int, val index: Int)

/** What the block view is showing. It outlives the Code tab, which is taken down when left. */
internal class BlockView(
    shown: Boolean,
) {
    /** Blocks rather than text, when the code allows it. */
    var shown by mutableStateOf(shown)

    /** Blocks were asked for while the code could not be read. */
    var refused by mutableStateOf(false)

    /** The tools for the block under the cursor are out. */
    var selected by mutableStateOf(false)
    var open by mutableStateOf<GapAt?>(null)
}

/** What [BlockView] is for the code as it is now; [blocks] is null when it is to be shown as text. */
internal class Blocks(
    val view: BlockView,
    val blocks: List<Block>?,
) {
    fun canShow(code: String): Boolean = readable(code) && blocksOf(code) != null
}

@Composable
internal fun rememberBlocks(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    offered: Boolean,
): Blocks? {
    if (!offered || state.locked) return null
    val wanted = LocalAppSettings.current.blocks
    val code = state.code.text
    val blocks = remember(code, state.challenge) { blocksOf(code, state.challenge.signature?.name) }
    // Only on the way in: once in blocks, a half-typed gap must not throw the player out.
    var saved by rememberSaveable(state.challenge.id, state.file) {
        mutableStateOf(wanted && blocks != null && readable(code))
    }
    val view = remember(state.challenge.id, state.file) { BlockView(saved) }
    LaunchedEffect(view.shown) { saved = view.shown }
    // Asked for, but the code cannot be read: say why, and leave the player in the text.
    LaunchedEffect(view) { view.refused = wanted && !view.shown }
    // Ends that stop matching, as an undo can leave them, mean text again.
    if (blocks == null && view.shown) view.shown = false
    val showing = view.shown && wanted && blocks != null

    LaunchedEffect(showing) {
        // A cursor nobody has moved waits after the last `end`; blocks start inside the function.
        if (showing && state.code.selection.start == code.length) {
            val head = blocks?.firstOrNull { it.fixed && it.kind == BlockKind.HEAD }
            if (head != null) onEvent(ChallengeEvent.CursorMoved(head.line))
        }
    }
    return Blocks(view, blocks.takeIf { showing })
}
