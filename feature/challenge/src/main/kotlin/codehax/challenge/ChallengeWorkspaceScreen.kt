@file:OptIn(ExperimentalMaterial3Api::class)

package codehax.challenge

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import codehax.analysis.Metrics
import codehax.content.Challenge
import codehax.content.Curriculum
import codehax.content.Localized
import codehax.content.Onward
import codehax.design.DurationTokens
import codehax.design.LocalAppSettings
import codehax.design.LocalCodeTemplates
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.SettingsSheet
import codehax.design.ThemeButton
import codehax.design.ThemeId
import codehax.design.chapterNameResource
import codehax.design.inlineCode
import codehax.design.language
import codehax.design.rememberShake
import codehax.design.scanlines
import codehax.editor.Branch
import codehax.editor.CodeEditor
import codehax.editor.DesignMemory
import codehax.i18n.Messages
import codehax.lang.Parser
import codehax.lang.Span
import codehax.design.R as DesignR

/** The share of a wide screen for what goes beside the code. */
private const val SIDE = 0.42f
private const val TABS_WITH_DESIGN = 0.7f

/** The most of the screen's height the blocks to add may take; more scrolls. */
private const val TRAY_SHARE = 0.34f

/** A screen lower than this, in dp, has no room for the switch over the text. */
private const val SWITCH_HEIGHT = 600

private val ACTS = listOf("I", "II", "III", "IV", "V")

/** Shown in place of the challenge's own title while it is one task of the placement test. */
class TestTask(
    /** From 0. */
    val index: Int,
    val count: Int,
    val onStop: () -> Unit,
)

/** For example "Act II · Encapsulation". */
@Composable
private fun subtitle(challenge: Challenge): String {
    val act = stringResource(R.string.act, ACTS[challenge.act - 1])
    val chapter = chapterNameResource(challenge.chapter) ?: return act
    if (Curriculum.sideTrack(challenge.chapter) != null) {
        return stringResource(R.string.challenge_side_mission, stringResource(chapter))
    }
    return "$act · ${stringResource(chapter)}"
}

@Composable
internal fun Localized.text(): String = if (language() == "es") es else en

