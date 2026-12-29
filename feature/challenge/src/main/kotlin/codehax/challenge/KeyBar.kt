package codehax.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import codehax.design.CodeFont
import codehax.design.Cue
import codehax.design.LocalAppSettings
import codehax.design.LocalCodeTemplates
import codehax.design.LocalStyle
import codehax.design.rememberCue
import codehax.editor.BLANK
import codehax.editor.Branch
import codehax.editor.Completion
import codehax.editor.ifAround
import codehax.design.R as DesignR

private val GAP = 6.dp
private val KEY_SIZE = 48.dp

private enum class KeyKind { PLAIN, ACTION, FILLED, NEW }

/**
 * The words the player has learned, and the symbols. No key is ever cut off: words that do not fit
 * stay in the word list, and symbols that do not fit go on further pages.
 *
 * @param withUndo put undo and redo here, for when there is no header to hold them
 */
@Composable
internal fun KeyBar(
    state: ChallengeUiState,
    completion: Completion?,
    onEvent: (ChallengeEvent) -> Unit,
    onAllWords: () -> Unit,
    withUndo: Boolean,
    onTools: () -> Unit,
    /** Mark the words of the current chapter that are not in the code yet. */
    marksNew: Boolean = true,
) {
    val colors = LocalStyle.current.colors
    val templates = LocalCodeTemplates.current.on
    val challenge = state.challenge
    val code = state.code.text
    val block = remember(code, state.code.selection) { ifAround(state.code) }
    val words = remember(challenge) { barWords(challenge) }
    val known = remember(challenge) { learned(challenge) }
    val typed = remember(code) { Regex("""[A-Za-z_]+""").findAll(code).map { it.value }.toSet() }

    Column(
        Modifier.fillMaxWidth().background(colors.surface).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(GAP),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            WholeKeys(Modifier.weight(1f)) {
                if (BLANK in code) {
                    Key(
                        stringResource(R.string.next_blank) + " ▸",
                        kind = KeyKind.FILLED,
                        description = stringResource(R.string.next_blank_spoken),
                    ) { onEvent(ChallengeEvent.NextBlank) }
                }
                // While a name is being typed, the ways to finish it take the words' place.
                if (completion != null) {
                    Suggestions(completion, onEvent)
                    return@WholeKeys
                }
                if (state.toolkit) {
                    Key(
                        "import ▾",
                        kind = KeyKind.ACTION,
                        description = stringResource(R.string.tools_title),
                        onClick = onTools,
                    )
                }
                if (block != null && known.any { it.text == "elif" }) {
                    Key(
                        "+ elif",
                        kind = KeyKind.ACTION,
                    ) { onEvent(ChallengeEvent.BranchPressed(Branch.ELIF, templates)) }
                    if (block.elseLine == null) {
                        Key("+ else", kind = KeyKind.ACTION) {
                            onEvent(ChallengeEvent.BranchPressed(Branch.ELSE, templates))
                        }
                    }
                }
                words.forEach { word ->
                    // New until the player has it in their code.
                    val new =
                        marksNew && word !in typed && known.any { it.text == word && it.chapter == challenge.chapter }
                    Key(
                        word,
                        kind = if (new) KeyKind.NEW else KeyKind.PLAIN,
                        description = if (new) stringResource(R.string.words_new_spoken, word) else null,
                        holdLabel = stringResource(R.string.words_only),
                        onHold = { onEvent(ChallengeEvent.WordPressed(word, template = false)) },
                    ) { onEvent(ChallengeEvent.WordPressed(word, templates)) }
                }
                barExtras(challenge).forEach { extra ->
                    Key(extra) { onEvent(ChallengeEvent.KeyPressed(extra)) }
                }
            }
            Key("⋯", description = stringResource(R.string.words_all), onClick = onAllWords)
        }
        val picked = state.helpers.picked
        if (picked == null) {
            Symbols(state, onEvent, withUndo)
        } else {
            HelperKeys(picked) { onEvent(ChallengeEvent.Refactor(it)) }
        }
    }
}

/** A row of suggestions alone, for when there is no room for the rest of the keys. */
@Composable
internal fun SuggestionBar(
    completion: Completion,
    onEvent: (ChallengeEvent) -> Unit,
) {
    WholeKeys(
        Modifier
            .fillMaxWidth()
            .background(LocalStyle.current.colors.surface)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) { Suggestions(completion, onEvent) }
}

