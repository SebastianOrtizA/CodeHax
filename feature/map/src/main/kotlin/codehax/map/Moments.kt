package codehax.map

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import codehax.content.MapNode
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.ThemeId
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import codehax.design.R as DesignR

private const val FEW_TICKS = 12

internal val ACT_NUMBERS = listOf("I", "II", "III", "IV", "V")

/**
 * Plays a moment from start to end; [content] draws it at a time in milliseconds. A tap skips to the
 * end, and with reduced motion it starts there.
 */
@Composable
internal fun Playback(
    duration: Int,
    content: @Composable (time: Float, skip: () -> Unit) -> Unit,
) {
    val still = LocalReducedMotion.current
    val clock = remember { Animatable(if (still) duration.toFloat() else 0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { clock.animateTo(duration.toFloat(), tween(duration - clock.value.toInt(), 0, LinearEasing)) }
    content(clock.value) { scope.launch { clock.snapTo(duration.toFloat()) } }
}

/** An act is done: power runs into a big padlock, which bursts open on the next one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActUnlockedScreen(
    cleared: Int,
    nodes: List<MapNode>,
    time: Float,
    onSkip: () -> Unit,
    onEnter: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val names = stringArrayResource(R.array.act_names)
    val number = ACT_NUMBERS[cleared - 1]
    val entered = ACT_NUMBERS[cleared]
    MomentFrame(
        title = stringResource(R.string.act_unlocked, entered),
        time = time,
        burstAt = 2500f,
        onSkip = onSkip,
        onBack = onEnter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Kicker(stringResource(R.string.act_cleared, number), rise(time, 150f))
            Heading(names[cleared - 1], rise(time, 250f))
            // A whole act can have dozens: they get smaller, wrap, and light up faster.
            val many = nodes.size > FEW_TICKS
            val step = minOf(180f, 1800f / nodes.size)
            val gap = if (many) 6.dp else 12.dp
            FlowRow(
                Modifier.padding(top = 12.dp).clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                nodes.forEachIndexed { index, node ->
                    Tick(
                        node.solved,
                        part(time, 350f + index * step, 750f + index * step),
                        if (many) 22.dp else 30.dp,
                    )
                }
            }
            Text(
                "★ ${nodes.sumOf { it.stars }}/${nodes.size * 3}",
                Modifier.padding(top = 8.dp).then(rise(time, 800f)),
                style = MaterialTheme.typography.titleSmall,
                color = colors.hint,
            )
        }
        Vault(time)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Column(rise(time, 2800f), horizontalAlignment = Alignment.CenterHorizontally) {
                Kicker(stringResource(R.string.act_unlocked, entered), Modifier)
                Heading(names[cleared], Modifier, accent = true)
                Text(
                    stringArrayResource(R.array.act_learn)[cleared],
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
            MomentButton(stringResource(R.string.enter_act, entered), time >= 3200f, rise(time, 3200f), onEnter)
        }
    }
}

/** Every challenge is solved: the nodes light up around the relay and it starts to transmit again. */
@Composable
internal fun RestoredScreen(
    nodes: List<MapNode>,
    time: Float,
    onSkip: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    MomentFrame(
        title = stringResource(R.string.restored),
        time = time,
        burstAt = 2900f,
        onSkip = onSkip,
        onBack = onDone,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Kicker(stringResource(R.string.restored_kicker, nodes.size), rise(time, 150f))
            Heading(stringResource(R.string.restored), rise(time, 3100f), accent = true)
        }
        Beacon(nodes.size, time)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Column(rise(time, 3400f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "★ ${nodes.sumOf { it.stars }}/${nodes.size * 3}",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.hint,
                )
                Text(
                    stringResource(R.string.restored_text),
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                )
            }
            MomentButton(stringResource(R.string.back_to_map), time >= 3900f, rise(time, 3900f), onDone)
        }
    }
}

