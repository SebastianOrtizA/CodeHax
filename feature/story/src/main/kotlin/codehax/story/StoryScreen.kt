@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package codehax.story

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import codehax.content.Localized
import codehax.content.Speaker
import codehax.content.StoryLine
import codehax.content.Transmission
import codehax.design.CodeFont
import codehax.design.DurationTokens
import codehax.design.LocalStyle
import codehax.design.Playback
import codehax.design.ThemeId
import codehax.design.language
import codehax.design.part
import codehax.design.scanlines
import codehax.design.R as DesignR

@Composable
private fun Localized.text(): String = if (language() == "es") es else en

/**
 * One transmission, typing itself out under its scene.
 *
 * @param number its place in the story
 * @param replay it was opened from the log, and leads back there
 */
@Composable
fun StoryScreen(
    transmission: Transmission,
    number: Int,
    replay: Boolean,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val spanish = language() == "es"
    // Another transmission, or the same one in another language, starts from the beginning.
    key(transmission.id, spanish) {
        val typing =
            remember { Typing(transmission.lines.map { if (spanish) it.text.es.length else it.text.en.length }) }
        Playback(typing.duration) { time, skip ->
            StoryContent(transmission, number, typing, time, replay, skip, onClose)
        }
    }
}

/** The transmission as it looks [time] milliseconds after it began. */
@Composable
internal fun StoryContent(
    transmission: Transmission,
    number: Int,
    typing: Typing,
    time: Float,
    replay: Boolean,
    onSkip: () -> Unit,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    val done = time >= typing.duration
    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            // A short screen keeps its height for the words.
            val scene = minOf(250.dp, maxHeight * 0.32f)
            Column(Modifier.fillMaxSize()) {
                Header(transmission, number, onClose)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clickable(
                            remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !done,
                            onClick = onSkip,
                        ).verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    SceneView(
                        transmission.scene,
                        part(time, 0f, DurationTokens.storySceneMs.toFloat()),
                        seed = number * 97 + 13,
                        message = (transmission.message ?: transmission.title).text().uppercase(),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(scene)
                                .background(style.colors.editor, style.cardShape)
                                .border(1.dp, style.colors.line, style.cardShape),
                    )
                    Lines(transmission.lines, typing, time)
                }
                HorizontalDivider(color = style.colors.line)
                Footer(done, replay, onSkip, onClose)
            }
        }
    }
}

@Composable
private fun Header(
    transmission: Transmission,
    number: Int,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(
                stringResource(R.string.story_number, number).uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                color = style.colors.muted,
            )
            val title = transmission.title.text()
            Text(
                if (style.id == ThemeId.TERMINAL) "> $title" else title,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        IconButton(onClose) {
            Icon(painterResource(DesignR.drawable.ic_close), stringResource(R.string.story_close))
        }
    }
}

@Composable
private fun Lines(
    lines: List<StoryLine>,
    typing: Typing,
    time: Float,
) {
    val colors = LocalStyle.current.colors
    val current = typing.current(time)
    val requesters = remember { List(lines.size) { BringIntoViewRequester() } }
    // With large text the words run past the screen: follow the line being typed.
    LaunchedEffect(current) { if (time < typing.duration) requesters[current].bringIntoView() }
    Column(Modifier.padding(top = 14.dp, bottom = 16.dp)) {
        lines.forEachIndexed { i, line ->
            val (name, color) =
                when (line.who) {
                    Speaker.SYSTEM -> R.string.story_system to colors.muted
                    Speaker.SPRIG -> R.string.story_sprig to colors.accent
                    Speaker.YOU -> R.string.story_you to colors.keyword
                    Speaker.UNKNOWN -> R.string.story_unknown to colors.hint
                }
            val speaker = stringResource(name)
            val text = line.text.text()
            val typed = typing.typed(i, time)
            Line(
                speaker,
                text,
                typed ?: 0,
                cursor = typed != null && i == current && time < typing.duration,
                nameColor = color,
                textColor = if (line.who == Speaker.SYSTEM || line.who == Speaker.UNKNOWN) color else colors.text,
                modifier =
                    Modifier
                        .bringIntoViewRequester(requesters[i])
                        .graphicsLayer { alpha = if (typed == null) 0f else 1f }
                        // A screen reader gets the whole line at once, typed or not.
                        .clearAndSetSemantics { contentDescription = "$speaker: $text" },
            )
        }
    }
}

/**
 * The letters still to come are there but clear, so that nothing moves as they appear; the cursor is
 * the next of them on a block of colour.
 */
@Composable
private fun Line(
    speaker: String,
    text: String,
    typed: Int,
    cursor: Boolean,
    nameColor: Color,
    textColor: Color,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    Column(modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        val name = speaker.uppercase()
        Text(
            if (style.id == ThemeId.TERMINAL) "$ $name" else name,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
            color = nameColor,
        )
        Text(
            buildAnnotatedString {
                val shown = typed.coerceAtMost(text.length)
                append(text.substring(0, shown))
                var rest = shown
                if (cursor) {
                    val block = SpanStyle(color = Color.Transparent, background = style.colors.accent)
                    withStyle(block) { append(if (shown < text.length) text.substring(shown, shown + 1) else " ") }
                    rest = shown + 1
                }
                if (rest < text.length) withStyle(SpanStyle(color = Color.Transparent)) { append(text.substring(rest)) }
            },
            color = textColor,
            fontFamily = CodeFont,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** "Show all" while it types, then the way on. */
@Composable
private fun Footer(
    done: Boolean,
    replay: Boolean,
    onSkip: () -> Unit,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    val modifier =
        Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 16.dp,
                vertical = 10.dp,
            ).defaultMinSize(minHeight = 52.dp)
    if (done) {
        Button(onClose, modifier, shape = style.buttonShape) {
            Text(stringResource(if (replay) R.string.story_to_log else R.string.story_continue))
        }
    } else {
        OutlinedButton(
            onSkip,
            modifier,
            shape = style.buttonShape,
            border = BorderStroke(1.dp, style.colors.accent),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.accent),
        ) { Text(stringResource(R.string.story_show_all)) }
    }
}
