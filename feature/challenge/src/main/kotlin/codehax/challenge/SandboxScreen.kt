package codehax.challenge

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import codehax.design.CodeFont
import codehax.design.LocalCodeTemplates
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.SettingsSheet
import codehax.design.ThemeButton
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.design.language
import codehax.design.scanlines
import codehax.editor.Branch
import codehax.editor.CodeEditor
import codehax.editor.DesignMemory
import codehax.i18n.Messages
import codehax.lang.Span
import codehax.design.R as DesignR

/** The player's own programs: their list, or the one that is open. */
@Composable
fun SandboxScreen(
    state: SandboxUiState,
    onEvent: (SandboxEvent) -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    /** Opens the toolkit on a new tool made from this code. */
    onSaveTool: (String) -> Unit = {},
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val editor = state.editor
    if (editor == null) {
        SandboxList(state.programs, onEvent) { picking = true }
    } else {
        BackHandler { onEvent(SandboxEvent.Close) }
        SandboxEditor(state, editor, onEvent, onSaveTool) { picking = true }
    }
    if (picking) SettingsSheet(theme, onThemeChange) { picking = false }
}

@Composable
private fun SandboxEditor(
    state: SandboxUiState,
    editor: ChallengeUiState,
    onEvent: (SandboxEvent) -> Unit,
    onSaveTool: (String) -> Unit,
    onTheme: () -> Unit,
) {
    val style = LocalStyle.current
    val edit: (ChallengeEvent) -> Unit = { onEvent(SandboxEvent.Editor(it)) }
    val keyboard = LocalSoftwareKeyboardController.current
    val templates = LocalCodeTemplates.current.on
    var sheet by rememberSaveable { mutableStateOf<FilesSheet?>(null) }
    var target by rememberSaveable { mutableStateOf("") }
    var listing by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var designing by rememberSaveable { mutableStateOf(false) }
    val designs = remember(state.id) { DesignMemory() }
    val show = { next: FilesSheet ->
        keyboard?.hide()
        sheet = next
    }
    val showSpan: (Span) -> Unit = {
        designing = false
        edit(ChallengeEvent.ShowLine(it.file, it.line))
    }

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        BoxWithConstraints(Modifier.safeDrawingPadding().imePadding()) {
            val large = LocalDensity.current.fontScale > 1.3f
            // As on a challenge: with little height, the code needs what the title takes.
            val short = maxHeight < if (large) 640.dp else 480.dp
            val wide = maxWidth >= 600.dp
            val tiny = maxHeight < if (wide) 240.dp else 200.dp
            val explaining = editor.explaining && editor.errorHere != null
            val covered =
                if (sheet != null || editor.helpers.sheet != null || listing || importing || designing || explaining) {
                    Modifier.clearAndSetSemantics {}
                } else {
                    Modifier
                }

            @Composable
            fun code(modifier: Modifier) {
                val design =
                    DesignButton(broken = false) {
                        keyboard?.hide()
                        designing = true
                    }.takeIf { editor.hasDesign }
                SandboxCodePane(
                    editor,
                    edit,
                    short = short,
                    showKeys = !tiny,
                    onAllWords = {
                        keyboard?.hide()
                        listing = true
                    },
                    onTools = {
                        keyboard?.hide()
                        importing = true
                    },
                    onAllFiles = { show(FilesSheet.LIST) },
                    onAdd = { show(FilesSheet.NEW) },
                    design = design,
                    modifier = modifier,
                )
            }

            @Composable
            fun output(modifier: Modifier) = OutputView(state.run, editor, modifier)

            Column(Modifier.fillMaxSize().then(covered)) {
                if (!short) Header(state.name, editor, edit, { onEvent(SandboxEvent.Close) }, onTheme)
                if (wide) {
                    Row(Modifier.weight(1f)) {
                        code(Modifier.weight(1f).fillMaxHeight())
                        VerticalDivider(color = style.colors.line)
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            output(Modifier.weight(1f))
                            if (!tiny) RunRow(editor.running, edit, Modifier.padding(16.dp, 8.dp))
                        }
                    }
                } else {
                    if (!tiny) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                OutputTabs(state.outputShown) { onEvent(SandboxEvent.OutputShown(it)) }
                            }
                            if (short) {
                                StepButton(editor.running, edit, compact = true)
                                RunButton(editor.running, edit, Modifier.width(96.dp).padding(end = 8.dp), true)
                            }
                        }
                    }
                    if (state.outputShown) output(Modifier.weight(1f)) else code(Modifier.weight(1f))
                    if (!short) RunRow(editor.running, edit, Modifier.padding(16.dp, 10.dp))
                }
            }

            FileSheets(
                sheet,
                target,
                editor,
                wide,
                onSheet = { next, name ->
                    sheet = next
                    target = name
                },
                onEvent,
            )
            if (designing) DesignPanel(rememberDesign(editor, designs), showSpan) { designing = false }
            if (listing) {
                WordList(
                    editor.challenge,
                    onPick = { word ->
                        listing = false
                        val branch = Branch.entries.find { it.word == word }
                        edit(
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
                ExplanationPanel(editor, side = wide, onJump = { edit(ChallengeEvent.JumpToLine) }) {
                    edit(ChallengeEvent.ExplainClosed)
                }
            }
            if (importing) {
                val source = remember(editor.code.text) { toolSource(editor.code.text, null) }
                ToolSheet(
                    editor.tools,
                    canSave = source != null,
                    onPick = {
                        importing = false
                        edit(ChallengeEvent.ImportPressed(it))
                    },
                    onSave = {
                        importing = false
                        source?.let(onSaveTool)
                    },
                    onClose = { importing = false },
                    priced = false,
                )
            }
        }
    }
    editor.helpers.sheet?.let { sheet ->
        editor.helpers.picked?.let { picked ->
            RefactorPanel(picked, sheet) { edit(ChallengeEvent.Refactor(it)) }
        }
    }
    editor.stepping?.let { stepping -> StepScreen(stepping, state.name) { edit(ChallengeEvent.Step(it)) } }
}

