package codehax.challenge

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.content.Onward
import codehax.content.Principle
import codehax.design.BottomPanel
import codehax.design.CodeFont
import codehax.design.DurationTokens
import codehax.design.LocalAppSettings
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.SettingsSheet
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.design.rememberShake
import codehax.design.scanlines
import codehax.editor.colorCode
import codehax.judge.ReviewOutcome

/** A review challenge: read the code, mark the lines that are a problem, name the principle. */
@Composable
fun ReviewScreen(
    state: ReviewUiState,
    onEvent: (ReviewEvent) -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onBack: () -> Unit,
    /** Where the challenge leads once solved; null until that is known. */
    onward: Onward? = null,
    onNext: () -> Unit = {},
    onCodex: (() -> Unit)? = null,
) {
    val style = LocalStyle.current
    var picking by rememberSaveable { mutableStateOf(false) }
    EffectCue(state.effect)
    val shake = rememberShake(state.effect == Effect.FAILED) { onEvent(ReviewEvent.EffectShown) }

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            // With little height or large text, the task scrolls away with the code to make room.
            val cramped = maxHeight < 600.dp || LocalDensity.current.fontScale > 1.3f
            val noteHeight = maxHeight * 0.3f
            // While a panel is up, a screen reader must not reach what it covers.
            val covered = if (state.choosing || state.starsOpen) Modifier.clearAndSetSemantics {} else Modifier
            Column(Modifier.fillMaxSize().then(covered)) {
                Header(state.challenge, onBack, onTheme = { picking = true }) {
                    onCodex?.let { CodexButton(it) }
                }
                HorizontalDivider(color = style.colors.line)
                if (!cramped) {
                    Task(state)
                    HorizontalDivider(color = style.colors.line)
                }
                Code(state, onEvent, showTask = cramped, Modifier.weight(1f).offset(x = shake.value.dp))
                Note(state, Modifier.heightIn(max = noteHeight))
                Footer(state, onEvent, onward, onNext, onBack)
            }
            if (state.effect == Effect.PASSED) Celebration { onEvent(ReviewEvent.EffectShown) }
            if (state.choosing) PrincipleSheet(state, onEvent)
            if (state.starsOpen) {
                ReviewStars(state, onward ?: Onward.Map, { onEvent(ReviewEvent.StarsClosed) }, onNext, onBack)
            }
        }
    }
    if (picking) SettingsSheet(theme, onThemeChange) { picking = false }
}

@Composable
private fun Task(state: ReviewUiState) {
    val style = LocalStyle.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        val story = state.challenge.story
        if (style.id == ThemeId.RELAY && story != null) {
            Text(
                stringResource(R.string.review_sprig, story.text()),
                style = MaterialTheme.typography.bodySmall,
                color = style.colors.muted,
            )
        }
        Text(
            stringResource(R.string.your_task),
            style = MaterialTheme.typography.titleSmall,
            color = style.colors.accent,
        )
        Text(inlineCode(state.challenge.description.text()), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Lines are not wrapped: they scroll sideways together. */
@Composable
private fun Code(
    state: ReviewUiState,
    onEvent: (ReviewEvent) -> Unit,
    showTask: Boolean,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().background(LocalStyle.current.colors.editor)) {
        val width = maxWidth
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
            if (showTask) {
                Surface(color = LocalStyle.current.colors.bg) { Task(state) }
            }
            Column(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .width(IntrinsicSize.Max)
                    .widthIn(min = width)
                    .padding(vertical = 6.dp),
            ) {
                state.review.code.lines().forEachIndexed { i, line ->
                    CodeLine(i + 1, line, i + 1 in state.selected, state.solved) {
                        onEvent(ReviewEvent.LineTapped(i + 1))
                    }
                }
            }
        }
    }
}

