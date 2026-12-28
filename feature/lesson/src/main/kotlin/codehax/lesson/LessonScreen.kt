package codehax.lesson

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import codehax.analysis.breaks
import codehax.content.LessonCard
import codehax.content.Localized
import codehax.content.TryIt
import codehax.design.CodeFont
import codehax.design.CodeHaxColors
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.SettingsSheet
import codehax.design.SprigDrone
import codehax.design.ThemeButton
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.language
import codehax.design.scanlines
import codehax.editor.ClassDiagram
import codehax.editor.CodeEditor
import codehax.editor.DesignMemory
import codehax.editor.DiagramLegend
import codehax.editor.colorCode
import codehax.i18n.Messages
import codehax.lang.Hax
import java.util.Locale

/** The challenge a lesson leads into, as the summary card shows it. */
data class LeadsTo(
    val title: Localized,
    val stars: Int,
)

/** How far a finger has to travel sideways to turn the card. */
private const val SWIPE_DP = 60

@Composable
fun LessonScreen(
    title: String,
    state: LessonUiState,
    /** The challenge the lesson comes before; null when it is read again from the Codex. */
    leadsTo: LeadsTo?,
    onEvent: (LessonEvent) -> Unit,
    onStart: () -> Unit,
    onClose: () -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
) {
    val style = LocalStyle.current
    var picking by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (state.card > 0) onEvent(LessonEvent.Previous) else onClose() }

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        Column(Modifier.safeDrawingPadding().imePadding()) {
            Header(title, onClose) { picking = true }
            if (state.lesson != null) Progress(state.card, state.cards)
            HorizontalDivider(color = style.colors.line)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.failed -> Failed()
                    state.lesson == null -> Loading()
                    else -> Cards(state, leadsTo, onEvent)
                }
            }
            Footer(state, leadsTo, onEvent, onStart, onClose)
        }
    }
    if (picking) SettingsSheet(theme, onThemeChange) { picking = false }
}

@Composable
private fun Header(
    title: String,
    onClose: () -> Unit,
    onTheme: () -> Unit,
) {
    val style = LocalStyle.current
    val close = stringResource(R.string.lesson_close)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClose, Modifier.semantics { contentDescription = close }) {
            Text(
                "✕",
                Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.titleLarge,
                color = style.colors.muted,
            )
        }
        Text(
            if (style.id == ThemeId.TERMINAL) "> $title" else title,
            Modifier.weight(1f).padding(start = 4.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        ThemeButton(onTheme)
    }
}

@Composable
private fun Progress(
    card: Int,
    cards: Int,
) {
    val style = LocalStyle.current
    val still = LocalReducedMotion.current
    val spoken = stringResource(R.string.lesson_card, card + 1, cards)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            .semantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(cards) { index ->
            val filled by animateFloatAsState(
                if (index <= card) 1f else 0f,
                if (still) snap() else tween(DurationTokens.tabMs),
                label = "progress",
            )
            Box(Modifier.weight(1f).height(6.dp).background(style.colors.line, style.cardShape)) {
                Box(Modifier.fillMaxWidth(filled).height(6.dp).background(style.colors.accent, style.cardShape))
            }
        }
    }
}

@Composable
private fun Cards(
    state: LessonUiState,
    leadsTo: LeadsTo?,
    onEvent: (LessonEvent) -> Unit,
) {
    val still = LocalReducedMotion.current
    val send by rememberUpdatedState(onEvent)
    val swipe =
        Modifier.pointerInput(Unit) {
            var moved = 0f
            detectHorizontalDragGestures(
                onDragStart = { moved = 0f },
                onDragEnd = {
                    val far = SWIPE_DP.dp.toPx()
                    if (moved < -far) send(LessonEvent.Next)
                    if (moved > far) send(LessonEvent.Previous)
                },
            ) { _, amount -> moved += amount }
        }
    AnimatedContent(
        targetState = state,
        contentKey = { it.card },
        modifier = Modifier.fillMaxSize().then(swipe),
        transitionSpec = {
            val from = if (targetState.card > initialState.card) 1 else -1
            val time = tween<Float>(DurationTokens.tabMs)
            if (still) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                (slideInHorizontally(tween(DurationTokens.tabMs)) { from * it / 8 } + fadeIn(time)) togetherWith
                    fadeOut(snap())
            }
        },
        label = "card",
    ) { shown ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val card = shown.lesson?.cards?.getOrNull(shown.card)
            if (card == null) {
                Summary(shown, leadsTo)
            } else {
                Card(card, shown, onEvent)
            }
        }
    }
}

