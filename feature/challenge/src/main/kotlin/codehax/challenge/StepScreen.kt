@file:OptIn(ExperimentalMaterial3Api::class)

package codehax.challenge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import codehax.design.CodeFont
import codehax.design.CodeHaxColors
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.design.rememberShake
import codehax.design.scanlines
import codehax.editor.colorCode
import codehax.i18n.Messages
import codehax.judge.Judge
import codehax.lang.ErrorCode
import codehax.lang.Hax
import codehax.lang.SourceFile
import codehax.lang.TraceNote
import codehax.lang.TraceVariable
import kotlinx.coroutines.delay
import codehax.design.R as DesignR

private const val PLAY_MS = 700L

/** A program running one line at a time, over whatever it was started from. */
@Composable
internal fun StepScreen(
    state: StepState,
    title: String,
    onEvent: (StepEvent) -> Unit,
) {
    val style = LocalStyle.current
    BackHandler { onEvent(StepEvent.Close) }
    LaunchedEffect(state.playing, state.at) {
        if (!state.playing) return@LaunchedEffect
        delay(PLAY_MS)
        onEvent(StepEvent.Tick)
    }
    val failed = state.atEnd && (state.trace.error != null || state.result?.passed == false)
    val shake = rememberShake(failed) {}
    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val wide = maxWidth >= 600.dp
            val large = LocalDensity.current.fontScale > 1.3f
            // With little height the extras go: the code and the buttons are what matter.
            val short = maxHeight < if (large) 640.dp else 480.dp
            Column(Modifier.fillMaxSize()) {
                StepHeader(state, title.takeIf { !short && !large }, onEvent)
                if (wide) {
                    Row(Modifier.weight(1f)) {
                        CodeView(state, onEvent, Modifier.weight(1f).fillMaxHeight())
                        VerticalDivider(color = style.colors.line)
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Watch(state, onEvent, shake, inside = large, Modifier.weight(1f))
                            Player(state, onEvent, slider = !short)
                        }
                    }
                } else {
                    Which(state, onEvent)
                    CodeView(state, onEvent, Modifier.weight(1f).fillMaxWidth())
                    HorizontalDivider(color = style.colors.line)
                    Watch(state, onEvent, shake, inside = short || large, Modifier.weight(1.05f))
                    Player(state, onEvent, slider = !short)
                }
            }
        }
    }
}

