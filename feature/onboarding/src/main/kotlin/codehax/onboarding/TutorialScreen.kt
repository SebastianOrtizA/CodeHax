package codehax.onboarding

import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.design.CodeFont
import codehax.design.Cue
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.Playback
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.design.part
import codehax.design.rememberCue
import codehax.design.scanlines
import codehax.editor.colorCode

/*
 * The tutorial is one practice challenge played in moves, each with a single thing to tap, so that it
 * cannot be failed: open the code, press three keys, run, submit.
 */
private const val OPEN_CODE = 0
private const val FIRST_KEY = 1
private const val RUN = 4
private const val SUBMIT = 5

/** The move after the last one: the stars. */
const val TUTORIAL_DONE = 6

private const val STEPS = 4

/** The line the player builds, one key at a time. */
private val PIECES = listOf("print(", "\"Ping,\", ", "node)")
private val KEYS = listOf("print", "\"Ping,\"", "node")

private enum class PracticeTab(
    @StringRes val title: Int,
) {
    PROBLEM(R.string.onboarding_tab_problem),
    CODE(R.string.onboarding_tab_code),
    TESTS(R.string.onboarding_tab_tests),
    OUTPUT(R.string.onboarding_tab_output),
}

/**
 * @param move how many taps the player has made, up to [TUTORIAL_DONE]
 * @param onAdvance the glowing thing was tapped
 */
@Composable
fun TutorialScreen(
    move: Int,
    onAdvance: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
) {
    val style = LocalStyle.current
    val cue = rememberCue()
    // The same answers the taps will get in a real challenge.
    val advance = {
        if (move in FIRST_KEY until RUN) cue(Cue.KEY)
        if (move == RUN) cue(Cue.PASS)
        onAdvance()
    }
    val step =
        when {
            move == OPEN_CODE -> 1
            move < RUN -> 2
            move == RUN -> 3
            else -> STEPS
        }
    val tab =
        when (step) {
            1 -> PracticeTab.PROBLEM
            STEPS -> PracticeTab.TESTS
            else -> PracticeTab.CODE
        }
    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        Box(Modifier.safeDrawingPadding()) {
            val done = move >= TUTORIAL_DONE
            // While the stars are up, a screen reader must not reach what they cover.
            Column(Modifier.fillMaxSize().then(if (done) Modifier.clearAndSetSemantics {} else Modifier)) {
                TutorialHeader(step, onSkip)
                PracticeTabs(tab, glowing = PracticeTab.CODE.takeIf { move == OPEN_CODE }, onAdvance)
                Coach(step)
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    when (tab) {
                        PracticeTab.PROBLEM -> Task()
                        PracticeTab.TESTS -> Results()
                        else -> Code(move)
                    }
                }
                if (step == 2) Keys(move - FIRST_KEY, advance)
                if (step > 1) Buttons(move, advance)
            }
            if (done) Stars(onDone)
        }
    }
}

@Composable
private fun TutorialHeader(
    step: Int,
    onSkip: () -> Unit,
) {
    val style = LocalStyle.current
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val title = stringResource(R.string.onboarding_practice)
            Text(
                if (style.id == ThemeId.TERMINAL) "> $title" else title,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.onboarding_step, step, STEPS),
                style = MaterialTheme.typography.bodySmall,
                color = style.colors.muted,
            )
        }
        TextButton(onSkip, Modifier.defaultMinSize(minHeight = 48.dp)) {
            Text(stringResource(R.string.onboarding_skip), color = style.colors.muted)
        }
    }
}

/** A border that breathes around the one thing to tap; still when motion is reduced. */
@Composable
private fun Modifier.glow(on: Boolean): Modifier {
    if (!on) return this
    val style = LocalStyle.current
    if (LocalReducedMotion.current) return border(3.dp, style.colors.hint, style.buttonShape)
    val pulse by rememberInfiniteTransition(label = "glow").animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "glow",
    )
    return border(3.dp, style.colors.hint.copy(alpha = pulse), style.buttonShape)
}