@Composable
private fun ColumnScope.Card(
    card: LessonCard,
    state: LessonUiState,
    onEvent: (LessonEvent) -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    if (style.id == ThemeId.RELAY && state.card == 0) Sprig()
    Column {
        Text(
            stringResource(R.string.lesson_card, state.card + 1, state.cards).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = colors.muted,
        )
        Text(card.title.here(), style = MaterialTheme.typography.titleLarge)
    }
    Prose(card.body)
    card.example?.let { example ->
        Code(example.code)
        example.then?.let { Prose(it) }
        example.thenCode?.let { Code(it) }
    }
    card.tryIt?.let { Try(it, state, onEvent) }
    card.compare?.let { comparison ->
        Row(Modifier.fillMaxWidth().border(1.dp, colors.line, style.buttonShape)) {
            listOf(false to R.string.lesson_before, true to R.string.lesson_after).forEach { (after, name) ->
                val on = state.after == after
                TextButton(
                    onClick = { onEvent(LessonEvent.Compare(after)) },
                    shape = style.buttonShape,
                    colors =
                        ButtonDefaults.textButtonColors(
                            containerColor = if (on) colors.accent else colors.bg,
                            contentColor = if (on) colors.onAccent else colors.muted,
                        ),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).semantics { selected = on },
                ) { Text(stringResource(name)) }
            }
        }
        val version = if (state.after) comparison.after else comparison.before
        Code(version.code)
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(colors.hint))
            Prose(version.note)
        }
    }
    CardDesign(card, state)
}

/** The picture of the card's code, under it, whenever that code has classes or interfaces. */
@Composable
private fun CardDesign(
    card: LessonCard,
    state: LessonUiState,
) {
    val code =
        card.compare?.let { if (state.after) it.after.code else it.before.code }
            ?: state.code.text.takeIf { card.tryIt != null }
            ?: card.example?.let { listOfNotNull(it.code, it.thenCode).joinToString("\n") }
            ?: return
    val memory = remember(state.card, state.after) { DesignMemory() }
    val read =
        remember(code, memory) {
            val compiled = Hax.compile(code)
            memory.read(compiled.program, compiled.errors)
        }
    if (read.design.types.isEmpty()) return
    val breaks =
        remember(read, state.lesson) {
            state.lesson
                ?.rules
                .orEmpty()
                .flatMap { read.design.breaks(read.program, it) }
        }
    val style = LocalStyle.current
    Column(
        Modifier.fillMaxWidth().border(1.dp, style.colors.line, style.cardShape).padding(vertical = 8.dp),
    ) {
        Text(
            stringResource(R.string.lesson_design).uppercase(),
            Modifier.padding(horizontal = 12.dp),
            style = MaterialTheme.typography.labelMedium,
            color = style.colors.muted,
        )
        ClassDiagram(read.design, breaks = breaks)
        DiagramLegend(read.design, Modifier.padding(horizontal = 12.dp), breaks)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Try(
    tryIt: TryIt,
    state: LessonUiState,
    onEvent: (LessonEvent) -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.lesson_try_it),
                Modifier.align(Alignment.CenterVertically),
                style = MaterialTheme.typography.labelLarge,
                color = colors.accent,
            )
            TextButton(
                onClick = { onEvent(LessonEvent.Reset) },
                enabled = state.code.text != tryIt.code,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.muted),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text(stringResource(R.string.lesson_reset)) }
        }

        // The editor fills the height it is given, so it gets exactly that of its lines.
        val error = state.result?.error
        val lines = state.code.text.count { it == '\n' } + 1
        val font = codeSp(14)
        val line = codeSp(24)
        val height =
            with(LocalDensity.current) { maxOf(line.toDp(), font.toDp() * (line.value / font.value)) * lines } + 20.dp
        CodeEditor(
            state.code,
            { onEvent(LessonEvent.CodeChanged(it)) },
            stringResource(R.string.lesson_code_field),
            Modifier.fillMaxWidth().height(height).border(1.dp, colors.line, style.cardShape),
            errorLine = error?.span?.line,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tryIt.changes.forEachIndexed { index, change ->
                val on = state.code.text == change.code
                OutlinedButton(
                    onClick = { onEvent(LessonEvent.Changed(index)) },
                    shape = style.buttonShape,
                    border = BorderStroke(1.dp, if (on) colors.accent else colors.line),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = if (on) colors.accent else colors.text),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).semantics { selected = on },
                ) { Text(change.label.here()) }
            }
        }
        OutlinedButton(
            onClick = { onEvent(if (state.running) LessonEvent.Stop else LessonEvent.Run) },
            shape = style.buttonShape,
            border = BorderStroke(1.dp, colors.accent),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) { Text(stringResource(if (state.running) R.string.lesson_stop else R.string.lesson_run)) }
        Output(state)
    }
}

