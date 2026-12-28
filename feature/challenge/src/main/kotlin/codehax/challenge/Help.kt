package codehax.challenge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import codehax.design.BottomPanel
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.inlineCode
import codehax.editor.Completion
import codehax.editor.completion
import codehax.i18n.Explanations
import codehax.i18n.Messages
import codehax.lang.Hax

/** What could finish the name being typed in the open file. */
internal fun completionFor(state: ChallengeUiState): Completion? {
    if (state.locked) return null
    val words = learned(state.challenge).map { it.text }
    // A built-in is only offered once the word it goes with has been taught.
    val needs = mapOf("map" to "fn", "filter" to "fn", "reduce" to "fn", "Error" to "throw")
    val builtins =
        Hax.builtinNames.filter {
            it != "expect" && it !in state.challenge.bannedBuiltins && needs[it]?.let(words::contains) != false
        }
    val others = state.allFiles.filter { it.name != state.file }.map { it.code.text }
    return completion(state.code, others, words, builtins)
}

/**
 * The error under the code, with the ways to deal with it.
 *
 * @param file named when the challenge has more than one
 * @param compact one line and two small buttons, for when there is little room
 * @param onExplain null when there is nothing more to say about it
 */
@Composable
internal fun ErrorBanner(
    file: String?,
    line: Int,
    message: AnnotatedString,
    compact: Boolean,
    onJump: () -> Unit,
    onExplain: (() -> Unit)?,
) {
    val colors = LocalStyle.current.colors
    val where =
        "✘ " +
            if (file == null) {
                stringResource(R.string.line, line)
            } else {
                stringResource(R.string.challenge_file_line, file, line)
            }
    val jump = stringResource(R.string.challenge_jump)
    val explain = stringResource(R.string.challenge_explain)
    // With large text the two names do not fit side by side.
    val stacked = !compact && LocalDensity.current.fontScale > 1.3f

    @Composable
    fun said(modifier: Modifier) =
        Column(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(where, color = colors.fail, style = MaterialTheme.typography.titleSmall)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (compact) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
        }

    @Composable
    fun actions(each: Modifier) {
        HelpButton(if (compact) "↧" else jump, colors.accent, onJump, each, jump.takeIf { compact })
        if (onExplain != null) {
            HelpButton(if (compact) "?" else explain, colors.line, onExplain, each, explain.takeIf { compact })
        }
    }

    val frame = Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 12.dp, vertical = 8.dp)
    when {
        compact ->
            Row(frame, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                said(Modifier.weight(1f))
                actions(Modifier)
            }
        stacked ->
            Column(frame) {
                said(Modifier)
                actions(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        else ->
            Column(frame) {
                said(Modifier)
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { actions(Modifier.weight(1f)) }
            }
    }
}

@Composable
private fun HelpButton(
    text: String,
    border: Color,
    onClick: () -> Unit,
    modifier: Modifier,
    description: String? = null,
) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick,
        modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        shape = style.buttonShape,
        border = BorderStroke(1.dp, border),
        colors =
            ButtonDefaults.outlinedButtonColors(
                contentColor = if (border == style.colors.accent) style.colors.accent else style.colors.text,
            ),
    ) {
        Text(
            text,
            if (description == null) Modifier else Modifier.semantics { contentDescription = description },
            // A sign on its own is small at the size of a word.
            style =
                if (description == null) LocalTextStyle.current else MaterialTheme.typography.titleLarge,
        )
    }
}

/** "What does this mean?": the error again, then what it is about with an example. */
@Composable
internal fun ExplanationPanel(
    state: ChallengeUiState,
    side: Boolean,
    onJump: () -> Unit,
    onClose: () -> Unit,
) {
    val error = state.errorHere ?: return
    val style = LocalStyle.current
    val locale = LocalConfiguration.current.locales[0]
    val explanation = remember(error.code, locale) { Explanations.of(error.code, locale) }
    BottomPanel(explanation.title, onClose, side) {
        Text(
            inlineCode(Messages.format(error, locale)),
            style = MaterialTheme.typography.bodyMedium,
            color = style.colors.muted,
        )
        Text(inlineCode(explanation.text), style = MaterialTheme.typography.bodyMedium)
        explanation.wrong?.let { Example(R.string.challenge_example_wrong, "✘ ", style.colors.fail, it) }
        explanation.right?.let { Example(R.string.challenge_example_right, "✔ ", style.colors.pass, it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HelpButton(stringResource(R.string.challenge_jump), style.colors.accent, onJump, Modifier.weight(1f))
            HelpButton(stringResource(R.string.challenge_close), style.colors.line, onClose, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Example(
    title: Int,
    mark: String,
    color: Color,
    code: String,
) {
    val style = LocalStyle.current
    Text(mark + stringResource(title), color = color, style = MaterialTheme.typography.titleSmall)
    Box(
        Modifier
            .fillMaxWidth()
            .background(style.colors.editor, style.cardShape)
            .horizontalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        Text(
            code,
            softWrap = false,
            style =
                MaterialTheme.typography.bodyMedium.merge(
                    TextStyle(fontFamily = CodeFont, fontFeatureSettings = "liga 0, calt 0"),
                ),
        )
    }
}

/** Offers the first hint for nothing, after a few submits that did not pass. */
@Composable
internal fun NudgeCard(onEvent: (ChallengeEvent) -> Unit) {
    val style = LocalStyle.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(style.colors.surface, style.cardShape)
            .border(1.dp, style.colors.hint, style.cardShape)
            .padding(14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "★ " + stringResource(R.string.challenge_nudge_title),
            color = style.colors.hint,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(stringResource(R.string.challenge_nudge_text), style = MaterialTheme.typography.bodyMedium)
        Button(
            { onEvent(ChallengeEvent.FreeHint) },
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            shape = style.buttonShape,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = style.colors.accent,
                    contentColor = style.colors.onAccent,
                ),
        ) { Text(stringResource(R.string.challenge_nudge_show)) }
        HelpButton(
            stringResource(R.string.challenge_nudge_later),
            style.colors.line,
            { onEvent(ChallengeEvent.NudgeDismissed) },
            Modifier.fillMaxWidth(),
        )
    }
}
