package codehax.story

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import codehax.content.Scene
import codehax.design.CodeFont
import codehax.design.CodeHaxColors
import codehax.design.LocalStyle
import codehax.design.part
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Every scene is drawn on a grid of this size, then scaled to the room there is. */
private const val WIDTH = 358f
private const val HEIGHT = 250f

private const val TURN = (2 * PI).toFloat()

/** What a scene is drawn with. [seed] makes its scattered parts the same every time it is shown. */
private class Stage(
    val colors: CodeHaxColors,
    val text: TextMeasurer,
    val seed: Int,
    val message: String,
)

/**
 * The drawing above a transmission. It is decoration: the text says everything, so a screen reader
 * passes over it.
 *
 * @param progress from 0, as it starts, to 1, where it stays
 */
@Composable
internal fun SceneView(
    scene: Scene,
    progress: Float,
    seed: Int,
    message: String,
    modifier: Modifier = Modifier,
) {
    val stage = Stage(LocalStyle.current.colors, rememberTextMeasurer(), seed, message)
    Canvas(modifier.clipToBounds().clearAndSetSemantics {}) {
        val unit = minOf(size.width / WIDTH, size.height / HEIGHT)
        translate((size.width - WIDTH * unit) / 2, (size.height - HEIGHT * unit) / 2) {
            scale(unit, Offset.Zero) {
                when (scene) {
                    Scene.UPLINK -> uplink(stage, progress)
                    Scene.BREACH -> breach(stage, progress)
                    Scene.SCAN -> scan(stage, progress)
                    Scene.POWER -> power(stage, progress)
                    Scene.DECODE -> decode(stage, progress)
                    Scene.CORE -> core(stage, progress)
                }
            }
        }
    }
}

/** A round node of the relay, lit by [on]. */
private fun DrawScope.node(
    colors: CodeHaxColors,
    at: Offset,
    radius: Float,
    on: Float,
) {
    drawCircle(colors.editor, radius, at)
    drawCircle(if (on > 0f) colors.accent else colors.line, radius, at, style = Stroke(2.5f))
    if (on > 0f) drawCircle(colors.accent.copy(alpha = on), radius * 0.55f, at)
}

/** Text in the grid's own units, whatever the size of the player's text: it is part of the drawing. */
private fun DrawScope.glyph(
    stage: Stage,
    text: String,
    centre: Offset,
    height: Float,
    style: TextStyle,
) {
    val layout = stage.text.measure(text, style.copy(fontFamily = CodeFont, fontSize = height.toSp()))
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

/** A dish sends waves and a line out to a node, which wakes. */
private fun DrawScope.uplink(
    stage: Stage,
    progress: Float,
) {
    val colors = stage.colors
    val random = Random(stage.seed)
    repeat(40) { drawCircle(colors.line, 1f, Offset(random.nextFloat() * WIDTH, random.nextFloat() * HEIGHT)) }
    val dish = Offset(60f, HEIGHT - 50)
    val target = Offset(WIDTH - 64, 70f)
    drawLine(colors.muted, Offset(dish.x, HEIGHT - 20), dish, 3f)
    drawArc(colors.accent, -11f, 126f, false, dish - Offset(24f, 24f), Size(48f, 48f), style = Stroke(3f))
    repeat(3) {
        val wave = (progress * 2 - it * 0.25f).coerceIn(0f, 1f)
        if (wave > 0f && wave < 1f) {
            val radius = 20 + wave * 220
            drawArc(
                colors.accent.copy(alpha = 1 - wave),
                -75f,
                80f,
                false,
                dish - Offset(radius, radius),
                Size(radius * 2, radius * 2),
                style = Stroke(2f),
            )
        }
    }
    val sent = part(progress, 0.25f, 0.8f)
    drawLine(
        colors.accent,
        dish,
        dish + (target - dish) * sent,
        2f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 7f)),
    )
    node(colors, target, 20f, part(progress, 0.75f, 1f))
}

/** A ring runs round a padlock, which then opens. */
private fun DrawScope.breach(
    stage: Stage,
    progress: Float,
) {
    val colors = stage.colors
    val random = Random(stage.seed)
    repeat(14) {
        val bits = String(CharArray(11) { if (random.nextBoolean()) '1' else '0' })
        val left = if (it % 2 == 0) 50f else WIDTH - 50
        glyph(stage, bits, Offset(left, 18f + (it / 2) * 32), 12f, TextStyle(colors.line))
    }
    val middle = Offset(WIDTH / 2, HEIGHT / 2 + 12)
    drawCircle(colors.line, 78f, middle, style = Stroke(8f))
    val charged = (progress * 1.6f).coerceAtMost(1f)
    drawArc(colors.accent, -90f, 360f * charged, false, middle - Offset(78f, 78f), Size(156f, 156f), style = Stroke(8f))
    val lift = 16 * part(progress, 0.6f, 0.93f)
    val bow = middle - Offset(0f, 24 + lift)
    val stroke = Stroke(8f, cap = StrokeCap.Round)
    drawArc(colors.accent, 180f, 180f, false, bow - Offset(22f, 22f), Size(44f, 44f), style = stroke)
    drawLine(colors.accent, bow + Offset(-22f, 0f), middle - Offset(22f, 8 + lift), 8f, StrokeCap.Round)
    drawLine(colors.accent, bow + Offset(22f, 0f), middle + Offset(22f, -8f), 8f, StrokeCap.Round)
    drawRect(colors.accent, middle - Offset(34f, 8f), Size(68f, 48f))
    drawCircle(colors.editor, 6f, middle + Offset(0f, 12f))
    drawRect(colors.editor, middle + Offset(-3f, 12f), Size(6f, 16f))
}