@Composable
private fun Header(
    name: String,
    editor: ChallengeUiState,
    edit: (ChallengeEvent) -> Unit,
    onBack: () -> Unit,
    onTheme: () -> Unit,
) {
    val style = LocalStyle.current
    val padding = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)

    @Composable
    fun back() =
        IconButton(onBack) {
            Icon(painterResource(DesignR.drawable.ic_back), stringResource(R.string.sandbox_back))
        }

    @Composable
    fun title(modifier: Modifier) =
        Column(modifier) {
            Text(
                if (style.id == ThemeId.TERMINAL) "> $name" else name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.sandbox_title),
                style = MaterialTheme.typography.bodySmall,
                color = style.colors.muted,
            )
        }

    @Composable
    fun actions() {
        IconButton({ edit(ChallengeEvent.Undo) }, enabled = editor.canUndo) {
            Icon(painterResource(DesignR.drawable.ic_undo), stringResource(R.string.undo), Modifier.size(20.dp))
        }
        IconButton({ edit(ChallengeEvent.Redo) }, enabled = editor.canRedo) {
            Icon(painterResource(DesignR.drawable.ic_redo), stringResource(R.string.redo), Modifier.size(20.dp))
        }
        ThemeButton(onTheme)
    }

    if (LocalDensity.current.fontScale > 1.3f) {
        // Large text beside the buttons would leave the name no room.
        Column(padding) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                back()
                Box(Modifier.weight(1f))
                actions()
            }
            title(Modifier.padding(horizontal = 12.dp))
        }
    } else {
        Row(padding, verticalAlignment = Alignment.CenterVertically) {
            back()
            title(Modifier.weight(1f).padding(horizontal = 4.dp))
            actions()
        }
    }
}

@Composable
private fun OutputTabs(
    output: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    val colors = LocalStyle.current.colors
    PrimaryTabRow(if (output) 1 else 0, containerColor = colors.bg) {
        listOf(R.string.tab_code to false, R.string.tab_output to true).forEach { (label, shows) ->
            Tab(
                selected = output == shows,
                onClick = { onSelect(shows) },
                selectedContentColor = colors.accent,
                unselectedContentColor = colors.muted,
                text = { Text(stringResource(label), maxLines = 1, style = MaterialTheme.typography.labelMedium) },
            )
        }
    }
}

@Composable
private fun SandboxCodePane(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
    /** Little height to spare, so the error takes one line. */
    short: Boolean,
    showKeys: Boolean,
    onAllWords: () -> Unit,
    onTools: () -> Unit,
    onAllFiles: () -> Unit,
    onAdd: () -> Unit,
    design: DesignButton?,
    modifier: Modifier,
) {
    val completion = remember(state.code, state.files, state.file, state.challenge) { completionFor(state) }
    val cramped = short || WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val keyboard = LocalSoftwareKeyboardController.current
    val error = state.errorHere
    Column(modifier) {
        FileStrip(state, { onEvent(ChallengeEvent.FileSelected(it)) }, onAllFiles, design, onAdd)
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
            )
        }
        if (!showKeys) {
            completion?.let { SuggestionBar(it, onEvent) }
            return@Column
        }
        val jump = { onEvent(ChallengeEvent.JumpToLine) }
        val locale = LocalConfiguration.current.locales[0]
        val file = state.file.takeIf { state.manyFiles }
        if (state.blankLine != null) {
            ErrorBanner(
                file,
                state.blankLine,
                AnnotatedString(stringResource(R.string.fill_blank)),
                compact = cramped,
                onJump = jump,
                onExplain = null,
            )
        } else if (error != null) {
            ErrorBanner(
                file,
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
        state.helpers.made?.let { MadeNotice(it) { onEvent(ChallengeEvent.Refactor(RefactorEvent.Undo)) } }
        KeyBar(state, completion, onEvent, onAllWords, withUndo = short, onTools, marksNew = false)
    }
}