@Composable
private fun StepHeader(
    state: StepState,
    title: String?,
    onEvent: (StepEvent) -> Unit,
) {
    val style = LocalStyle.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton({ onEvent(StepEvent.Close) }) {
            Icon(painterResource(DesignR.drawable.ic_close), stringResource(R.string.step_close), Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            val heading = stringResource(R.string.step_title)
            Text(
                if (style.id == ThemeId.TERMINAL) "> $heading" else heading,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodySmall,
                    color = style.colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton({ onEvent(StepEvent.Restart) }, enabled = state.at > 0) {
            Icon(painterResource(DesignR.drawable.ic_undo), stringResource(R.string.step_restart), Modifier.size(20.dp))
        }
        val playing = state.playing
        IconButton({ onEvent(StepEvent.Play) }, enabled = state.last > 0) {
            Icon(
                painterResource(if (playing) DesignR.drawable.ic_stop else DesignR.drawable.ic_play),
                stringResource(if (playing) R.string.step_pause else R.string.step_play),
                Modifier.size(20.dp),
            )
        }
    }
}

/** The examples to choose between. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Which(
    state: StepState,
    onEvent: (StepEvent) -> Unit,
) {
    if (state.examples.size < 2) return
    val style = LocalStyle.current
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(
                rememberScrollState(),
            ).padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        state.examples.forEachIndexed { i, call ->
            val on = i == state.example
            val picked = stringResource(if (on) R.string.step_picked else R.string.step_not_picked)
            OutlinedButton(
                onClick = { onEvent(StepEvent.Example(i)) },
                shape = style.buttonShape,
                border = BorderStroke(1.dp, if (on) style.colors.accent else style.colors.line),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = if (on) style.colors.accent else style.colors.text,
                    ),
                modifier = Modifier.heightIn(min = 48.dp).semantics { stateDescription = picked },
            ) {
                Text(call ?: stringResource(R.string.step_example, i + 1), fontFamily = CodeFont, maxLines = 1)
            }
        }
    }
}

/** The name a player knows a file by. */
@Composable
private fun fileLabel(name: String): String =
    when {
        name == Judge.SCRIPT_FILE -> stringResource(R.string.step_script_file)
        else -> name.removePrefix(Hax.TOOL_FILE)
    }

/** The code, not to be typed in, with the line about to run lit. A tap on a line marks it. */
@Composable
private fun CodeView(
    state: StepState,
    onEvent: (StepEvent) -> Unit,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val step = state.step
    val file = state.files.firstOrNull { it.name == step.file } ?: state.files.firstOrNull() ?: return
    val lines = remember(file, colors) { coloredLines(file, colors) }
    val list = rememberLazyListState()
    val still = LocalReducedMotion.current
    val horizontal = rememberScrollState()
    LaunchedEffect(file.name, step.line) {
        val index = (step.line - 1).coerceIn(lines.indices)
        val seen = list.layoutInfo.visibleItemsInfo
        // Only a line out of sight, or at the very edge of it, moves the code.
        if (seen.size > 2 && index > seen.first().index && index < seen[seen.size - 2].index) return@LaunchedEffect
        val to = (index - seen.size / 2).coerceAtLeast(0)
        if (still) list.scrollToItem(to) else list.animateScrollToItem(to)
    }
    val failed = state.atEnd && state.trace.error != null
    Column(modifier.background(colors.editor)) {
        if (state.files.size > 1) {
            Text(
                fileLabel(file.name),
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
        }
        val text = TextStyle(fontFamily = CodeFont, fontSize = codeSp(13), lineHeight = codeSp(22), color = colors.text)
        LazyColumn(Modifier.fillMaxSize(), list) {
            items(lines.size) { index ->
                val number = index + 1
                val here = number == step.line
                val marked = Mark(file.name, number) in state.marks
                val light =
                    when {
                        !here -> Color.Transparent
                        failed -> colors.fail.copy(alpha = 0.22f)
                        else -> colors.accent.copy(alpha = 0.2f)
                    }
                val shade by animateColorAsState(light, tween(if (still) 0 else DurationTokens.tabMs), label = "line")
                val said =
                    listOfNotNull(
                        stringResource(if (state.atEnd) R.string.step_last else R.string.step_here).takeIf { here },
                        stringResource(R.string.step_marked).takeIf { marked },
                    ).joinToString()
                val markLabel = stringResource(if (marked) R.string.step_unmark else R.string.step_mark, number)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(shade)
                        .clickable(onClickLabel = markLabel) {
                            onEvent(StepEvent.ToggleMark(Mark(file.name, number)))
                        }.semantics { stateDescription = said }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (if (marked) "● " else "") + number,
                        Modifier.width(52.dp),
                        style = text.copy(color = if (marked) colors.fail else colors.muted, textAlign = TextAlign.End),
                        maxLines = 1,
                    )
                    Text(
                        when {
                            !here -> ""
                            failed -> "✘"
                            else -> "▶"
                        },
                        Modifier.width(22.dp).clearAndSetSemantics {},
                        style =
                            text.copy(
                                color = if (failed) colors.fail else colors.accent,
                                textAlign = TextAlign.Center,
                            ),
                    )
                    Box(Modifier.weight(1f).horizontalScroll(horizontal)) {
                        Text(lines[index], style = text.copy(fontFeatureSettings = "liga 0, calt 0"), softWrap = false)
                    }
                }
            }
        }
    }
}

private fun coloredLines(
    file: SourceFile,
    colors: CodeHaxColors,
): List<AnnotatedString> {
    val all = colorCode(file.source.replace("\r", ""), colors)
    var start = 0
    return all.text.split('\n').map { line ->
        all.subSequence(start, start + line.length).also { start += line.length + 1 }
    }
}

/**
 * What has just happened, and the variables or the output.
 *
 * @param inside the sentences scroll with the rest, where there is no room for them to stand still
 */
@Composable
private fun Watch(
    state: StepState,
    onEvent: (StepEvent) -> Unit,
    shake: Animatable<Float, *>,
    inside: Boolean,
    modifier: Modifier,
) {
    val colors = LocalStyle.current.colors

    @Composable
    fun said() = Said(state, Modifier.offset(x = shake.value.dp))

    Column(modifier) {
        if (!inside) Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)) { said() }
        PrimaryTabRow(if (state.output) 1 else 0, containerColor = colors.bg) {
            listOf(R.string.step_variables to false, R.string.tab_output to true).forEach { (label, output) ->
                Tab(
                    selected = state.output == output,
                    onClick = { onEvent(StepEvent.ShowOutput(output)) },
                    selectedContentColor = colors.accent,
                    unselectedContentColor = colors.muted,
                    text = {
                        val dot = if (output && state.step.outputLength > 0) " •" else ""
                        Text(stringResource(label) + dot, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    },
                )
            }
        }
        key(state.output) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(
                        rememberScrollState(),
                    ).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (inside) said()
                if (state.output) Output(state.shownOutput) else Variables(state)
            }
        }
    }
}