@Composable
fun ChallengeWorkspaceScreen(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onBack: () -> Unit,
    /** Where the challenge leads once solved; null until that is known. */
    onward: Onward? = null,
    onNext: () -> Unit = {},
    /** Opens the toolkit on a new tool made from this code. */
    onSaveTool: (String) -> Unit = {},
    /** Set for the placement test, which gives no stars and leads nowhere by itself. */
    test: TestTask? = null,
    /** Opens the reference over the challenge; null where there is none. */
    onCodex: (() -> Unit)? = null,
) {
    val style = LocalStyle.current
    var importing by rememberSaveable { mutableStateOf(false) }
    val openTools = {
        importing = true
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    var listing by rememberSaveable { mutableStateOf(false) }
    var filing by rememberSaveable { mutableStateOf(false) }
    val templates = LocalCodeTemplates.current.on
    val keyboard = LocalSoftwareKeyboardController.current
    var designing by rememberSaveable { mutableStateOf(false) }
    val designs = remember(state.challenge.id) { DesignMemory() }
    val listDesign = {
        keyboard?.hide()
        designing = true
    }
    val showSpan: (Span) -> Unit = {
        designing = false
        onEvent(ChallengeEvent.ShowLine(it.file, it.line))
    }
    val listWords = {
        keyboard?.hide()
        listing = true
    }
    val listFiles = {
        keyboard?.hide()
        filing = true
    }
    val focus = LocalFocusManager.current
    val codex =
        onCodex?.let { open ->
            {
                // Nothing may go on being typed into the code underneath.
                focus.clearFocus()
                keyboard?.hide()
                open()
            }
        }
    EffectCue(state.effect)
    // Nothing moves for this one, so it is over as soon as it has been heard.
    LaunchedEffect(state.effect) {
        if (state.effect == Effect.EXAMPLES_PASSED) onEvent(ChallengeEvent.EffectShown)
    }
    val shake = rememberShake(state.effect == Effect.FAILED) { onEvent(ChallengeEvent.EffectShown) }

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        BoxWithConstraints(Modifier.safeDrawingPadding().imePadding()) {
            // In landscape or with little room left by the keyboard, the code needs the height:
            // the title goes, and Run moves up beside the tabs.
            // Large text needs that room sooner.
            val short = maxHeight < if (LocalDensity.current.fontScale > 1.3f) 640.dp else 480.dp
            // Room for the code beside the rest: a phone on its side, or a tablet.
            val wide = maxWidth >= 600.dp
            // A landscape keyboard leaves room for the code and nothing else.
            val tiny = maxHeight < if (wide) 240.dp else 200.dp
            // While the stars are up, a screen reader must not reach what they cover.
            val starsOpen = state.starsOpen && test == null
            val explaining = state.explaining && state.errorHere != null
            val covered =
                if (starsOpen ||
                    state.stepping != null ||
                    state.helpers.sheet != null ||
                    listing ||
                    importing ||
                    filing ||
                    designing ||
                    explaining
                ) {
                    Modifier.clearAndSetSemantics {}
                } else {
                    Modifier
                }
            Column(Modifier.fillMaxSize().offset(x = shake.value.dp).then(covered)) {
                val imports = {
                    keyboard?.hide()
                    openTools()
                }
                // A task of the test leads nowhere from here, so it has no stars to show. Its header
                // has no room for undo, which moves to the keys.
                val shown = if (test == null) state else state.copy(stars = null)
                val keysUndo = short || test != null
                val select: (Tab) -> Unit = { onEvent(ChallengeEvent.TabSelected(it)) }
                val solved = onward.takeIf { state.stars != null && test == null }

                @Composable
                fun compactActions() {
                    if (test == null) {
                        // A narrow screen with the keyboard up has no room for it beside the tabs.
                        codex?.takeIf { wide }?.let { CodexButton(it) }
                        ThemeButton { picking = true }
                    } else {
                        StopTestButton(test.onStop)
                    }
                    if (wide) HintButton(state.freeHintOffered, onEvent, Modifier.padding(end = 6.dp))
                    ActionButton(false, state, onEvent, Modifier.padding(end = 6.dp).width(56.dp), compact = true)
                    ActionButton(true, state, onEvent, Modifier.padding(end = 8.dp).width(56.dp), compact = true)
                }

                @Composable
                fun top(withUndo: Boolean) {
                    if (test == null) {
                        Header(state.challenge, onBack, onTheme = { picking = true }) {
                            if (withUndo) UndoRedo(state, onEvent)
                            codex?.let { CodexButton(it) }
                        }
                    } else {
                        TestHeader(test)
                    }
                }

                @Composable
                fun ColumnScope.bottom() {
                    if (state.hintOpen) HintCard(state) { onEvent(ChallengeEvent.HintClosed) }
                    if (!short) {
                        if (solved != null) {
                            OnwardBar(
                                solved,
                                onNext,
                                onBack,
                                Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
                            )
                        }
                        BottomBar(state, onEvent, quiet = solved != null)
                    }
                }

                val hasDesign = state.hasDesign
                // The placement test measures writing code, so it is always text.
                val blocks = rememberBlocks(state, onEvent, test == null && offersBlocks(state.challenge))

                @Composable
                fun code(modifier: Modifier) {
                    // The button's mark follows the code as it is typed.
                    val broken =
                        !wide &&
                            hasDesign &&
                            state.challenge.rules.isNotEmpty() &&
                            rememberDesign(state, designs).breaks.isNotEmpty()
                    val design = DesignButton(broken, listDesign).takeIf { !wide && hasDesign }
                    CodePane(
                        shown,
                        onEvent,
                        !tiny,
                        short,
                        keysUndo,
                        listWords,
                        imports,
                        listFiles,
                        design,
                        blocks,
                        modifier,
                    )
                }

                @Composable
                fun designPane() = DesignPane(rememberDesign(state, designs), showSpan)

                if (!wide) {
                    // There is no tab for the design here; a turned screen can leave it selected.
                    val narrow = if (state.tab == Tab.DESIGN) Tab.CODE else state.tab
                    val tabs = Tab.entries - Tab.DESIGN
                    when {
                        tiny -> Unit
                        short ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { Tabs(narrow, tabs, select) }
                                compactActions()
                            }
                        else -> {
                            top(withUndo = narrow == Tab.CODE)
                            Tabs(narrow, tabs, select)
                        }
                    }
                    Panes(shown.copy(tab = narrow), Modifier.weight(1f), onEvent, { designPane() }) {
                        code(Modifier.fillMaxSize())
                    }
                    bottom()
                } else {
                    // The code is always in sight, so beside it there is no tab for it.
                    val tabs = Tab.entries - Tab.CODE - listOfNotNull(Tab.DESIGN.takeIf { !hasDesign }).toSet()
                    val beside = state.tab.takeIf { it in tabs } ?: Tab.PROBLEM
                    if (!short) top(withUndo = true)
                    if (short && !tiny) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Four names need more of the row than three, at the cost of the title.
                            val crowded = Tab.DESIGN in tabs || codex != null
                            val share = if (crowded) TABS_WITH_DESIGN else SIDE
                            Box(Modifier.weight(share)) { Tabs(beside, tabs, select) }
                            Text(
                                state.challenge.title.text(),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f - share).padding(horizontal = 8.dp),
                            )
                            compactActions()
                        }
                    }
                    Row(Modifier.weight(1f)) {
                        if (!tiny) {
                            Column(Modifier.weight(SIDE).fillMaxHeight()) {
                                if (!short) Tabs(beside, tabs, select)
                                Panes(shown.copy(tab = beside), Modifier.weight(1f), onEvent, { designPane() }) {}
                                bottom()
                            }
                            VerticalDivider(color = style.colors.line)
                        }
                        code(Modifier.weight(1f - SIDE).fillMaxHeight())
                    }
                }
            }
            if (filing) {
                FileList(state, side = wide, onPick = {
                    filing = false
                    onEvent(ChallengeEvent.FileSelected(it))
                }) { filing = false }
            }
            if (designing && !wide) {
                DesignPanel(rememberDesign(state, designs), showSpan) { designing = false }
            }
            if (listing) {
                WordList(
                    state.challenge,
                    onPick = { word ->
                        listing = false
                        val branch = Branch.entries.find { it.word == word }
                        onEvent(
                            if (branch != null) {
                                ChallengeEvent.BranchPressed(branch, templates)
                            } else {
                                ChallengeEvent.WordPressed(word, templates)
                            },
                        )
                    },
                ) { listing = false }
            }
            if (explaining) {
                ExplanationPanel(
                    state,
                    side = wide,
                    onJump = { onEvent(ChallengeEvent.JumpToLine) },
                ) { onEvent(ChallengeEvent.ExplainClosed) }
            }
            if (importing) {
                val source =
                    remember(state.code.text) { toolSource(state.code.text, state.challenge.signature?.name) }
                ToolSheet(
                    state.tools,
                    canSave = source != null,
                    onPick = {
                        importing = false
                        onEvent(ChallengeEvent.ImportPressed(it))
                    },
                    onSave = {
                        importing = false
                        source?.let(onSaveTool)
                    },
                ) { importing = false }
            }
            if (state.effect == Effect.PASSED) Celebration { onEvent(ChallengeEvent.EffectShown) }
            val stars = state.stars
            if (starsOpen && stars != null) {
                CodeStars(
                    stars = stars,
                    challenge = state.challenge,
                    hintsUsed = state.paidHints,
                    onward = onward ?: Onward.Map,
                    onClose = { onEvent(ChallengeEvent.StarsClosed) },
                    onImprove = { onEvent(ChallengeEvent.Improve) },
                    onNext = onNext,
                    onMap = onBack,
                )
            }
        }
    }
    state.stepping?.let { stepping ->
        StepScreen(stepping, state.challenge.title.text()) { onEvent(ChallengeEvent.Step(it)) }
    }
    state.helpers.sheet?.let { sheet ->
        state.helpers.picked?.let { picked ->
            RefactorPanel(picked, sheet) { onEvent(ChallengeEvent.Refactor(it)) }
        }
    }
    if (picking) SettingsSheet(theme, onThemeChange) { picking = false }
}