/** A blank line cannot be marked, so it takes less room. */
@Composable
private fun CodeLine(
    number: Int,
    code: String,
    selected: Boolean,
    solved: Boolean,
    onTap: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val blank = code.isBlank()
    val mark = if (solved) colors.pass else colors.accent
    val time = if (LocalReducedMotion.current) 0 else DurationTokens.pressMs
    val background by animateColorAsState(
        if (selected) mark.copy(alpha = 0.18f) else Color.Transparent,
        tween(time),
        label = "line",
    )
    val description = stringResource(R.string.review_line, number, code.trim())
    val tap =
        if (blank) {
            Modifier
        } else {
            Modifier
                .toggleable(value = selected, enabled = !solved, role = Role.Checkbox) { onTap() }
                .semantics { contentDescription = description }
        }
    // Wide enough for the number at any text size.
    val scale = LocalDensity.current.fontScale
    val codeScale = maxOf(1f, LocalAppSettings.current.codeSize.editor / 14f)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (blank) 20.dp else 48.dp)
            .background(background)
            .drawBehind {
                if (selected) drawRect(mark, size = Size(4.dp.toPx(), size.height))
            }.then(tap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            number.toString(),
            fontFamily = CodeFont,
            fontSize = codeSp(14),
            color = colors.muted,
            textAlign = TextAlign.End,
            modifier = Modifier.width(38.dp * scale * codeScale).padding(end = 8.dp).clearAndSetSemantics {},
        )
        Text(
            when {
                !selected -> ""
                solved -> "✔"
                else -> "●"
            },
            color = mark,
            modifier = Modifier.width(20.dp * scale).clearAndSetSemantics {},
        )
        Text(
            colorCode(code, colors),
            fontFamily = CodeFont,
            fontSize = codeSp(14),
            softWrap = false,
            color = colors.text,
            modifier = Modifier.padding(end = 14.dp).clearAndSetSemantics {},
        )
    }
}

/** The verdict on the last answer, a hint, or else how many lines are marked. */
@Composable
private fun Note(
    state: ReviewUiState,
    modifier: Modifier,
) {
    val colors = LocalStyle.current.colors
    val outcome = state.outcome
    val (title, detail) =
        when {
            state.note == ReviewNote.HINT ->
                stringResource(R.string.hint_of, state.hintsShown, state.challenge.hints.size) to
                    state.challenge.hints[state.hintsShown - 1].text()
            state.note == ReviewNote.OUTCOME && outcome != null -> verdict(state, outcome)
            else -> {
                val count = state.selected.size
                val marked =
                    if (count == 0) {
                        stringResource(R.string.review_none_selected)
                    } else {
                        pluralStringResource(R.plurals.review_selected, count, count)
                    }
                Text(
                    marked,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    modifier =
                        Modifier
                            .padding(start = 16.dp, top = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                )
                return
            }
        }
    val color =
        when {
            state.note == ReviewNote.HINT -> colors.hint
            state.solved -> colors.pass
            else -> colors.fail
        }
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.surface)
            .drawBehind { drawRect(color, size = Size(size.width, 2.dp.toPx())) }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = color)
        Text(inlineCode(detail), style = MaterialTheme.typography.bodyMedium)
    }
}

/** The title, with its icon, and the text that explains it. */
@Composable
private fun verdict(
    state: ReviewUiState,
    outcome: ReviewOutcome,
): Pair<String, String> {
    val review = state.review
    val nudge = review.nudge.text()
    if (outcome == ReviewOutcome.Correct) {
        val name = stringResource(principleTexts(review.principle).second)
        return "✔ " + stringResource(R.string.review_correct, name) to review.explanation.text()
    }
    val (title, detail) =
        when (outcome) {
            ReviewOutcome.NeedLines ->
                stringResource(R.string.review_need_lines) to stringResource(R.string.review_need_lines_more)
            is ReviewOutcome.WrongLines ->
                stringResource(R.string.review_bad_lines) to
                    stringResource(R.string.review_bad_lines_more, outcome.right, outcome.extra, outcome.missing)
            ReviewOutcome.WrongPrinciple -> stringResource(R.string.review_bad_principle) to nudge
            ReviewOutcome.MissedProblem -> stringResource(R.string.review_missed_problem) to nudge
            else -> stringResource(R.string.review_no_problem) to nudge
        }
    return "✘ $title" to detail
}