@Composable
private fun Output(state: LessonUiState) {
    val style = LocalStyle.current
    val colors = style.colors
    val error = state.result?.error
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, style.cardShape)
            .border(1.dp, if (error == null) colors.line else colors.fail, style.cardShape)
            .padding(12.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        val heading =
            when {
                error != null -> stringResource(R.string.lesson_error_line, error.span.line)
                state.result != null -> "✔ " + stringResource(R.string.lesson_output)
                else -> stringResource(R.string.lesson_output)
            }
        Text(
            heading,
            style = MaterialTheme.typography.labelMedium,
            color = if (error == null) colors.muted else colors.fail,
        )
        val printed =
            state.result
                ?.output
                ?.trimEnd('\n')
                .orEmpty()
        if (printed.isNotEmpty()) {
            SelectionContainer {
                Text(printed, style = TextStyle(fontFamily = CodeFont, fontSize = codeSp(13), color = colors.text))
            }
        }
        val note =
            when {
                state.running -> stringResource(R.string.lesson_running)
                state.result == null -> stringResource(R.string.lesson_idle)
                error == null && printed.isEmpty() -> stringResource(R.string.lesson_printed_nothing)
                else -> null
            }
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        if (error != null) {
            val locale = Locale.forLanguageTag(language())
            Text(rich(Messages.format(error, locale), colors), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ColumnScope.Summary(
    state: LessonUiState,
    leadsTo: LeadsTo?,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Text(stringResource(R.string.lesson_you_can), style = MaterialTheme.typography.titleLarge)
    state.lesson?.summary?.forEach {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("✔", color = colors.accent, fontWeight = FontWeight.Bold)
            Prose(it)
        }
    }
    if (leadsTo == null) return
    val stars = stringResource(R.string.lesson_stars, leadsTo.stars)
    Column(
        Modifier.fillMaxWidth().border(1.dp, colors.accent, style.cardShape).padding(12.dp),
    ) {
        Text(leadsTo.title.here(), style = MaterialTheme.typography.titleMedium)
        Text(
            "★".repeat(leadsTo.stars) + "☆".repeat(3 - leadsTo.stars),
            Modifier.semantics { contentDescription = stars },
            color = colors.hint,
        )
    }
}

@Composable
private fun Sprig() {
    val style = LocalStyle.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SprigDrone()
        Text(
            stringResource(R.string.lesson_sprig),
            Modifier.background(style.colors.surface, style.cardShape).padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun Loading() {
    val style = LocalStyle.current
    val spoken = stringResource(R.string.lesson_loading)
    Column(Modifier.padding(16.dp).semantics { contentDescription = spoken }) {
        listOf(24, 24, 160, 24).forEach {
            Box(
                Modifier
                    .padding(
                        bottom = 14.dp,
                    ).fillMaxWidth()
                    .height(it.dp)
                    .background(style.colors.surface, style.cardShape),
            )
        }
    }
}

@Composable
private fun Failed() {
    val colors = LocalStyle.current.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text("✘", style = MaterialTheme.typography.headlineLarge, color = colors.fail)
        Text(
            stringResource(R.string.lesson_failed),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.lesson_failed_text),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Footer(
    state: LessonUiState,
    leadsTo: LeadsTo?,
    onEvent: (LessonEvent) -> Unit,
    onStart: () -> Unit,
    onClose: () -> Unit,
) {
    val last = state.lesson != null && state.card == state.cards - 1
    if (state.lesson == null && !state.failed) return
    HorizontalDivider(color = LocalStyle.current.colors.line)
    val stacked = LocalDensity.current.fontScale >= STACK_FROM
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (stacked || state.failed) 1 else 2,
    ) {
        when {
            state.failed -> {
                if (leadsTo == null) {
                    Quiet(stringResource(R.string.lesson_to_codex), onClose)
                } else {
                    Quiet(stringResource(R.string.lesson_skip), onStart)
                }
                Main(stringResource(R.string.lesson_retry)) { onEvent(LessonEvent.Retry) }
            }
            last && leadsTo == null -> Main(stringResource(R.string.lesson_to_codex), onClose)
            last && leadsTo != null -> {
                Quiet(stringResource(R.string.lesson_to_map), onClose)
                Main(stringResource(R.string.lesson_start, leadsTo.title.here()), onStart)
            }
            else -> {
                if (state.card > 0) Quiet(stringResource(R.string.lesson_back)) { onEvent(LessonEvent.Previous) }
                Main(stringResource(R.string.lesson_next)) { onEvent(LessonEvent.Next) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowScope.Main(
    text: String,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        shape = LocalStyle.current.buttonShape,
        modifier = Modifier.weight(2f).defaultMinSize(minHeight = 52.dp),
    ) { Text(text, textAlign = TextAlign.Center) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowScope.Quiet(
    text: String,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick = onClick,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.text),
        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp),
    ) { Text(text, textAlign = TextAlign.Center) }
}

/** From this text size up, the buttons at the bottom no longer fit side by side. */
private const val STACK_FROM = 1.3f

@Composable
private fun Localized.here(): String = if (language() == "es") es else en

@Composable
private fun Prose(text: Localized) {
    Text(rich(text.here(), LocalStyle.current.colors), style = MaterialTheme.typography.bodyLarge)
}

/** Code to read, not to change. */
@Composable
private fun Code(code: String) {
    val style = LocalStyle.current
    Text(
        colorCode(code, style.colors),
        Modifier
            .fillMaxWidth()
            .background(style.colors.editor, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape)
            .padding(12.dp),
        style =
            TextStyle(
                fontFamily = CodeFont,
                fontSize = codeSp(14),
                lineHeight = codeSp(24),
                color = style.colors.text,
            ),
    )
}

private val MARK = Regex("`([^`]+)`|\\*\\*([^*]+)\\*\\*")

/** [text] with `code` and **strong** parts shown as such. */
private fun rich(
    text: String,
    colors: CodeHaxColors,
): AnnotatedString =
    buildAnnotatedString {
        var done = 0
        for (match in MARK.findAll(text)) {
            append(text.substring(done, match.range.first))
            val code = match.groups[1]?.value
            val style =
                if (code != null) {
                    SpanStyle(fontFamily = CodeFont, color = colors.keyword)
                } else {
                    SpanStyle(fontWeight = FontWeight.Bold)
                }
            withStyle(style) { append(code ?: match.groupValues[2]) }
            done = match.range.last + 1
        }
        append(text.substring(done))
    }