/** What the last run printed, and how it ended. */
@Composable
private fun OutputView(
    run: SandboxRun?,
    editor: ChallengeUiState,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val locale = LocalConfiguration.current.locales[0]
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.editor)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val note =
            when {
                editor.running -> R.string.sandbox_running
                run == null -> R.string.sandbox_not_run
                else -> null
            }
        if (note != null) {
            Text(stringResource(note), color = colors.muted, style = MaterialTheme.typography.bodyMedium)
        }
        if (run == null || editor.running) return@Column
        if (run.output.isNotEmpty()) {
            SelectionContainer {
                Text(
                    run.output.trimEnd('\n'),
                    style =
                        TextStyle(
                            fontFamily = CodeFont,
                            fontSize = codeSp(13),
                            lineHeight = codeSp(22),
                            color = colors.text,
                            fontFeatureSettings = "liga 0, calt 0",
                        ),
                )
            }
        }
        HorizontalDivider(color = colors.line)
        val error = editor.verdict?.compileErrors?.firstOrNull()
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            if (run.failed) {
                Text(
                    "✘ " + stringResource(R.string.sandbox_stopped),
                    color = colors.fail,
                    style = MaterialTheme.typography.titleSmall,
                )
                if (error != null) {
                    Text(inlineCode(Messages.format(error, locale)), style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                val steps = pluralStringResource(R.plurals.sandbox_steps, run.steps.toInt(), run.steps.toInt())
                Text(
                    "✔ " + stringResource(R.string.sandbox_finished) + " · " + steps,
                    color = colors.pass,
                    style = MaterialTheme.typography.titleSmall,
                )
                if (run.output.isEmpty()) {
                    Text(stringResource(R.string.output_none), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun RunRow(
    running: Boolean,
    onEvent: (ChallengeEvent) -> Unit,
    modifier: Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StepButton(running, onEvent, compact = false)
        RunButton(running, onEvent, Modifier.weight(1f))
    }
}

@Composable
private fun StepButton(
    running: Boolean,
    onEvent: (ChallengeEvent) -> Unit,
    /** Little room: a sign alone. */
    compact: Boolean,
) {
    val style = LocalStyle.current
    val label = stringResource(R.string.step_button)
    OutlinedButton(
        { onEvent(ChallengeEvent.StepThrough()) },
        Modifier.defaultMinSize(minHeight = if (compact) 48.dp else 52.dp),
        enabled = !running,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.accent),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.accent),
    ) {
        if (compact || LocalDensity.current.fontScale > 1.3f) {
            Text("▷|", Modifier.clearAndSetSemantics { contentDescription = label })
        } else {
            Text(label, maxLines = 1)
        }
    }
}

/** @param compact only the icon, for when there is little room */
@Composable
private fun RunButton(
    running: Boolean,
    onEvent: (ChallengeEvent) -> Unit,
    modifier: Modifier,
    compact: Boolean = false,
) {
    val style = LocalStyle.current
    val label = stringResource(if (running) R.string.stop else R.string.run)
    val icon = if (running) DesignR.drawable.ic_stop else DesignR.drawable.ic_play
    Column(modifier) {
        Button(
            { onEvent(if (running) ChallengeEvent.Stop else ChallengeEvent.Run) },
            Modifier.fillMaxWidth().defaultMinSize(minHeight = if (compact) 48.dp else 52.dp),
            shape = style.buttonShape,
            border = if (running) BorderStroke(1.dp, style.colors.accent) else null,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = if (running) style.colors.surface else style.colors.accent,
                    contentColor = if (running) style.colors.accent else style.colors.onAccent,
                ),
        ) {
            Icon(painterResource(icon), if (compact) label else null, Modifier.size(20.dp))
            if (!compact) Text(label, Modifier.padding(start = 4.dp), maxLines = 1)
        }
        if (running) {
            val bar = Modifier.fillMaxWidth().height(3.dp)
            if (LocalReducedMotion.current) {
                Box(bar.background(style.colors.accent))
            } else {
                LinearProgressIndicator(modifier = bar, color = style.colors.accent, trackColor = Color.Transparent)
            }
        }
    }
}

/** True when the app speaks Spanish. */
@Composable
internal fun spanish(): Boolean = language() == "es"