@Composable
private fun Footer(
    state: ReviewUiState,
    onEvent: (ReviewEvent) -> Unit,
    onward: Onward?,
    onNext: () -> Unit,
    onMap: () -> Unit,
) {
    val style = LocalStyle.current
    val large = LocalDensity.current.fontScale > 1.3f
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.solved) {
            if (onward != null) OnwardBar(onward, onNext, onMap)
            OutlinedButton(
                onClick = { onEvent(ReviewEvent.ShowStars) },
                shape = style.buttonShape,
                border = BorderStroke(1.dp, style.colors.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.hint),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
            ) { Text("★ " + stringResource(R.string.review_see_stars), textAlign = TextAlign.Center) }
            return@Column
        }
        val hint: @Composable (Modifier) -> Unit = { modifier ->
            OutlinedButton(
                onClick = { onEvent(ReviewEvent.Hint) },
                shape = style.buttonShape,
                border = BorderStroke(1.dp, style.colors.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.hint),
                modifier = modifier.defaultMinSize(minWidth = 76.dp, minHeight = 52.dp),
            ) { Text(stringResource(R.string.hint), maxLines = 1) }
        }
        val choose: @Composable (Modifier) -> Unit = { modifier ->
            MainButton(stringResource(R.string.review_name_problem) + " ›", modifier) { onEvent(ReviewEvent.Choose) }
        }
        if (large) {
            choose(Modifier.fillMaxWidth())
            hint(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                hint(Modifier)
                choose(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MainButton(
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
) = Button(
    onClick = onClick,
    shape = LocalStyle.current.buttonShape,
    modifier = modifier.defaultMinSize(minHeight = 52.dp),
) { Text(label, textAlign = TextAlign.Center) }

/** The plain name of a principle and its formal one. */
private fun principleTexts(principle: Principle): Pair<Int, Int> =
    when (principle) {
        Principle.SRP -> R.string.principle_srp to R.string.principle_srp_name
        Principle.OCP -> R.string.principle_ocp to R.string.principle_ocp_name
        Principle.LSP -> R.string.principle_lsp to R.string.principle_lsp_name
        Principle.ISP -> R.string.principle_isp to R.string.principle_isp_name
        Principle.DIP -> R.string.principle_dip to R.string.principle_dip_name
        Principle.DRY -> R.string.principle_dry to R.string.principle_dry_name
        Principle.YAGNI -> R.string.principle_yagni to R.string.principle_yagni_name
        Principle.NONE -> R.string.principle_none to R.string.principle_none_name
    }

@Composable
private fun PrincipleSheet(
    state: ReviewUiState,
    onEvent: (ReviewEvent) -> Unit,
) {
    val close = { onEvent(ReviewEvent.ChooseClosed) }
    BottomPanel(stringResource(R.string.review_which), close) {
        Text(
            stringResource(R.string.review_pick_one),
            style = MaterialTheme.typography.bodySmall,
            color = LocalStyle.current.colors.muted,
        )
        // Two to a row, unless the text is too large for that; "nothing is wrong" has its own.
        val perRow = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val rows =
                Principle.entries.filter { it != Principle.NONE }.chunked(perRow) + listOf(listOf(Principle.NONE))
            rows.forEach { row ->
                Row(
                    Modifier.height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach {
                        Choice(it, it == state.principle, Modifier.weight(1f).fillMaxHeight()) {
                            onEvent(ReviewEvent.Picked(it))
                        }
                    }
                }
            }
        }
        PanelButtons(
            stringResource(R.string.review_back),
            close,
            stringResource(R.string.review_check) to { onEvent(ReviewEvent.Check) },
            actionEnabled = state.principle != null,
        )
    }
}

@Composable
private fun Choice(
    principle: Principle,
    selected: Boolean,
    modifier: Modifier,
    onSelect: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val (plain, formal) = principleTexts(principle)
    Row(
        modifier
            .defaultMinSize(minHeight = 52.dp)
            .background(colors.bg, style.cardShape)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.line, style.cardShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(plain), style = MaterialTheme.typography.labelMedium)
            Text(stringResource(formal), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        if (selected) Text("✔", color = colors.accent, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** The second star is for the first try: nothing runs here, so there is no efficiency to measure. */
@Composable
private fun ReviewStars(
    state: ReviewUiState,
    onward: Onward,
    onClose: () -> Unit,
    onNext: () -> Unit,
    onMap: () -> Unit,
) {
    val first = state.misses == 0
    val fine = state.review.principle == Principle.NONE
    StarsPanel(
        lines =
            listOf(
                StarLine(
                    true,
                    stringResource(R.string.review_star_correct),
                    stringResource(
                        if (fine) R.string.review_star_correct_fine else R.string.review_star_correct_detail,
                    ),
                ),
                StarLine(
                    first,
                    stringResource(R.string.review_star_first),
                    stringResource(
                        if (first) R.string.review_star_first_detail else R.string.review_star_first_missed,
                    ),
                ),
                unaidedStar(state.hintsShown),
            ),
        closeLabel = stringResource(R.string.review_see_code),
        onClose = onClose,
        onward = onward,
        onNext = onNext,
        onMap = onMap,
    )
}