@Composable
private fun PracticeTabs(
    selected: PracticeTab,
    glowing: PracticeTab?,
    onAdvance: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        PracticeTab.entries.forEach { tab ->
            val on = tab == selected
            Column(
                Modifier
                    .width(IntrinsicSize.Max)
                    .glow(tab == glowing)
                    .clickable(enabled = tab == glowing, role = Role.Tab, onClick = onAdvance)
                    .semantics { this.selected = on }
                    .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(tab.title),
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        when {
                            tab == glowing -> colors.hint
                            on -> colors.accent
                            else -> colors.muted
                        },
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                HorizontalDivider(thickness = 2.dp, color = if (on) colors.accent else colors.line)
            }
        }
    }
}

/** What to do now, in words. */
@Composable
private fun Coach(step: Int) {
    val style = LocalStyle.current
    val text =
        when (step) {
            1 -> R.string.onboarding_coach_read
            2 -> R.string.onboarding_coach_write
            3 -> R.string.onboarding_coach_run
            else -> R.string.onboarding_coach_submit
        }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .border(BorderStroke(1.dp, style.colors.hint), style.cardShape)
            .background(style.colors.surface, style.cardShape)
            // Large text must leave the screen under it in sight.
            .heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            stringResource(R.string.onboarding_step, step, STEPS),
            style = MaterialTheme.typography.titleSmall,
            color = style.colors.hint,
        )
        Text(inlineCode(stringResource(text)), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Task() {
    val style = LocalStyle.current
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.onboarding_your_task), style = MaterialTheme.typography.titleSmall)
        Text(inlineCode(stringResource(R.string.onboarding_task)), style = MaterialTheme.typography.bodyLarge)
        Text(
            inlineCode(stringResource(R.string.onboarding_task_example)),
            style = MaterialTheme.typography.bodyMedium,
            color = style.colors.muted,
        )
        Text(
            "Ping, gate",
            fontFamily = CodeFont,
            fontSize = codeSp(16),
            lineHeight = codeSp(24),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(style.colors.editor, style.cardShape)
                    .border(1.dp, style.colors.line, style.cardShape)
                    .padding(10.dp),
        )
    }
}

@Composable
private fun Code(move: Int) {
    val colors = LocalStyle.current.colors
    val typed = PIECES.take((move - FIRST_KEY).coerceIn(0, PIECES.size)).joinToString("")
    // The bar is where the next key will write.
    val line = "  " + typed + if (move < RUN) "▏" else ""
    val code = "func ping(node)\n$line\nend"
    val style = TextStyle(fontFamily = CodeFont, fontSize = codeSp(14), lineHeight = codeSp(24), color = colors.text)
    Row(Modifier.fillMaxWidth().background(colors.editor).padding(vertical = 10.dp)) {
        Text(
            "1\n2\n3",
            style = style.copy(color = colors.muted, textAlign = TextAlign.End),
            modifier = Modifier.padding(start = 16.dp, end = 12.dp).clearAndSetSemantics {},
        )
        Text(colorCode(code, colors), style = style)
    }
}