@Composable
internal fun CodexButton(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            painterResource(DesignR.drawable.ic_codex),
            stringResource(R.string.challenge_codex),
            tint = LocalStyle.current.colors.accent,
        )
    }
}

@Composable
private fun TestHeader(test: TestTask) {
    val style = LocalStyle.current
    val large = LocalDensity.current.fontScale > 1.3f
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val title = stringResource(R.string.challenge_test_task, test.index + 1, test.count)
            Text(
                if (style.id == ThemeId.TERMINAL) "> $title" else title,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.challenge_test_name),
                style = MaterialTheme.typography.bodySmall,
                color = style.colors.muted,
            )
        }
        // The title says the same, and large text leaves no room for both.
        if (!large) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(test.count) { i ->
                    val color =
                        when {
                            i < test.index -> style.colors.accent
                            i == test.index -> style.colors.hint
                            else -> style.colors.line
                        }
                    Box(Modifier.width(18.dp).height(6.dp).background(color, style.cardShape))
                }
            }
        }
        StopTestButton(test.onStop)
    }
}

@Composable
private fun StopTestButton(onStop: () -> Unit) {
    TextButton(onStop, Modifier.defaultMinSize(minHeight = 48.dp)) {
        Text(stringResource(R.string.challenge_test_stop), color = LocalStyle.current.colors.muted, maxLines = 1)
    }
}

