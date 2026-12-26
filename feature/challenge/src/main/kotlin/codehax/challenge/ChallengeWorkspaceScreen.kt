@file:OptIn(ExperimentalMaterial3Api::class)

package codehax.challenge

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import codehax.analysis.Metrics
import codehax.content.Challenge
import codehax.content.Localized
import codehax.design.CodeFont
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.scanlines
import codehax.editor.CodeEditor
import codehax.i18n.Messages
import codehax.lang.SourceFile
import codehax.design.R as DesignR

private val LOOP_KEYS =
    listOf("for", "if", "end", "then", "do", "(", ")", "[", "]", "+=", "+", "-", "=", ">", "<", "return", "let")
private val CLASS_KEYS =
    listOf(
        "class",
        "init",
        "func",
        "self.",
        "private",
        "return",
        "end",
        "(",
        ")",
        ":",
        "=",
        "+",
        "-",
        ">",
        "if",
        "then",
    )

private val REFACTOR_KEYS =
    listOf("func", "return", "end", "let", "sum(", "max(", "filter(", "fn(", "->", "(", ")", ",", "+", ">")

/** The symbol bar offers what the challenge is likely to need. */
private fun keys(challenge: Challenge): List<String> =
    when (challenge.type) {
        "api" -> CLASS_KEYS
        "refactor" -> REFACTOR_KEYS
        "tdd" ->
            listOfNotNull("test", "expect(", challenge.signature?.let { "${it.name}(" }) +
                listOf(".toBe(", "true", "false", "end", "\"", "(", ")")
        else -> LOOP_KEYS
    }

private val ACTS = listOf("I", "II", "III", "IV", "V")

private val CHAPTERS =
    mapOf(
        "loops" to R.string.chapter_loops,
        "strings" to R.string.chapter_strings,
        "encapsulation" to R.string.chapter_encapsulation,
        "open_closed" to R.string.chapter_open_closed,
        "testing" to R.string.chapter_testing,
        "liskov" to R.string.chapter_liskov,
        "refactoring" to R.string.chapter_refactoring,
    )

/** For example "Act II · Encapsulation". */
@Composable
private fun subtitle(challenge: Challenge): String {
    val act = stringResource(R.string.act, ACTS[challenge.act - 1])
    val chapter = CHAPTERS[challenge.chapter] ?: return act
    return "$act · ${stringResource(chapter)}"
}

@Composable
internal fun language(): String = if (LocalConfiguration.current.locales[0].language == "es") "es" else "en"

@Composable
internal fun Localized.text(): String = if (language() == "es") es else en

@Composable
fun ChallengeWorkspaceScreen(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onBack: () -> Unit,
) {
    val style = LocalStyle.current
    var picking by rememberSaveable { mutableStateOf(false) }
    val shake = rememberShake(state.effect == Effect.FAILED) { onEvent(ChallengeEvent.EffectShown) }

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        BoxWithConstraints(Modifier.safeDrawingPadding().imePadding()) {
            // In landscape or with little room left by the keyboard, the code needs the height:
            // the title goes, and Run moves up beside the tabs.
            val short = maxHeight < 480.dp
            // A landscape keyboard leaves room for the code and nothing else.
            val tiny = maxHeight < 200.dp
            // While the stars are up, a screen reader must not reach what they cover.
            val covered = if (state.starsOpen) Modifier.clearAndSetSemantics {} else Modifier
            Column(Modifier.fillMaxSize().offset(x = shake.value.dp).then(covered)) {
                when {
                    tiny -> Unit
                    short ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Tabs(state.tab) { onEvent(ChallengeEvent.TabSelected(it)) } }
                            ThemeButton { picking = true }
                            ActionButton(
                                false,
                                state,
                                onEvent,
                                Modifier.padding(end = 6.dp).width(56.dp),
                                compact = true,
                            )
                            ActionButton(
                                true,
                                state,
                                onEvent,
                                Modifier.padding(end = 8.dp).width(56.dp),
                                compact = true,
                            )
                        }
                    else -> {
                        Header(state.challenge, onBack, onTheme = { picking = true })
                        Tabs(state.tab) { onEvent(ChallengeEvent.TabSelected(it)) }
                    }
                }
                Panes(state, onEvent, showTools = !tiny, Modifier.weight(1f))
                if (state.hintOpen) HintCard(state) { onEvent(ChallengeEvent.HintClosed) }
                if (!short) BottomBar(state, onEvent)
            }
            if (state.effect == Effect.PASSED) Celebration { onEvent(ChallengeEvent.EffectShown) }
            val stars = state.stars
            if (state.starsOpen && stars != null) {
                CodeStars(
                    stars = stars,
                    challenge = state.challenge,
                    hintsUsed = state.hintsShown,
                    onClose = { onEvent(ChallengeEvent.StarsClosed) },
                    onImprove = { onEvent(ChallengeEvent.Improve) },
                )
            }
        }
    }
    if (picking) ThemeSheet(theme, onThemeChange) { picking = false }
}

