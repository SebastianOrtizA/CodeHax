package codehax.challenge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.content.Challenge
import codehax.design.CodeFont
import codehax.design.Cue
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.SprigDrone
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.design.rememberCue
import codehax.i18n.Messages
import codehax.i18n.RuleMessages
import codehax.judge.CaseResult
import codehax.judge.TestKind

@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val style = LocalStyle.current
    Box(
        modifier
            .fillMaxWidth()
            .background(style.colors.surface, style.cardShape)
            .border(BorderStroke(1.dp, style.colors.line), style.cardShape)
            .padding(14.dp),
    ) { content() }
}

@Composable
private fun Pane(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
internal fun ProblemPane(challenge: Challenge) {
    val style = LocalStyle.current
    Pane {
        if (style.id == ThemeId.RELAY) Sprig(challenge.story?.text() ?: stringResource(R.string.sprig_says))
        Panel {
            Column {
                Text(stringResource(R.string.your_task), style = MaterialTheme.typography.titleSmall)
                Text(inlineCode(challenge.description.text()), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (challenge.rules.isNotEmpty()) {
            val locale = LocalConfiguration.current.locales[0]
            Panel {
                Column {
                    Text(stringResource(R.string.design_rules), style = MaterialTheme.typography.titleSmall)
                    challenge.rules.forEach {
                        Text(
                            inlineCode(
                                "◆ " +
                                    RuleMessages.format(
                                        it.message,
                                        it.params.mapValues { (_, value) -> "$value" },
                                        locale,
                                    ),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        if (challenge.type == "tdd") HowToWin(challenge)
        SizeGoal(challenge)
        // A tdd challenge has none: writing them is the challenge.
        if (challenge.visibleTests.isNotEmpty()) {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.examples), style = MaterialTheme.typography.titleSmall)
                    val name = challenge.signature?.name.orEmpty()
                    challenge.visibleTests.forEach {
                        ScriptBlock(it.script ?: "$name(${it.args.joinToString()}) → ${it.expected}")
                    }
                }
            }
        }
    }
}

/** What the drone guide of the Relay theme says. */
@Composable
private fun Sprig(says: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SprigDrone()
        Panel { Text(says, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
internal fun TestsPane(
    state: ChallengeUiState,
    onEvent: (ChallengeEvent) -> Unit,
) {
    val colors = LocalStyle.current.colors
    val cases = state.verdict?.cases.orEmpty()
    Pane {
        val failed = cases.count { !it.passed }
        val rules = state.verdict?.rules.orEmpty()
        val broken = rules.count { !it.passed }
        val brokenText = pluralStringResource(R.plurals.rules_broken, broken, broken)
        val tdd = state.challenge.type == "tdd"
        val contracts = cases.filter { it.kind == TestKind.CONTRACT }
        val escaped = cases.count { it.kind == TestKind.MUTANT && !it.passed }
        val brokenContracts = contracts.count { !it.passed }
        val summary =
            when {
                state.running && state.submitting -> stringResource(R.string.checking_hidden)
                state.running -> stringResource(R.string.running)
                state.verdict == null -> stringResource(if (tdd) R.string.tdd_not_run else R.string.not_run)
                cases.isEmpty() -> stringResource(R.string.not_compiled)
                escaped > 0 -> "✘ " + pluralStringResource(R.plurals.copies_escaped, escaped, escaped)
                brokenContracts > 0 && brokenContracts == failed && broken == 0 ->
                    "✘ " + pluralStringResource(R.plurals.contracts_broken, failed, failed)
                failed > 0 ->
                    "✘ " + stringResource(R.string.some_failed, failed, cases.size) +
                        if (broken > 0) " · $brokenText" else ""
                broken > 0 -> "✘ " + stringResource(R.string.tests_passed_but, brokenText)
                tdd && state.submitted -> "✔ " + stringResource(R.string.copies_all_caught)
                tdd -> "✔ " + pluralStringResource(R.plurals.own_tests_pass, cases.size, cases.size)
                contracts.isNotEmpty() -> "✔ " + stringResource(R.string.all_met_contracts)
                state.challenge.contracts.isNotEmpty() ->
                    "✔ " + stringResource(R.string.examples_passed, cases.size)
                rules.isNotEmpty() -> "✔ " + stringResource(R.string.all_met)
                state.submitted -> "✔ " + stringResource(R.string.all_passed, cases.size)
                else -> "✔ " + stringResource(R.string.examples_passed, cases.size)
            }
        Text(
            summary,
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (tdd && state.verdict == null && !state.running) Note(R.string.tdd_how_to_run)
        if (state.nudge) NudgeCard(onEvent)
        if (tdd) OwnTestResults(cases, state.submitted) else ChallengeResults(state, cases, onEvent)
        if (rules.isNotEmpty()) {
            GroupTitle(R.string.design_rules)
            rules.forEachIndexed { i, rule ->
                Appearing(rule, cases.size + i) { RuleRow(rule) }
            }
        }
        state.verdict?.takeIf { it.compileErrors.isEmpty() }?.let { verdict ->
            // For tdd the size only matters once the tests have caught every broken copy.
            if (!tdd || (state.submitted && verdict.passed)) SizeResult(state.challenge, verdict.tokens)
        }
        if (!state.submitted && state.verdict?.passed == true) {
            Note(
                when {
                    tdd -> R.string.tdd_ready_submit
                    state.challenge.contracts.isNotEmpty() -> R.string.ready_submit_contracts
                    else -> R.string.ready_submit
                },
            )
        }
        if (state.stars != null && state.submitted) {
            val style = LocalStyle.current
            OutlinedButton(
                onClick = { onEvent(ChallengeEvent.ShowStars) },
                shape = style.buttonShape,
                border = BorderStroke(1.dp, colors.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.hint),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
            ) { Text("★ " + stringResource(R.string.show_stars)) }
        }
    }
}

/** The results of a challenge solved by writing code, as opposed to writing tests. */
@Composable
private fun ChallengeResults(
    state: ChallengeUiState,
    cases: List<CaseResult>,
    onEvent: (ChallengeEvent) -> Unit,
) {
    val contracts = cases.filter { it.kind == TestKind.CONTRACT }
    ContractResults(contracts)
    val function = state.challenge.signature?.name
    val visible = cases.filter { it.kind == TestKind.VISIBLE }
    if (state.submitted && visible.isNotEmpty()) GroupTitle(R.string.examples)
    // After a submit a refactor or contract challenge has much to show, so passed examples take one card.
    val compact = state.challenge.type == "refactor" || state.challenge.contracts.isNotEmpty()
    if (state.submitted && compact && visible.isNotEmpty() && visible.all { it.passed }) {
        Appearing(visible, contracts.size) { HiddenSummary(visible) }
    } else {
        visible.forEachIndexed { i, case ->
            val step = { onEvent(ChallengeEvent.StepThrough(case.number)) }
            if (function != null) {
                TestRow(function, case, i, step)
            } else {
                Appearing(case, i) {
                    Column {
                        ScriptTest(case)
                        StepButton(step)
                    }
                }
            }
        }
    }
    var shown = contracts.size + visible.size
    for ((kind, title) in listOf(
        TestKind.HIDDEN to R.string.hidden_tests,
        TestKind.EXTENSION to R.string.extension_tests,
        TestKind.GENERATED to R.string.random_tests,
    )) {
        val group = cases.filter { it.kind == kind }
        if (group.isEmpty()) continue
        GroupTitle(title)
        Appearing(group, shown++) { HiddenSummary(group) }
    }
}

@Composable
internal fun Note(text: Int) =
    Panel { Text(inlineCode(stringResource(text)), style = MaterialTheme.typography.bodyMedium) }

@Composable
internal fun GroupTitle(title: Int) = GroupTitle(AnnotatedString(stringResource(title)))

@Composable
internal fun GroupTitle(title: AnnotatedString) =
    Text(title, style = MaterialTheme.typography.titleSmall, color = LocalStyle.current.colors.muted)

/** A result card that slides in after the ones above it. */
@Composable
internal fun Appearing(
    key: Any,
    index: Int,
    content: @Composable () -> Unit,
) {
    val still = LocalReducedMotion.current
    val shown = remember(key) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(key) {
        shown.animateTo(1f, tween(DurationTokens.testRowMs, delayMillis = index * DurationTokens.testStaggerMs))
    }
    Panel(
        Modifier.graphicsLayer {
            alpha = shown.value
            translationY = (1 - shown.value) * 14.dp.toPx()
        },
        content,
    )
}

@Composable
private fun TestRow(
    function: String,
    case: CaseResult,
    index: Int,
    onStep: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val color = if (case.passed) colors.pass else colors.fail
    Appearing(case, index) {
        Column {
            Row(
                Modifier.semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (case.passed) "✔" else "✘", color = color, style = MaterialTheme.typography.titleLarge)
                Column {
                    Text(
                        resultTitle(case),
                        color = color,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    val details = case.details ?: return@Column
                    Text(
                        "$function(${details.args})",
                        fontFamily = CodeFont,
                        fontSize = codeSp(16),
                        lineHeight = codeSp(24),
                    )
                    Text(
                        stringResource(R.string.expected, details.expected),
                        fontFamily = CodeFont,
                        fontSize = codeSp(16),
                        lineHeight = codeSp(24),
                    )
                    val actual = details.actual
                    if (!case.passed &&
                        actual != null
                    ) {
                        Text(
                            stringResource(R.string.got, actual),
                            fontFamily = CodeFont,
                            fontSize = codeSp(16),
                            lineHeight = codeSp(24),
                        )
                    }
                    details.error?.let {
                        Text(inlineCode(Messages.format(it, LocalConfiguration.current.locales[0])), color = color)
                    }
                }
            }
            StepButton(onStep)
        }
    }
}

/** Runs the example again, one line at a time. */
@Composable
private fun StepButton(onClick: () -> Unit) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick = onClick,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.accent),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.accent),
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().defaultMinSize(minHeight = 48.dp),
    ) { Text("▷ " + stringResource(R.string.step_this), textAlign = TextAlign.Center) }
}

@Composable
internal fun OutputPane(state: ChallengeUiState) {
    val printed =
        state.verdict
            ?.cases
            .orEmpty()
            .mapNotNull { it.details?.output }
            .joinToString("")
    Pane {
        Panel {
            Text(
                when {
                    state.verdict == null -> stringResource(R.string.output_empty)
                    printed.isEmpty() -> stringResource(R.string.output_none)
                    else -> printed
                },
                fontFamily = CodeFont,
                fontSize = codeSp(16),
                lineHeight = codeSp(24),
            )
        }
    }
}

/** The sound and vibration of a result. */
@Composable
internal fun EffectCue(effect: Effect?) {
    val cue = rememberCue()
    LaunchedEffect(effect) {
        when (effect) {
            Effect.PASSED -> cue(Cue.SOLVED)
            Effect.FAILED -> cue(Cue.FAIL)
            Effect.EXAMPLES_PASSED -> cue(Cue.PASS)
            null -> Unit
        }
    }
}

/** Plays once after all tests pass; a tap skips it. */
@Composable
internal fun Celebration(onDone: () -> Unit) {
    val style = LocalStyle.current
    val colors = style.colors
    val progress = remember { Animatable(0f) }
    val still = LocalReducedMotion.current
    LaunchedEffect(Unit) {
        if (!still) progress.animateTo(1f, tween(DurationTokens.celebrateMs))
        onDone()
    }
    if (still) return
    Box(Modifier.fillMaxSize().clickable(onClick = onDone), contentAlignment = Alignment.Center) {
        when (style.id) {
            ThemeId.TERMINAL -> Stamp(stringResource(R.string.win_terminal)) { progress.value }
            ThemeId.RELAY -> {
                Canvas(Modifier.size(320.dp)) {
                    val t = progress.value
                    val fade = 1 - t
                    drawCircle(
                        colors.accent.copy(alpha = fade),
                        radius = 40.dp.toPx() + 120.dp.toPx() * t,
                        style = Stroke(3.dp.toPx()),
                    )
                    repeat(12) {
                        rotate(it * 30f) {
                            drawOval(
                                colors.accent.copy(alpha = fade),
                                Offset(center.x - 10.dp.toPx(), center.y - 140.dp.toPx() * t - 20.dp.toPx()),
                                Size(20.dp.toPx(), 36.dp.toPx()),
                            )
                        }
                    }
                }
                Stamp(stringResource(R.string.win_relay)) { progress.value }
            }
            ThemeId.STUDIO ->
                Canvas(Modifier.size(120.dp).graphicsLayer { alpha = fadeOut(progress.value) }) {
                    drawCircle(colors.surface)
                    val unit = size.width / 60
                    val check =
                        Path().apply {
                            moveTo(16 * unit, 31 * unit)
                            lineTo(26 * unit, 41 * unit)
                            lineTo(45 * unit, 19 * unit)
                        }
                    val drawn = Path()
                    PathMeasure().apply { setPath(check, false) }.let {
                        it.getSegment(0f, it.length * (progress.value * 2.5f).coerceAtMost(1f), drawn, true)
                    }
                    drawPath(drawn, colors.pass, style = Stroke(6 * unit, cap = StrokeCap.Round))
                }
        }
    }
}

private fun fadeOut(progress: Float) = ((1 - progress) * 5).coerceAtMost(1f)

@Composable
private fun Stamp(
    text: String,
    progress: () -> Float,
) {
    val style = LocalStyle.current
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = style.colors.accent,
        modifier =
            Modifier
                .graphicsLayer {
                    val t = progress()
                    val scale = 1f + 1.4f * (1 - (t * 4).coerceAtMost(1f))
                    scaleX = scale
                    scaleY = scale
                    alpha = minOf((t * 4).coerceAtMost(1f), fadeOut(t))
                }.background(style.colors.bg, style.cardShape)
                .border(2.dp, style.colors.accent, style.cardShape)
                .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}