@Composable
private fun Results() {
    val style = LocalStyle.current
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("gate", "core").forEach { node ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(style.colors.surface, style.cardShape)
                    .border(1.dp, style.colors.line, style.cardShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "✔ " + stringResource(R.string.onboarding_pass),
                    style = MaterialTheme.typography.titleSmall,
                    color = style.colors.pass,
                )
                Text(
                    "ping(\"$node\")  →  Ping, $node",
                    fontFamily = CodeFont,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** A few keys of the key bar, of which only the next one to press works. */
@Composable
private fun Keys(
    typed: Int,
    onAdvance: () -> Unit,
) {
    val style = LocalStyle.current
    val large = LocalDensity.current.fontScale > 1.3f
    FlowRow(
        Modifier.fillMaxWidth().background(style.colors.surface).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        (listOf("for", "if") + KEYS + "return").forEach { key ->
            val next = key == KEYS.getOrNull(typed)
            Box(
                Modifier
                    // Large text needs each key as wide as its word.
                    // Room in proportion to the word, or the longest one is cut.
                    .then(if (large) Modifier else Modifier.weight(maxOf(key.length, 4).toFloat()))
                    .alpha(if (next) 1f else 0.35f)
                    .background(style.colors.bg, style.buttonShape)
                    .border(1.dp, style.colors.line, style.buttonShape)
                    .glow(next)
                    .clickable(enabled = next, role = Role.Button, onClick = onAdvance)
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    key,
                    fontFamily = CodeFont,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (next) style.colors.hint else style.colors.text,
                    maxLines = 1,
                )
            }
        }
    }
}

/** "Hint", "Run" and "Submit" as they are in a challenge, of which only the glowing one works. */
@Composable
private fun Buttons(
    move: Int,
    onAdvance: () -> Unit,
) {
    val style = LocalStyle.current
    val large = LocalDensity.current.fontScale > 1.3f

    @Composable
    fun action(
        @StringRes text: Int,
        next: Boolean,
        modifier: Modifier,
    ) {
        Button(
            onClick = onAdvance,
            enabled = next,
            shape = style.buttonShape,
            border = BorderStroke(1.dp, if (next) style.colors.hint else style.colors.line),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = style.colors.surface,
                    contentColor = style.colors.hint,
                    disabledContainerColor = style.colors.surface,
                    disabledContentColor = style.colors.muted,
                ),
            contentPadding = PaddingValues(horizontal = 6.dp),
            modifier = modifier.glow(next).defaultMinSize(minHeight = 52.dp),
        ) { Text(stringResource(text), maxLines = 1) }
    }
    val hint: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedButton(
            onClick = {},
            enabled = false,
            shape = style.buttonShape,
            border = BorderStroke(1.dp, style.colors.line),
            contentPadding = PaddingValues(horizontal = 6.dp),
            modifier = modifier.defaultMinSize(minWidth = 76.dp, minHeight = 52.dp),
        ) { Text(stringResource(R.string.onboarding_hint), maxLines = 1) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!large) hint(Modifier)
            action(R.string.onboarding_run, move == RUN, Modifier.weight(1f))
            action(R.string.onboarding_submit, move == SUBMIT, Modifier.weight(1f))
        }
        // Large text leaves no room for three side by side.
        if (large) hint(Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

private const val STARS_MS = 1200

/** The first three stars, and what each of them was for. */
@Composable
private fun Stars(onDone: () -> Unit) {
    val style = LocalStyle.current
    val title =
        stringResource(
            if (style.id == ThemeId.TERMINAL) R.string.onboarding_granted else R.string.onboarding_solved,
        )
    val cue = rememberCue()
    LaunchedEffect(Unit) { cue(Cue.SOLVED) }
    Box(
        Modifier.fillMaxSize().background(style.colors.bg.copy(alpha = 0.9f)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Playback(STARS_MS) { time, _ ->
            Column(
                Modifier
                    .padding(20.dp)
                    .graphicsLayer {
                        val landed = part(time, 0f, 300f)
                        scaleX = 1.3f - 0.3f * landed
                        scaleY = scaleX
                        alpha = landed
                    }.background(style.colors.bg, style.cardShape)
                    .border(3.dp, style.colors.accent, style.cardShape)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
                    .semantics { paneTitle = title },
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = style.colors.accent)
                Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { i ->
                        val from = 300f + i * 200f
                        Text(
                            "★",
                            style = MaterialTheme.typography.displaySmall,
                            color = style.colors.hint,
                            modifier =
                                Modifier.graphicsLayer {
                                    val popped = part(time, from, from + 300f)
                                    scaleX = 2f - popped
                                    scaleY = scaleX
                                    alpha = popped
                                },
                        )
                    }
                }
                Text(stringResource(R.string.onboarding_stars), style = MaterialTheme.typography.bodyLarge)
                Column(Modifier.fillMaxWidth()) {
                    listOf(
                        R.string.onboarding_star_tests,
                        R.string.onboarding_star_efficient,
                        R.string.onboarding_star_hints,
                    ).forEach { Text("★ " + stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                }
                PrimaryButton(stringResource(R.string.onboarding_to_map), onDone)
            }
        }
    }
}