/** One soft shake when an attempt fails. [onShown] is called once it is over. */
@Composable
internal fun rememberShake(
    failed: Boolean,
    onShown: () -> Unit,
): Animatable<Float, *> {
    val offset = remember { Animatable(0f) }
    val still = LocalReducedMotion.current
    LaunchedEffect(failed) {
        if (!failed) return@LaunchedEffect
        if (!still) {
            offset.animateTo(
                0f,
                keyframes {
                    durationMillis = DurationTokens.shakeMs
                    -9f at 60
                    8f at 120
                    -5f at 180
                    3f at 240
                },
            )
        }
        onShown()
    }
    return offset
}

@Composable
internal fun ThemeSheet(
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = LocalStyle.current.colors.surface) {
        ThemePicker(theme) {
            onThemeChange(it)
            onClose()
        }
    }
}

@Composable
internal fun Header(
    challenge: Challenge,
    onBack: () -> Unit,
    onTheme: () -> Unit,
) {
    val style = LocalStyle.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onBack) { Icon(painterResource(DesignR.drawable.ic_back), stringResource(R.string.back)) }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            val title = challenge.title.text()
            Text(
                if (style.id == ThemeId.TERMINAL) "> $title" else title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle(challenge),
                style = MaterialTheme.typography.bodySmall,
                color = style.colors.muted,
            )
        }
        ThemeButton(onTheme)
    }
}

@Composable
private fun ThemeButton(onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(DesignR.drawable.ic_settings), stringResource(R.string.theme_settings)) }
}