/** How the run ended, in a few words, or null before the end. */
@Composable
private fun ending(state: StepState): Pair<String, Boolean>? {
    if (!state.atEnd) return null
    val error = state.trace.error
    val result = state.result
    return when {
        error?.code == ErrorCode.E_STEP_LIMIT || error?.code == ErrorCode.E_TIMEOUT ->
            "✘ " + stringResource(R.string.step_too_long) to false
        error != null && error.code != ErrorCode.E_EXPECT_FAILED ->
            "✘ " + stringResource(R.string.step_stopped, error.span.line) to false
        result == null -> "✔ " + stringResource(R.string.step_finished) to true
        result.passed -> "✔ " + stringResource(R.string.step_passed) to true
        else -> "✘ " + stringResource(R.string.step_wrong) to false
    }
}

@Composable
private fun Said(
    state: StepState,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val locale = LocalConfiguration.current.locales[0]
    val end = ending(state)
    val edge =
        when (end?.second) {
            true -> colors.pass
            false -> colors.fail
            null -> colors.line
        }
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.surface, style.cardShape)
            .border(BorderStroke(1.dp, edge), style.cardShape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        if (end != null) {
            Text(end.first, color = edge, style = MaterialTheme.typography.titleSmall)
        }
        val sentences = mutableListOf<String>()
        if (end != null && state.trace.cut) sentences += stringResource(R.string.step_cut, state.last)
        val error = state.trace.error
        val result = state.result
        if (end != null && error != null) {
            sentences += Messages.format(error, locale)
        } else if (end != null && result != null && !result.passed) {
            val details = result.details
            val actual = details?.actual
            if (state.checksOutput) {
                sentences += stringResource(R.string.step_wrong_output)
            } else if (details != null && actual != null) {
                sentences += stringResource(R.string.step_got, actual, details.expected)
            }
        }
        if (end == null) {
            state.happened().forEach { sentences += sentence(it) }
            if (sentences.isEmpty()) {
                sentences += stringResource(if (state.at == 0) R.string.step_start else R.string.step_moved)
            }
        }
        if (sentences.isNotEmpty()) {
            Text(inlineCode(sentences.joinToString(" ")), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun sentence(happening: Happening): String =
    when (happening) {
        is Happening.Now ->
            stringResource(R.string.step_now, happening.variable.name, happening.variable.value)
        Happening.Printed -> stringResource(R.string.step_printed)
        is Happening.Note ->
            when (val note = happening.note) {
                is TraceNote.Called -> stringResource(R.string.step_called, note.call)
                is TraceNote.Returned -> stringResource(R.string.step_returned, note.call, note.value)
                is TraceNote.Condition ->
                    stringResource(if (note.holds) R.string.step_true else R.string.step_false)
                TraceNote.LoopTurn -> stringResource(R.string.step_turn)
                TraceNote.LoopDone -> stringResource(R.string.step_loop_done)
                TraceNote.Caught -> stringResource(R.string.step_caught)
            }
    }

@Composable
private fun ColumnScope.Output(text: String) {
    val colors = LocalStyle.current.colors
    if (text.isEmpty()) {
        Text(stringResource(R.string.step_no_output), color = colors.muted)
    } else {
        Text(text.trimEnd('\n'), fontFamily = CodeFont, fontSize = codeSp(13), lineHeight = codeSp(22))
    }
}

/** The calls in progress, then the variables of the innermost one and those outside it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Variables(state: StepState) {
    val style = LocalStyle.current
    val colors = style.colors
    val step = state.step
    // Where the challenge itself made the call, nothing ever runs outside it.
    val calls = if (state.trace.steps.none { it.calls.size == 1 }) step.calls.drop(1) else step.calls
    if (calls.size > 1 || (calls.size == 1 && calls != step.calls)) {
        val top = stringResource(R.string.step_top)
        // Deep recursion shows its two ends.
        val names = calls.map { it.ifEmpty { top } }
        val shown = if (names.size > 5) names.take(1) + "…" + names.takeLast(3) else names
        val described = stringResource(R.string.step_calls, names.joinToString())
        FlowRow(
            Modifier.semantics(mergeDescendants = true) { contentDescription = described },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            shown.forEachIndexed { i, name ->
                if (i > 0) Text("›", color = colors.muted)
                val on = i == shown.lastIndex
                Text(
                    name,
                    Modifier
                        .border(1.dp, if (on) colors.accent else colors.line, style.cardShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .clearAndSetSemantics {},
                    color = if (on) colors.accent else colors.muted,
                    fontFamily = CodeFont,
                    fontSize = codeSp(12),
                )
            }
        }
    }
    if (step.variables.isEmpty() && step.outer.isEmpty()) {
        Text(stringResource(R.string.step_no_variables), color = colors.muted)
    }
    step.variables.forEach { VariableRow(state, it) }
    if (step.outer.isNotEmpty()) {
        Text(
            stringResource(R.string.step_outside),
            style = MaterialTheme.typography.labelMedium,
            color = colors.muted,
        )
        step.outer.forEach { VariableRow(state, it) }
    }
}

@Composable
private fun VariableRow(
    state: StepState,
    variable: TraceVariable,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val old = state.before
    val had = old?.let { it.variables + it.outer }?.firstOrNull { it.name == variable.name }
    val tag =
        when {
            old == null -> null
            had == null -> R.string.step_new
            had.value != variable.value -> R.string.step_changed
            else -> null
        }
    val still = LocalReducedMotion.current
    val flash = remember(state.at, variable.name) { Animatable(if (tag != null && !still) 1f else 0f) }
    LaunchedEffect(flash) { flash.animateTo(0f, tween(FLASH_MS)) }
    Column(Modifier.graphicsLayer { translationY = flash.value * 4.dp.toPx() }) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.hint.copy(alpha = flash.value * 0.4f))
                .heightIn(min = 32.dp)
                .padding(vertical = 6.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val code = TextStyle(fontFamily = CodeFont, fontSize = codeSp(13), lineHeight = codeSp(20))
            Text(variable.name, style = code, color = colors.muted)
            Text("=", style = code, color = colors.muted)
            Text(variable.value, Modifier.weight(1f), style = code, color = colors.text)
            if (tag != null) {
                Text(
                    stringResource(tag),
                    Modifier.border(1.dp, colors.hint, style.cardShape).padding(horizontal = 5.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.hint,
                )
            }
        }
        HorizontalDivider(color = colors.line)
    }
}

private const val FLASH_MS = 900

@Composable
private fun Player(
    state: StepState,
    onEvent: (StepEvent) -> Unit,
    slider: Boolean,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Column(Modifier.fillMaxWidth().background(colors.surface).padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        if (slider && state.last > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val place = stringResource(R.string.step_place, state.at, state.last)
                Slider(
                    state.at.toFloat(),
                    { onEvent(StepEvent.GoTo(Math.round(it))) },
                    Modifier.weight(1f).semantics { stateDescription = place },
                    valueRange = 0f..state.last.toFloat(),
                    colors =
                        SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent,
                            inactiveTrackColor = colors.line,
                        ),
                )
                Text(
                    "${state.at} / ${state.last}",
                    Modifier.padding(start = 10.dp).clearAndSetSemantics {},
                    fontFamily = CodeFont,
                    fontSize = codeSp(12),
                    color = colors.muted,
                )
            }
        }
        Row(
            Modifier.padding(top = if (slider) 0.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Small("◀", R.string.step_back, state.at > 0) { onEvent(StepEvent.Back) }
            if (state.marks.isNotEmpty()) Small("●▸", R.string.step_to_mark, !state.atEnd) { onEvent(StepEvent.ToMark) }
            if (state.canSkip) Small("↷", R.string.step_skip, true) { onEvent(StepEvent.Skip) }
            Button(
                { onEvent(StepEvent.Next) },
                Modifier.weight(1f).heightIn(min = 52.dp),
                enabled = !state.atEnd,
                shape = style.buttonShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
            ) { Text(stringResource(R.string.step_next) + " ▶", textAlign = TextAlign.Center) }
        }
    }
}

/** A button of the player beside "Next": a sign over a short word. */
@Composable
private fun Small(
    sign: String,
    label: Int,
    enabled: Boolean,
    width: Dp = 56.dp,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick,
        Modifier.heightIn(min = 52.dp).width(if (LocalDensity.current.fontScale > 1.3f) width else width + 12.dp),
        enabled = enabled,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.line),
        contentPadding = PaddingValues(2.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.text),
    ) {
        val word = stringResource(label)
        Column(
            Modifier.clearAndSetSemantics { contentDescription = word },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(sign, maxLines = 1)
            // Large text has room for the sign alone; the word is still read aloud.
            if (LocalDensity.current.fontScale <= 1.3f) {
                Text(word, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            }
        }
    }
}
