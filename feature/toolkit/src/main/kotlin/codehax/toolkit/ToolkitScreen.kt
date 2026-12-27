package codehax.toolkit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.analysis.ToolKind
import codehax.analysis.ToolResult
import codehax.analysis.ToolRule
import codehax.design.BottomPanel
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.SettingsSheet
import codehax.design.ThemeButton
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.design.rememberShake
import codehax.design.scanlines
import codehax.editor.CodeEditor
import codehax.editor.colorCode
import codehax.i18n.Messages
import codehax.design.R as DesignR

private const val EXAMPLE = "import clamp\n\nfunc solve(x)\n  return clamp(x, 0, 100)\nend"

private val SYMBOLS = listOf("(", ")", "[", "]", ",", "=", ".", "+", "-", "<", ">", "\"", "%", ":")

/** The player's tools: the list of them, and the one being written. */
@Composable
fun ToolkitScreen(
    state: ToolkitUiState,
    onEvent: (ToolkitEvent) -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onClose: () -> Unit,
    /** It was opened on one new tool, so leaving the tool leaves the toolkit. */
    direct: Boolean = false,
) {
    val style = LocalStyle.current
    var picking by rememberSaveable { mutableStateOf(false) }
    val draft = state.draft
    val back = { if (draft == null || direct) onClose() else onEvent(ToolkitEvent.CloseDraft) }
    BackHandler(onBack = back)

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        Box(Modifier.safeDrawingPadding().imePadding()) {
            val covered = draft != null && (draft.justSaved != null || draft.askingDelete)
            Column(Modifier.fillMaxSize().then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
                Header(draft, back, onEvent) { picking = true }
                HorizontalDivider(color = style.colors.line)
                if (draft == null) ToolList(state, onEvent, onClose) else Editor(draft, onEvent)
            }
            draft?.justSaved?.let { name ->
                SavedStamp(name) {
                    onEvent(ToolkitEvent.SavedSeen)
                    if (direct) onClose()
                }
            }
            if (draft != null && draft.askingDelete) {
                val uses = state.tools?.find { it.name == draft.saved }?.uses ?: 0
                ConfirmDelete(draft.saved.orEmpty(), uses, onEvent)
            }
        }
    }
    if (picking) SettingsSheet(theme, onThemeChange) { picking = false }
}

@Composable
private fun Header(
    draft: ToolDraft?,
    onBack: () -> Unit,
    onEvent: (ToolkitEvent) -> Unit,
    onTheme: () -> Unit,
) {
    val style = LocalStyle.current
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) {
            Icon(painterResource(DesignR.drawable.ic_back), stringResource(R.string.toolkit_back))
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            val title =
                when {
                    draft == null -> stringResource(R.string.toolkit_title)
                    draft.saved == null -> stringResource(R.string.toolkit_new_title)
                    else -> draft.saved
                }
            Text(
                if (style.id == ThemeId.TERMINAL) "> $title" else title,
                style = MaterialTheme.typography.titleLarge,
            )
            if (draft?.saved != null) {
                Text(
                    stringResource(R.string.toolkit_use_with, draft.saved),
                    style = MaterialTheme.typography.bodySmall,
                    color = style.colors.muted,
                )
            }
        }
        if (draft != null) {
            IconButton({ onEvent(ToolkitEvent.Undo) }) {
                Icon(painterResource(DesignR.drawable.ic_undo), stringResource(R.string.toolkit_undo))
            }
            if (draft.saved != null) {
                TextButton({ onEvent(ToolkitEvent.AskDelete) }) {
                    Text(stringResource(R.string.toolkit_delete), color = style.colors.fail)
                }
            }
        }
        ThemeButton(onTheme)
    }
}

// The list.

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ToolList(
    state: ToolkitUiState,
    onEvent: (ToolkitEvent) -> Unit,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    val tools = state.tools
    Column(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        when {
            state.failed ->
                Notice(
                    "✘",
                    stringResource(R.string.toolkit_error),
                    stringResource(R.string.toolkit_error_detail),
                )
            tools == null -> {
                val loading = stringResource(R.string.toolkit_loading)
                repeat(3) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .height(68.dp)
                            .background(style.colors.surface, style.cardShape)
                            .semantics { contentDescription = loading },
                    )
                }
            }
            state.locked ->
                Notice(
                    null,
                    stringResource(R.string.toolkit_locked),
                    stringResource(R.string.toolkit_locked_detail),
                )
            tools.isEmpty() -> {
                Notice(
                    null,
                    stringResource(R.string.toolkit_empty),
                    stringResource(R.string.toolkit_empty_detail),
                )
                Text(
                    colorCode(EXAMPLE, style.colors),
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                        .background(style.colors.editor, style.cardShape)
                        .padding(12.dp),
                    style =
                        MaterialTheme.typography.bodyMedium.merge(
                            TextStyle(fontFamily = CodeFont, fontSize = codeSp(14)),
                        ),
                )
            }
            else -> {
                Text(
                    inlineCode(stringResource(R.string.toolkit_intro)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.colors.muted,
                )
                tools.forEach { tool ->
                    Card(tool, tool.name == state.fresh) { onEvent(ToolkitEvent.Open(tool.name)) }
                }
            }
        }
    }
    when {
        state.failed -> Bottom { Main(stringResource(R.string.toolkit_retry)) { onEvent(ToolkitEvent.Retry) } }
        state.locked -> Bottom { Main(stringResource(R.string.toolkit_to_map), onClick = onClose) }
        tools != null -> Bottom { Main(stringResource(R.string.toolkit_new)) { onEvent(ToolkitEvent.New) } }
    }
}