/** Covers the map, with the burst of sparks and the flash of light on top. */
@Composable
private fun MomentFrame(
    title: String,
    time: Float,
    burstAt: Float,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    BackHandler(onBack = onBack)
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.bg)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onSkip)
            .graphicsLayer { alpha = part(time, 0f, 300f) }
            .semantics { paneTitle = title },
    ) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            // Scrolls only when large text does not fit.
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                content = content,
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            sparks(part(time, burstAt, burstAt + 1000f), colors.accent, style.id)
            val flash = sin(part(time, burstAt - 50f, burstAt + 450f) * PI.toFloat())
            drawRect(colors.accent.copy(alpha = 0.45f * flash))
        }
    }
}

/** Fades in while moving up, starting [at] that time. */
@Composable
private fun rise(
    time: Float,
    at: Float,
): Modifier {
    val shown = part(time, at, at + 350f)
    return Modifier.graphicsLayer {
        alpha = shown
        translationY = (1 - shown) * 14.dp.toPx()
    }
}

@Composable
private fun Kicker(
    text: String,
    modifier: Modifier,
) = Text(
    text.uppercase(),
    modifier,
    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp),
    color = LocalStyle.current.colors.muted,
    textAlign = TextAlign.Center,
)

@Composable
private fun Heading(
    text: String,
    modifier: Modifier,
    accent: Boolean = false,
) {
    val colors = LocalStyle.current.colors
    Text(
        text,
        modifier.padding(vertical = 4.dp),
        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = LocalStyle.current.heading),
        color = if (accent) colors.accent else colors.text,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Tick(
    solved: Boolean,
    time: Float,
    side: Dp,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Box(
        Modifier
            .size(side)
            .graphicsLayer {
                scaleX = 0.4f + 0.6f * time + 0.3f * sin(time * PI.toFloat())
                scaleY = scaleX
            }.background(
                if (solved && time > 0f) colors.accent else colors.line,
                if (style.id == ThemeId.TERMINAL) style.cardShape else androidx.compose.foundation.shape.CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (solved && time > 0.5f) {
            Icon(painterResource(DesignR.drawable.ic_check), null, Modifier.size(side * 2 / 3), tint = colors.onAccent)
        }
    }
}

@Composable
private fun MomentButton(
    text: String,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) = Button(
    onClick = onClick,
    // Until it can be seen, a tap on it skips like anywhere else.
    enabled = enabled,
    shape = LocalStyle.current.buttonShape,
    modifier =
        Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .then(modifier),
) { Text(text) }

/** The padlock in its ring, on a grid of 260 by 260. */
@Composable
private fun Vault(time: Float) {
    val colors = LocalStyle.current.colors
    Canvas(Modifier.padding(vertical = 16.dp).size(260.dp).clearAndSetSemantics {}) {
        scale(size.width / 260, Offset.Zero) {
            val middle = Offset(130f, 130f)
            val traced = part(time, 800f, 1600f)
            listOf(
                listOf(Offset(130f, 0f), Offset(130f, 44f)),
                listOf(Offset(0f, 130f), Offset(44f, 130f)),
                listOf(Offset(260f, 130f), Offset(216f, 130f)),
                listOf(Offset(24f, 250f), Offset(68f, 178f)),
                listOf(Offset(236f, 250f), Offset(192f, 178f)),
            ).forEach { (from, to) ->
                drawLine(colors.accent.copy(alpha = 0.7f), from, from + (to - from) * traced, 2f, StrokeCap.Round)
                if (traced == 1f) drawCircle(colors.accent, 5f, to)
            }
            val dashes = PathEffect.dashPathEffect(floatArrayOf(2f, 10f), 120f * part(time, 600f, 2800f))
            drawCircle(colors.accent, 72f, middle, style = Stroke(2f, pathEffect = dashes))
            drawCircle(colors.line, 86f, middle, style = Stroke(8f))
            val charged = part(time, 1200f, 2200f)
            drawArc(
                colors.accent,
                -90f,
                360f * charged * charged,
                false,
                middle - Offset(86f, 86f),
                Size(172f, 172f),
                style = Stroke(8f, cap = StrokeCap.Round),
            )
            val wave = part(time, 2500f, 3400f)
            if (wave > 0f && wave < 1f) {
                drawCircle(colors.accent.copy(alpha = 1 - wave), 80f * (0.6f + 1.8f * wave), middle, style = Stroke(3f))
            }
            // Shakes harder and harder, then jumps as it opens.
            val charge = part(time, 1200f, 2300f)
            val shake = if (charge < 1f) 8f * charge * sin(charge * 16 * PI.toFloat()) else 0f
            val thump = 1f + 0.22f * sin(part(time, 2500f, 2950f) * PI.toFloat())
            rotate(shake, middle) {
                scale(thump, middle) {
                    // The padlock's own grid, five and a half times as large.
                    translate(64f, 62f) {
                        val open = part(time, 2300f, 2800f)
                        padlock(colors.accent, colors.bg, open, unit = 5.5f, stroke = 1.3f)
                        drawCircle(colors.accent, 1.3f * 5.5f, Offset(66f, 80f))
                        drawLine(colors.accent, Offset(66f, 82f), Offset(66f, 96f), 7f, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

/** The relay: one node per challenge around a beacon, lighting up in turn, then waves going out. */
@Composable
private fun Beacon(
    count: Int,
    time: Float,
) {
    val colors = LocalStyle.current.colors
    Canvas(Modifier.padding(vertical = 16.dp).size(280.dp).clearAndSetSemantics {}) {
        val unit = size.width / 280
        val step = 1800f / count

        fun at(index: Int): Offset {
            val angle = 2 * PI * index / count - PI / 2
            return center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (100 * unit)
        }

        fun lit(index: Int) = part(time, 500f + index * step, 500f + (index + 1) * step)
        repeat(3) {
            val wave = part(time, 2600f + it * 350f, 3900f + it * 350f)
            if (wave > 0f && wave < 1f) {
                drawCircle(colors.accent.copy(alpha = 1 - wave), (40 + 130 * wave) * unit, style = Stroke(3 * unit))
            }
        }
        repeat(count) {
            val on = lit(it)
            drawLine(colors.line, center, at(it), 2 * unit)
            drawLine(colors.accent, at(it), at(it) + (center - at(it)) * on, 3 * unit, StrokeCap.Round)
            val next = (it + 1) % count
            drawLine(if (on == 1f && lit(next) == 1f) colors.accent else colors.line, at(it), at(next), 2 * unit)
        }
        repeat(count) {
            val on = lit(it)
            val grow = 1f + 0.5f * sin(on * PI.toFloat())
            drawCircle(if (on > 0f) colors.accent else colors.bg, 13 * unit * grow, at(it))
            drawCircle(if (on > 0f) colors.accent else colors.line, 13 * unit * grow, at(it), style = Stroke(2 * unit))
        }
        val power = part(time, 500f, 2400f)
        val thump = 1f + 0.3f * sin(part(time, 2500f, 3000f) * PI.toFloat())
        drawCircle(colors.accent.copy(alpha = 0.25f * power), (34 + 8 * power) * unit * thump)
        drawCircle(colors.bg, 30 * unit * thump)
        drawCircle(colors.accent, 30 * unit * thump, style = Stroke(4 * unit))
        drawCircle(colors.accent, (6 + 16 * power) * unit * thump)
    }
}

private fun DrawScope.sparks(
    time: Float,
    color: androidx.compose.ui.graphics.Color,
    theme: ThemeId,
) {
    if (time <= 0f || time >= 1f) return
    repeat(36) {
        rotate(it * 10f) {
            val reach = (150 + it * 53 % 170).dp.toPx()
            val distance = 30.dp.toPx() + (reach - 30.dp.toPx()) * (1 - (1 - time) * (1 - time))
            val at = center - Offset(0f, distance)
            val spark = color.copy(alpha = 1 - time)
            val width = 8.dp.toPx() * (1 - time / 2)
            when (theme) {
                ThemeId.TERMINAL -> drawRect(spark, at, Size(width * 0.7f, width * 2))
                ThemeId.RELAY -> drawOval(spark, at, Size(width, width * 1.7f))
                ThemeId.STUDIO -> drawCircle(spark, width / 2, at)
            }
        }
    }
}

internal val ACT_UNLOCK_MS = DurationTokens.actUnlockMs
internal val RESTORED_MS = DurationTokens.relayRestoredMs