@Composable
internal fun Header(
    challenge: Challenge,
    onBack: () -> Unit,
    onTheme: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val style = LocalStyle.current
    val padding = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)

    @Composable
    fun back() = IconButton(onBack) { Icon(painterResource(DesignR.drawable.ic_back), stringResource(R.string.back)) }

    @Composable
    fun name(modifier: Modifier) =
        Column(modifier) {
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
    if (LocalDensity.current.fontScale > 1.3f) {
        // Large text beside the buttons would break the name in the middle of a word.
        Column(padding) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                back()
                Spacer(Modifier.weight(1f))
                actions()
                ThemeButton(onTheme)
            }
            name(Modifier.padding(horizontal = 12.dp))
        }
    } else {
        Row(padding, verticalAlignment = Alignment.CenterVertically) {
            back()
            name(Modifier.weight(1f).padding(horizontal = 4.dp))
            actions()
            ThemeButton(onTheme)
        }
    }
}

@Composable
internal fun UndoRedo(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
) {
    IconButton({ onEvent(ChallengeEvent.Undo) }, enabled = state.canUndo) {
        Icon(painterResource(DesignR.drawable.ic_undo), stringResource(R.string.undo), Modifier.size(20.dp))
    }
    IconButton({ onEvent(ChallengeEvent.Redo) }, enabled = state.canRedo) {
        Icon(painterResource(DesignR.drawable.ic_redo), stringResource(R.string.redo), Modifier.size(20.dp))
    }
}

@Composable
private fun Tabs(
    selected: Tab,
    tabs: List<Tab>,
    onSelect: (Tab) -> Unit,
) {
    val colors = LocalStyle.current.colors
    val items: @Composable () -> Unit = {
        tabs.forEach {
            val label =
                when (it) {
                    Tab.PROBLEM -> R.string.tab_problem
                    Tab.CODE -> R.string.tab_code
                    Tab.TESTS -> R.string.tab_tests
                    Tab.OUTPUT -> R.string.tab_output
                    Tab.DESIGN -> R.string.tab_design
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
        PrimaryScrollableTabRow(tabs.indexOf(selected), containerColor = colors.bg, edgePadding = 0.dp) { items() }
    } else {
        PrimaryTabRow(tabs.indexOf(selected), containerColor = colors.bg) { items() }
    }
}

@Composable
private fun Panes(
    state: ChallengeUiState,
    modifier: Modifier,
    onEvent: (ChallengeEvent) -> Unit,
    design: @Composable () -> Unit,
    code: @Composable () -> Unit,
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
            Tab.CODE -> code()
            Tab.TESTS -> TestsPane(state, onEvent)
            Tab.OUTPUT -> OutputPane(state)
            Tab.DESIGN -> design()
        }
    }
}