@Composable
private fun Notice(
    mark: String?,
    title: String,
    detail: String,
) {
    val colors = LocalStyle.current.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp, start = 8.dp, end = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (mark == null) {
            Icon(painterResource(DesignR.drawable.ic_toolkit), null, tint = colors.muted)
        } else {
            Text(mark, style = MaterialTheme.typography.headlineLarge, color = colors.fail)
        }
        Text(title, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.muted, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Card(
    tool: ToolCard,
    fresh: Boolean,
    onOpen: () -> Unit,
) {
    val style = LocalStyle.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .background(style.colors.surface, style.cardShape)
            .border(BorderStroke(1.dp, if (fresh) style.colors.accent else style.colors.line), style.cardShape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(12.dp),
    ) {
        Text(
            tool.report.signature.ifEmpty { tool.name },
            style = MaterialTheme.typography.titleSmall.merge(TextStyle(fontFamily = CodeFont)),
        )
        val kind =
            if (tool.report.kind == ToolKind.CLASS) R.string.toolkit_class else R.string.toolkit_function
        val about =
            listOf(
                stringResource(kind),
                pluralStringResource(R.plurals.toolkit_lines, tool.report.lines, tool.report.lines),
                pluralStringResource(R.plurals.toolkit_pieces, tool.report.pieces, tool.report.pieces),
            ).joinToString(" · ")
        val used =
            if (tool.uses == 0) {
                stringResource(R.string.toolkit_unused)
            } else {
                pluralStringResource(R.plurals.toolkit_used, tool.uses, tool.uses)
            }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(about, style = MaterialTheme.typography.bodySmall, color = style.colors.muted)
            Text(used, style = MaterialTheme.typography.bodySmall, color = style.colors.muted)
        }
    }
}

// The tool being written.

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Editor(
    draft: ToolDraft,
    onEvent: (ToolkitEvent) -> Unit,
) {
    val style = LocalStyle.current
    val shake = rememberShake(draft.refused) { onEvent(ToolkitEvent.RefusalShown) }
    val error = draft.report?.errors?.firstOrNull()
    val large = LocalDensity.current.fontScale > 1.3f
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        // With large text or a short screen everything scrolls, and the code keeps a height of its own.
        val scrolls = large || maxHeight < 560.dp
        val scroll = rememberScrollState()
        // What refused the save must be in view.
        LaunchedEffect(draft.refused) { if (draft.refused && scrolls) scroll.animateScrollTo(scroll.maxValue) }
        Column(if (scrolls) Modifier.fillMaxSize().verticalScroll(scroll) else Modifier.fillMaxSize()) {
            CodeEditor(
                value = draft.code,
                onValueChange = { onEvent(ToolkitEvent.CodeChanged(it)) },
                label = stringResource(R.string.toolkit_code),
                errorLine = error?.span?.line,
                modifier = (if (scrolls) Modifier.height(220.dp) else Modifier.weight(1f)).fillMaxWidth(),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .offset(x = shake.value.dp)
                    .background(style.colors.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                if (error != null) {
                    Text(
                        "✘ " + stringResource(R.string.toolkit_line, error.span.line),
                        color = style.colors.fail,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        inlineCode(Messages.format(error, LocalConfiguration.current.locales[0])),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Checks(draft)
                }
            }
            Symbols { onEvent(ToolkitEvent.KeyPressed(it)) }
        }
    }
    Bottom { Main(stringResource(R.string.toolkit_save)) { onEvent(ToolkitEvent.Save) } }
}

@Composable
private fun Checks(draft: ToolDraft) {
    val colors = LocalStyle.current.colors
    val results = draft.report?.results
    if (draft.saved == null && results == null) {
        Text(
            stringResource(R.string.toolkit_name_is),
            Modifier.padding(bottom = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
    }
    Text(stringResource(R.string.toolkit_checks), style = MaterialTheme.typography.titleSmall)
    if (results == null) {
        ToolRule.entries.forEach { CheckRow(it, null) }
    } else {
        results.forEach { CheckRow(it.rule, it) }
    }
}

@Composable
private fun CheckRow(
    rule: ToolRule,
    result: ToolResult?,
) {
    val colors = LocalStyle.current.colors
    val label =
        when (rule) {
            ToolRule.ONE_THING -> stringResource(R.string.toolkit_rule_one)
            ToolRule.NAME -> stringResource(R.string.toolkit_rule_name)
            ToolRule.ALONE -> stringResource(R.string.toolkit_rule_alone)
            ToolRule.LINES -> stringResource(R.string.toolkit_rule_lines, rule.max!!)
            ToolRule.COMPLEXITY -> stringResource(R.string.toolkit_rule_complexity, rule.max!!)
            ToolRule.PARAMETERS -> stringResource(R.string.toolkit_rule_parameters, rule.max!!)
            ToolRule.METHODS -> stringResource(R.string.toolkit_rule_methods, rule.max!!)
        }
    val state =
        result?.let { stringResource(if (it.ok) R.string.toolkit_passed else R.string.toolkit_failed) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            when (result?.ok) {
                null -> "•"
                true -> "✔"
                false -> "✘"
            },
            Modifier.semantics { if (state != null) contentDescription = state },
            color =
                when (result?.ok) {
                    null -> colors.muted
                    true -> colors.pass
                    false -> colors.fail
                },
        )
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        val value = result?.value
        if (value != null) {
            Text(
                "$value/${rule.max}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (result.ok) colors.muted else colors.fail,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Symbols(onPress: (String) -> Unit) {
    val style = LocalStyle.current
    FlowRow(
        Modifier.fillMaxWidth().background(style.colors.surface).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        maxItemsInEachRow = 7,
    ) {
        SYMBOLS.forEach { symbol ->
            Box(
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .background(style.colors.bg, style.cardShape)
                    .border(1.dp, style.colors.line, style.cardShape)
                    .clickable(role = Role.Button) { onPress(symbol) },
                contentAlignment = Alignment.Center,
            ) { Text(symbol, style = TextStyle(fontFamily = CodeFont)) }
        }
        // Keeps the keys of the last row as wide as the others.
        repeat((7 - SYMBOLS.size % 7) % 7) { Spacer(Modifier.weight(1f)) }
    }
}

// What both screens use.

@Composable
private fun Bottom(content: @Composable () -> Unit) {
    HorizontalDivider(color = LocalStyle.current.colors.line)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { content() }
}

@Composable
private fun Main(
    label: String,
    outline: Boolean = false,
    color: androidx.compose.ui.graphics.Color = LocalStyle.current.colors.accent,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    Button(
        onClick,
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
        shape = style.buttonShape,
        border = if (outline) BorderStroke(1.dp, color) else null,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (outline) style.colors.surface else color,
                contentColor = if (outline) color else style.colors.onAccent,
            ),
    ) { Text(label, textAlign = TextAlign.Center) }
}

@Composable
private fun SavedStamp(
    name: String,
    onDone: () -> Unit,
) {
    val style = LocalStyle.current
    Box(
        Modifier
            .fillMaxSize()
            .background(style.colors.bg.copy(alpha = 0.7f))
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.toolkit_continue), onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(32.dp)
                .background(style.colors.bg, style.cardShape)
                .border(3.dp, style.colors.accent, style.cardShape)
                .padding(20.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.toolkit_saved),
                style = MaterialTheme.typography.headlineSmall,
                color = style.colors.accent,
                textAlign = TextAlign.Center,
            )
            Text(
                inlineCode(stringResource(R.string.toolkit_saved_detail, name)),
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.toolkit_continue),
                Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = style.colors.muted,
            )
        }
    }
}

@Composable
private fun ConfirmDelete(
    name: String,
    uses: Int,
    onEvent: (ToolkitEvent) -> Unit,
) {
    val colors = LocalStyle.current.colors
    BottomPanel(stringResource(R.string.toolkit_delete_title, name), { onEvent(ToolkitEvent.KeepIt) }) {
        Text(
            if (uses == 0) {
                stringResource(R.string.toolkit_delete_unused)
            } else {
                pluralStringResource(R.plurals.toolkit_delete_used, uses, uses)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Main(stringResource(R.string.toolkit_delete_yes), outline = true, color = colors.fail) {
            onEvent(ToolkitEvent.Delete)
        }
        Main(stringResource(R.string.toolkit_keep), outline = true) { onEvent(ToolkitEvent.KeepIt) }
    }
}