/** A radar sweeps round and finds which nodes answer. */
private fun DrawScope.scan(
    stage: Stage,
    progress: Float,
) {
    val colors = stage.colors
    val random = Random(stage.seed)
    val middle = Offset(WIDTH / 2, HEIGHT / 2)
    val swept = progress * TURN

    fun at(
        angle: Float,
        distance: Float,
    ) = middle + Offset(cos(angle - TURN / 4), sin(angle - TURN / 4)) * distance

    listOf(40f, 75f, 110f).forEach { drawCircle(colors.line, it, middle, style = Stroke(1.5f)) }
    repeat(22) {
        val angle = random.nextFloat() * TURN
        val distance = 20 + random.nextFloat() * 90
        val answers = random.nextFloat() > 0.35f
        node(colors, at(angle, distance), 5f, if (angle < swept && answers) 1f else 0f)
    }
    if (progress < 1f) {
        drawArc(
            colors.accent.copy(alpha = 0.25f),
            progress * 360 - 125,
            35f,
            true,
            middle - Offset(112f, 112f),
            Size(224f, 224f),
        )
        drawLine(colors.accent, middle, at(swept, 112f), 2f)
    }
}

/** Cells fill up one by one and send their power to a node. */
private fun DrawScope.power(
    stage: Stage,
    progress: Float,
) {
    val colors = stage.colors
    val cells = 6
    val width = 34f
    val first = (WIDTH - cells * (width + 10)) / 2
    repeat(cells) {
        val left = first + it * (width + 10)
        val full = (progress * cells * 1.3f - it).coerceIn(0f, 1f)
        drawRect(colors.line, Offset(left, HEIGHT - 110), Size(width, 70f), style = Stroke(2f))
        drawRect(colors.muted, Offset(left + 10, HEIGHT - 116), Size(14f, 6f))
        drawRect(colors.accent, Offset(left + 4, HEIGHT - 44 - 62 * full), Size(width - 8, 62 * full))
    }
    val wired = part(progress, 0.6f, 1f)
    val top = Offset(WIDTH / 2, HEIGHT - 116)
    drawLine(colors.accent, top, top - Offset(0f, 50 * wired), 3f)
    node(colors, Offset(WIDTH / 2, 56f), 26f, part(progress, 0.8f, 1f))
}

private const val NOISE = "#%&$@*?/<>=+01"

/** Noise turns, one letter at a time, into the message. */
private fun DrawScope.decode(
    stage: Stage,
    progress: Float,
) {
    val colors = stage.colors
    val random = Random(stage.seed)
    val rows = stage.message.split('\n')
    val longest = rows.maxOf { it.length }
    val step = minOf(24f, (WIDTH - 40) / longest)
    rows.forEachIndexed { row, text ->
        text.forEachIndexed { i, letter ->
            val found = random.nextFloat() * 0.8f + 0.1f
            val noise = random.nextInt(NOISE.length)
            if (letter != ' ') {
                val at = Offset(WIDTH / 2 + (i - (text.length - 1) / 2f) * step, 80f + row * 52)
                val known = progress >= found
                val shown = if (known) letter else NOISE[(noise + (progress * 40).toInt()) % NOISE.length]
                val color = if (known) colors.accent else colors.muted
                glyph(stage, shown.toString(), at, step + 2, TextStyle(color, fontWeight = FontWeight.Bold))
            }
        }
    }
    if (progress < 1f) {
        val y = 30 + progress * (HEIGHT - 60)
        drawLine(colors.accent, Offset(14f, y), Offset(WIDTH - 14, y), 1.5f)
    }
}

/** A tangle pulls itself straight into spokes round the core. */
private fun DrawScope.core(
    stage: Stage,
    progress: Float,
) {
    val colors = stage.colors
    val random = Random(stage.seed)
    val middle = Offset(WIDTH / 2, HEIGHT / 2)
    val count = 10
    val pulled = (progress * 1.5f - 0.2f).coerceIn(0f, 1f)
    val eased = pulled * pulled * (3 - 2 * pulled)
    val points =
        List(count) {
            val angle = it * TURN / count - TURN / 4
            val loose = Offset(30 + random.nextFloat() * (WIDTH - 60), 25 + random.nextFloat() * (HEIGHT - 50))
            val tidy = middle + Offset(cos(angle), sin(angle)) * 95f
            loose + (tidy - loose) * eased
        }
    points.forEachIndexed { i, point ->
        drawLine(colors.hint.copy(alpha = 1 - eased), point, points[(i * 3 + 1) % count], 1.5f)
        drawLine(colors.accent.copy(alpha = eased), middle, point, 2f)
    }
    points.forEach { node(colors, it, 11f, part(progress, 0.7f, 0.95f)) }
    repeat(2) {
        val wave = ((progress - 0.75f) * 4 - it * 0.4f).coerceIn(0f, 1f)
        if (wave > 0f && wave < 1f) {
            drawCircle(colors.accent.copy(alpha = 1 - wave), 30 + wave * 120, middle, style = Stroke(3f))
        }
    }
    node(colors, middle, 24f, eased)
}