@Composable
private fun Tabs(
    selected: Tab,
    onSelect: (Tab) -> Unit,
) {
    val colors = LocalStyle.current.colors
    val items: @Composable () -> Unit = {
        Tab.entries.forEach {
            val label =
                when (it) {
                    Tab.PROBLEM -> R.string.tab_problem
                    Tab.CODE -> R.string.tab_code
                    Tab.TESTS -> R.string.tab_tests
                    Tab.OUTPUT -> R.string.tab_output
                }
            Tab(
                selected = it == selected,
                onClick = { onSelect(it) },
                selectedContentColor = colors.accent,
                unselectedContentColor = colors.muted,
                text = {
                    Text(
                        stringResource(label),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
            )
        }
    }
    // With large text the four names no longer fit side by side, so the row scrolls.
    if (LocalDensity.current.fontScale > 1.3f) {
        PrimaryScrollableTabRow(selected.ordinal, containerColor = colors.bg, edgePadding = 0.dp) { items() }
    } else {
        PrimaryTabRow(selected.ordinal, containerColor = colors.bg) { items() }
    }
}

@Composable
private fun Panes(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    showTools: Boolean,
    modifier: Modifier,
) {
    val still = LocalReducedMotion.current
    AnimatedContent(
        targetState = state.tab,
        transitionSpec = {
            val time = if (still) 0 else DurationTokens.tabMs
            val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
            (fadeIn(tween(time)) + slideInHorizontally(tween(time)) { direction * it / 8 }) togetherWith
                (fadeOut(tween(time)) + slideOutHorizontally(tween(time)) { -direction * it / 8 })
        },
        modifier = modifier,
        label = "tab",
    ) { tab ->
        when (tab) {
            Tab.PROBLEM -> ProblemPane(state.challenge)
            Tab.CODE -> CodePane(state, onEvent, showTools)
            Tab.TESTS -> TestsPane(state, onEvent)
            Tab.OUTPUT -> OutputPane(state)
        }
    }
}

@Composable
private fun CodePane(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    showTools: Boolean,
) {
    val colors = LocalStyle.current.colors
    val error = state.verdict?.compileErrors?.firstOrNull()
    Column(Modifier.fillMaxSize()) {
        CodeEditor(
            value = state.code,
            onValueChange = { onEvent(ChallengeEvent.CodeChanged(it)) },
            label = stringResource(R.string.code_field),
            errorLine = error?.span?.line,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        if (!showTools) return@Column
        if (error != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    "✘ " + stringResource(R.string.line, error.span.line),
                    color = colors.fail,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    inlineCode(Messages.format(error, LocalConfiguration.current.locales[0])),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        state.challenge.stars.quality?.maxTokens?.let { par ->
            val size = remember(state.code.text) { Metrics.tokens(listOf(SourceFile("main.hax", state.code.text))) }
            SizeBar(size, par)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .horizontalScroll(rememberScrollState())
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconKey(
                DesignR.drawable.ic_undo,
                stringResource(R.string.undo),
                state.canUndo,
            ) { onEvent(ChallengeEvent.Undo) }
            IconKey(
                DesignR.drawable.ic_redo,
                stringResource(R.string.redo),
                state.canRedo,
            ) { onEvent(ChallengeEvent.Redo) }
            keys(state.challenge).forEach { key ->
                // Words get a space after them so the next one can be typed straight away.
                Key(key) { onEvent(ChallengeEvent.KeyPressed(if (key.last().isLetter()) "$key " else key)) }
            }
        }
    }
}

@Composable
private fun Key(
    label: String,
    onClick: () -> Unit,
) = KeyFrame(true, onClick) { Text(label, fontFamily = CodeFont) }

@Composable
private fun IconKey(
    icon: Int,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) = KeyFrame(enabled, onClick) { Icon(painterResource(icon), description, Modifier.size(20.dp)) }

@Composable
private fun KeyFrame(
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = style.cardShape,
        border = BorderStroke(1.dp, style.colors.line),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = style.colors.bg,
                contentColor = style.colors.text,
                disabledContentColor = style.colors.muted.copy(alpha = 0.6f),
            ),
        contentPadding = ButtonDefaults.TextButtonContentPadding,
        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
    ) { content() }
}

@Composable
private fun HintCard(
    state: ChallengeUiState,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    val hint = state.challenge.hints[state.hintsShown - 1]
    Card(
        onClick = onClose,
        shape = style.cardShape,
        border = BorderStroke(1.dp, style.colors.hint),
        colors = CardDefaults.cardColors(containerColor = style.colors.surface),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(14.dp).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.hint_of, state.hintsShown, state.challenge.hints.size),
                style = MaterialTheme.typography.titleSmall,
                color = style.colors.hint,
            )
            Text(inlineCode(hint.text()), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * "Run" or "Submit". The filled one is the next thing to do: Run at first, Submit once the examples
 * pass. While it runs, the button that started it stops it.
 *
 * @param compact only the icon, for when there is little room
 */
@Composable
private fun ActionButton(
    submit: Boolean,
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    modifier: Modifier,
    compact: Boolean = false,
) {
    val style = LocalStyle.current
    val busy = state.running && state.submitting == submit
    val examplesPass = state.verdict?.passed == true
    val filled = !state.running && submit == examplesPass
    val time = if (LocalReducedMotion.current) 0 else DurationTokens.runButtonMs
    val container by animateColorAsState(
        if (filled) style.colors.accent else style.colors.surface,
        tween(time),
        label = "action",
    )
    val label =
        stringResource(
            if (busy) {
                R.string.stop
            } else if (submit) {
                R.string.submit
            } else {
                R.string.run
            },
        )
    val icon =
        when {
            busy -> DesignR.drawable.ic_stop
            submit -> DesignR.drawable.ic_check
            else -> DesignR.drawable.ic_play
        }
    // With large text the words need the room the icons take.
    val showIcon = compact || LocalDensity.current.fontScale <= 1.3f
    Column(modifier) {
        Button(
            onClick = {
                onEvent(
                    when {
                        busy -> ChallengeEvent.Stop
                        submit -> ChallengeEvent.Submit
                        else -> ChallengeEvent.Run
                    },
                )
            },
            enabled = busy || !state.running,
            shape = style.buttonShape,
            border = if (filled) null else BorderStroke(1.dp, style.colors.accent),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = container,
                    contentColor = if (filled) style.colors.onAccent else style.colors.accent,
                    disabledContainerColor = style.colors.surface,
                    disabledContentColor = style.colors.muted,
                ),
            contentPadding = PaddingValues(horizontal = 6.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
        ) {
            if (showIcon) {
                Icon(painterResource(icon), if (compact) label else null, Modifier.size(20.dp))
            }
            if (!compact) Text(label, Modifier.padding(start = if (showIcon) 4.dp else 0.dp), maxLines = 1)
        }
        if (busy) Progress()
    }
}

@Composable
private fun BottomBar(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
) {
    val style = LocalStyle.current
    val large = LocalDensity.current.fontScale > 1.3f
    val hint: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedButton(
            onClick = { onEvent(ChallengeEvent.Hint) },
            shape = style.buttonShape,
            border = BorderStroke(1.dp, style.colors.line),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.hint),
            contentPadding = PaddingValues(horizontal = 6.dp),
            modifier = modifier.defaultMinSize(minWidth = 76.dp, minHeight = 52.dp),
        ) { Text(stringResource(R.string.hint), maxLines = 1) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!large) hint(Modifier)
            ActionButton(false, state, onEvent, Modifier.weight(1f))
            ActionButton(true, state, onEvent, Modifier.weight(1f))
        }
        // Three words do not fit side by side once the text is large.
        if (large) hint(Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun ColumnScope.Progress() {
    val colors = LocalStyle.current.colors
    val modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.CenterHorizontally)
    if (LocalReducedMotion.current) {
        Box(modifier.background(colors.accent))
    } else {
        LinearProgressIndicator(modifier = modifier, color = colors.accent, trackColor = Color.Transparent)
    }
}

@Composable
internal fun ThemePicker(
    selected: ThemeId,
    onSelect: (ThemeId) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
            .selectableGroup(),
    ) {
        Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
        ThemeId.entries.forEach {
            val name =
                when (it) {
                    ThemeId.TERMINAL -> R.string.theme_terminal
                    ThemeId.RELAY -> R.string.theme_relay
                    ThemeId.STUDIO -> R.string.theme_studio
                }
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .selectable(selected = it == selected, role = Role.RadioButton) { onSelect(it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = it == selected, onClick = null)
                Text(stringResource(name), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