@Composable
private fun CodePane(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    showTools: Boolean,
    /** Little height to spare, so the error takes one line. */
    short: Boolean,
    withUndo: Boolean,
    onAllWords: () -> Unit,
    onTools: () -> Unit,
    onAllFiles: () -> Unit,
    design: DesignButton?,
    /** Set where the program can also be built from blocks. */
    blocks: Blocks?,
    modifier: Modifier,
) {
    val completion =
        remember(state.code, state.files, state.file, state.challenge) { completionFor(state) }
    // With the phone's keyboard up there is as little room as on a short screen.
    val cramped = short || WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val keyboard = LocalSoftwareKeyboardController.current
    val error = state.errorHere
    Column(modifier) {
        // A challenge of one file gets the row only for the button, and not when height is short.
        if (state.manyFiles || (design != null && !cramped)) {
            FileStrip(state, { onEvent(ChallengeEvent.FileSelected(it)) }, onAllFiles, design)
        }
        if (state.locked && showTools) LockedNote()
        val built = blocks?.blocks
        val settings = LocalAppSettings.current
        val focus = LocalFocusManager.current
        // Over the text, the switch gives way before the last lines of code do. Over blocks it
        // stays, as the way back.
        val wrong = state.blankLine != null || error != null
        val tight =
            LocalConfiguration.current.screenHeightDp < SWITCH_HEIGHT ||
                (wrong && LocalDensity.current.fontScale > 1.3f)
        if (blocks != null && showTools && !cramped && (built != null || !tight)) {
            ModeSwitch(built != null) { wanted ->
                focus.clearFocus()
                keyboard?.hide()
                settings.setBlocks(wanted)
                blocks.view.open = null
                blocks.view.selected = false
                blocks.view.shown = wanted && blocks.canShow(state.code.text)
                blocks.view.refused = wanted && !blocks.view.shown
            }
        }
        if (blocks != null && built != null) {
            val line = state.blankLine ?: error?.span?.line
            BlockList(built, state, blocks.view, line, onEvent, Modifier.weight(1f).fillMaxWidth())
        } else {
            // Each file keeps its own place in the scroll.
            key(state.file) {
                CodeEditor(
                    value = state.code,
                    onValueChange = { onEvent(ChallengeEvent.CodeChanged(it)) },
                    label = stringResource(R.string.code_field),
                    errorLine = state.blankLine ?: error?.span?.line,
                    jump = state.jump,
                    selectedLines = state.helpers.picked?.lines,
                    onLineTap = { onEvent(ChallengeEvent.Refactor(RefactorEvent.LineTapped(it))) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    readOnly = state.locked,
                )
            }
        }
        // The gap being filled keeps its field: taken away, the keyboard that left no room would close.
        val filling = built != null && blocks.view.open != null
        if (!showTools && !filling) {
            // Only the suggestions are worth a row when there is room for nothing else.
            completion?.let { SuggestionBar(it, onEvent) }
            return@Column
        }
        if (showTools) {
            val jump = { onEvent(ChallengeEvent.JumpToLine) }
            val locale = LocalConfiguration.current.locales[0]
            val refused = blocks != null && built == null && settings.blocks && blocks.view.refused
            val unread =
                remember(
                    state.code.text,
                    refused,
                ) { if (refused) Parser.parse(state.code.text).errors else emptyList() }
            if (refused && state.blankLine == null && error == null) {
                val first = unread.firstOrNull()
                val why = first?.let { Messages.format(it, locale) + " " }.orEmpty()
                ErrorBanner(
                    null,
                    first?.span?.line ?: 1,
                    inlineCode(
                        why +
                            stringResource(
                                if (first ==
                                    null
                                ) {
                                    R.string.challenge_blocks_unshown
                                } else {
                                    R.string.challenge_blocks_refused
                                },
                            ),
                    ),
                    compact = cramped,
                    onJump = { onEvent(ChallengeEvent.ShowLine(state.file, first?.span?.line ?: 1)) },
                    onExplain = null,
                )
            } else if (state.blankLine != null && blocks?.view?.open == null) {
                ErrorBanner(
                    state.file.takeIf {
                        state.manyFiles
                    },
                    state.blankLine,
                    AnnotatedString(stringResource(R.string.fill_blank)),
                    compact = cramped,
                    onJump = jump,
                    onExplain = null,
                )
            } else if (error != null) {
                ErrorBanner(
                    state.file.takeIf { state.manyFiles },
                    error.span.line,
                    inlineCode(Messages.format(error, locale)),
                    compact = cramped,
                    onJump = jump,
                    onExplain = {
                        keyboard?.hide()
                        onEvent(ChallengeEvent.Explain)
                    },
                )
            }
            // Nothing to type into a locked file.
            if (state.locked) return@Column
            state.helpers.made?.let { MadeNotice(it) { onEvent(ChallengeEvent.Refactor(RefactorEvent.Undo)) } }
            state.challenge.stars.quality?.maxTokens?.let { par ->
                val sources = state.sources
                val prices = state.prices
                val size = remember(sources, prices) { Metrics.size(sources, prices) }
                val imports =
                    remember(sources, prices) {
                        prices.toList().filter { (name, _) ->
                            val line = Regex("""(?m)^\s*import\s+$name\b""")
                            sources.any { line.containsMatchIn(it.source) }
                        }
                    }
                SizeBar(size, par, imports)
            }
        }
        if (blocks != null && built != null) {
            val most = (LocalConfiguration.current.screenHeightDp * TRAY_SHARE).dp
            val oneRow = cramped || LocalDensity.current.fontScale > 1.3f
            BlockTray(
                built,
                state,
                blocks.view,
                onEvent,
                oneRow,
                withUndo,
                onTools,
                Modifier.heightIn(max = most),
                fieldOnly = !showTools,
            )
        } else {
            KeyBar(state, completion, onEvent, onAllWords, withUndo, onTools)
        }
    }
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
            if (state.freeHint && state.hintsShown == 1) {
                Text(
                    stringResource(R.string.challenge_free_kept),
                    style = MaterialTheme.typography.bodySmall,
                    color = style.colors.muted,
                )
            }
        }
    }
}