@Composable
private fun Suggestions(
    completion: Completion,
    onEvent: (ChallengeEvent) -> Unit,
) {
    val colors = LocalStyle.current.colors
    val templates = LocalCodeTemplates.current.on
    completion.suggestions.forEach { suggestion ->
        val spoken = stringResource(R.string.challenge_suggestion, suggestion.name)
        KeyFrame(Modifier, colors.accent, colors.bg, onClick = {
            onEvent(ChallengeEvent.Suggested(completion.typed, suggestion, templates))
        }) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.accent)) { append(completion.typed) }
                    append(suggestion.label.removePrefix(completion.typed))
                },
                Modifier
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .semantics { contentDescription = spoken },
                style =
                    MaterialTheme.typography.bodyMedium.merge(
                        TextStyle(fontFamily = CodeFont, fontFeatureSettings = "liga 0, calt 0"),
                    ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun Symbols(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    withUndo: Boolean,
) {
    val symbols = remember(state.challenge) { barSymbols(state.challenge) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fixed = if (withUndo) 2 else 0
        val slots = (((maxWidth + GAP) / (KEY_SIZE + GAP)).toInt() - fixed).coerceAtLeast(2)
        // One slot turns the page when they do not all fit.
        val pages = symbols.chunked(if (symbols.size > slots) slots - 1 else slots)
        val shown = pages[page % pages.size]
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            if (withUndo) {
                IconKey(
                    DesignR.drawable.ic_undo,
                    stringResource(R.string.undo),
                    state.canUndo,
                    Modifier.weight(1f).fillMaxHeight(),
                ) {
                    onEvent(ChallengeEvent.Undo)
                }
                IconKey(
                    DesignR.drawable.ic_redo,
                    stringResource(R.string.redo),
                    state.canRedo,
                    Modifier.weight(1f).fillMaxHeight(),
                ) {
                    onEvent(ChallengeEvent.Redo)
                }
            }
            shown.forEach { symbol ->
                Key(symbol, Modifier.weight(1f)) { onEvent(ChallengeEvent.KeyPressed(symbol)) }
            }
            if (pages.size > 1) {
                // Empty slots keep the keys the same width on every page.
                repeat(pages.first().size - shown.size) { Spacer(Modifier.weight(1f)) }
                Key(
                    "›",
                    Modifier.weight(1f),
                    kind = KeyKind.ACTION,
                    description = stringResource(R.string.more_symbols),
                ) { page = (page + 1) % pages.size }
            }
        }
    }
}

/** A row of as many whole children as fit, in order, stretched to fill it. */
@Composable
private fun WholeKeys(
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { measurables, constraints ->
    val gap = GAP.roundToPx()
    val height = KEY_SIZE.roundToPx()
    val widths = mutableListOf<Int>()
    var used = -gap
    for (measurable in measurables) {
        val width = measurable.maxIntrinsicWidth(height).coerceAtLeast(height)
        if (used + gap + width > constraints.maxWidth) break
        used += gap + width
        widths += width
    }
    val spare = constraints.maxWidth - used
    val placeables =
        widths.mapIndexed { i, width ->
            val extra = spare / widths.size + if (i < spare % widths.size) 1 else 0
            val measurable = measurables[i]
            measurable.measure(
                Constraints.fixed(width + extra, measurable.maxIntrinsicHeight(width + extra).coerceAtLeast(height)),
            )
        }
    layout(constraints.maxWidth, placeables.maxOfOrNull { it.height } ?: height) {
        var x = 0
        placeables.forEach {
            it.placeRelative(x, 0)
            x += it.width + gap
        }
    }
}

@Composable
private fun Key(
    label: String,
    modifier: Modifier = Modifier,
    kind: KeyKind = KeyKind.PLAIN,
    description: String? = null,
    holdLabel: String? = null,
    onHold: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val border =
        when (kind) {
            KeyKind.PLAIN -> colors.line
            KeyKind.ACTION, KeyKind.FILLED -> colors.accent
            KeyKind.NEW -> colors.hint
        }
    val text =
        when (kind) {
            KeyKind.FILLED -> colors.onAccent
            KeyKind.ACTION -> colors.accent
            else -> colors.text
        }
    KeyFrame(
        modifier,
        border,
        if (kind == KeyKind.FILLED) colors.accent else colors.bg,
        onClick,
        holdLabel,
        onHold,
    ) {
        Text(
            label,
            Modifier
                .padding(horizontal = 4.dp, vertical = 12.dp)
                .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description }),
            color = text,
            // Ligatures would join `!=` and `>=` into one sign that nobody can type.
            style =
                MaterialTheme.typography.bodyMedium.merge(
                    TextStyle(fontFamily = CodeFont, fontFeatureSettings = "liga 0, calt 0"),
                ),
            maxLines = 1,
            softWrap = false,
        )
        if (kind == KeyKind.NEW) NewMark(Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun NewMark(modifier: Modifier) {
    val colors = LocalStyle.current.colors
    Text(
        stringResource(R.string.words_new),
        modifier
            .padding(1.dp)
            .background(colors.hint, LocalStyle.current.cardShape)
            .padding(horizontal = 3.dp)
            // The key's own description already says it is new.
            .clearAndSetSemantics {},
        color = colors.bg,
        fontSize = 8.sp,
        lineHeight = 10.sp,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun IconKey(
    icon: Int,
    description: String,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    KeyFrame(modifier, colors.line, colors.bg, onClick, enabled = enabled) {
        Icon(
            painterResource(icon),
            description,
            Modifier.padding(14.dp).size(20.dp),
            tint = if (enabled) colors.text else colors.muted.copy(alpha = 0.6f),
        )
    }
}

@Composable
private fun KeyFrame(
    modifier: Modifier,
    border: Color,
    fill: Color,
    onClick: () -> Unit,
    holdLabel: String? = null,
    onHold: (() -> Unit)? = null,
    enabled: Boolean = true,
    minSize: Dp = KEY_SIZE,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val shape = LocalStyle.current.cardShape
    val cue = rememberCue()
    val vibration = LocalAppSettings.current.vibration
    Box(
        modifier
            .defaultMinSize(minWidth = minSize, minHeight = minSize)
            .widthIn(min = minSize)
            .background(fill, shape)
            .border(1.dp, border, shape)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = holdLabel,
                onLongClick = onHold,
                // Holding a key already vibrates by itself.
                hapticFeedbackEnabled = vibration,
                onClick = {
                    cue(Cue.KEY)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