/**
 * "Run" or "Submit". The filled one is the next thing to do: Run at first, Submit once the examples
 * pass. While it runs, the button that started it stops it.
 *
 * @param compact only the icon, for when there is little room
 * @param quiet never filled, because the way onward is
 */
@Composable
private fun ActionButton(
    submit: Boolean,
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    modifier: Modifier,
    compact: Boolean = false,
    quiet: Boolean = false,
) {
    val style = LocalStyle.current
    val busy = state.running && state.submitting == submit
    val examplesPass = state.verdict?.passed == true
    val filled = !quiet && !state.running && submit == examplesPass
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
    quiet: Boolean,
) {
    val style = LocalStyle.current
    val large = LocalDensity.current.fontScale > 1.3f
    val hint: @Composable (Modifier) -> Unit = { HintButton(state.freeHintOffered, onEvent, it) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!large) hint(Modifier)
            ActionButton(false, state, onEvent, Modifier.weight(1f), quiet = quiet)
            ActionButton(true, state, onEvent, Modifier.weight(1f), quiet = quiet)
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
private fun HintButton(
    free: Boolean,
    onEvent: (ChallengeEvent) -> Unit,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick = { onEvent(ChallengeEvent.Hint) },
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.hint),
        contentPadding = PaddingValues(horizontal = 6.dp),
        modifier = modifier.defaultMinSize(minWidth = 76.dp, minHeight = 52.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.hint), maxLines = 1)
            if (free) {
                Text(
                    stringResource(R.string.challenge_free),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}
