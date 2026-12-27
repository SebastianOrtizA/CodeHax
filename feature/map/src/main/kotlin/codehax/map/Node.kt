package codehax.map

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import codehax.content.Challenge
import codehax.content.Curriculum
import codehax.content.MapNode
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.language
import codehax.design.part
import kotlin.math.PI
import kotlin.math.sin

/** How much of the node animations has played: 1 means finished, or nothing to play. */
internal data class NodeMotion(
    /** A newly solved node blooming. */
    val bloom: Float = 1f,
    /** A newly opened node unlocking. */
    val unlock: Float = 1f,
)

/** The left edge of the cable and the width of the dots on it. */
internal val DOT = 48.dp
private val CABLE = 2.dp

/** Draws the cable above and below a dot, lit where power has reached. */
internal fun Modifier.cable(
    line: Color,
    lit: Color,
    top: Boolean?,
    bottom: Boolean?,
    gap: androidx.compose.ui.unit.Dp,
): Modifier =
    drawBehind {
        val x = DOT.toPx() / 2 - CABLE.toPx() / 2
        val half = gap.toPx() / 2
        if (top != null) {
            drawRect(if (top) lit else line, Offset(x, 0f), Size(CABLE.toPx(), size.height / 2 - half))
        }
        if (bottom != null) {
            drawRect(
                if (bottom) lit else line,
                Offset(x, size.height / 2 + half),
                Size(CABLE.toPx(), size.height / 2 - half),
            )
        }
    }

@Composable
internal fun NodeRow(
    node: MapNode,
    motion: NodeMotion,
    next: Boolean,
    poweredIn: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val locked = !node.open
    val title = if (language() == "es") node.challenge.title.es else node.challenge.title.en
    val type = stringResource(typeName(node.challenge))
    val status =
        when {
            node.solved -> stringResource(R.string.node_stars, node.stars)
            locked -> stringResource(R.string.locked)
            else -> stringResource(R.string.ready)
        }
    Row(
        Modifier
            .fillMaxWidth()
            .cable(colors.line, colors.accent, top = poweredIn, bottom = node.solved, gap = DOT)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $type, $status" }
            .heightIn(min = 76.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Dot(node, motion, next)
        NodeCard(node, motion, title, type, Modifier.weight(1f).clearAndSetSemantics {})
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NodeCard(
    node: MapNode,
    motion: NodeMotion,
    title: String,
    type: String,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    val colors = style.colors
    // While it unlocks, the card looks locked until the padlock has opened.
    val locked = !node.open || motion.unlock < 0.65f
    val border = if (node.open && !node.solved && !locked) colors.accent else colors.line
    Column(
        modifier
            .drawBehind {
                val outline = style.cardShape.createOutline(size, layoutDirection, this)
                if (!locked) drawOutline(outline, colors.surface)
                val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                drawOutline(outline, border, style = Stroke(1.dp.toPx(), pathEffect = dashes.takeIf { locked }))
            }.padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = if (locked) colors.muted else colors.text)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(type, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            if (node.solved) {
                Row {
                    Text("★".repeat(node.stars), style = MaterialTheme.typography.bodySmall, color = colors.hint)
                    Text("☆".repeat(3 - node.stars), style = MaterialTheme.typography.bodySmall, color = colors.muted)
                }
            } else {
                Text(
                    stringResource(if (locked) R.string.locked else R.string.ready),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
    }
}

/** An api challenge is about objects only once the player has met classes. */
private fun typeName(challenge: Challenge): Int =
    when (challenge.type) {
        "api" -> if (beforeClasses(challenge.chapter)) R.string.type_io else R.string.type_api
        "refactor" -> R.string.type_refactor
        "tdd" -> R.string.type_tdd
        "review" -> R.string.type_review
        else -> R.string.type_io
    }

private fun beforeClasses(chapter: String): Boolean {
    val chapters = Curriculum.chapters
    return chapters.indexOf(chapter) < chapters.indexOf("classes")
}

/** Grows past its size and settles back. */
private fun pop(time: Float): Float = 1f + 0.35f * sin(time * PI.toFloat()) - 0.7f * (1f - part(time, 0f, 0.5f))

@Composable
private fun Dot(
    node: MapNode,
    motion: NodeMotion,
    next: Boolean,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val shape = if (style.id == ThemeId.TERMINAL) style.cardShape else CircleShape
    val unlock = motion.unlock
    val unlocking = node.open && !node.solved && unlock < 1f
    val locked = !node.open
    val opened =
        if (unlocking) {
            part(unlock, 0.3f, 0.65f)
        } else if (locked) {
            0f
        } else {
            1f
        }
    val pulse =
        if (next && !unlocking && !LocalReducedMotion.current) {
            val transition = rememberInfiniteTransition(label = "next")
            val time by transition.animateFloat(
                0f,
                1f,
                infiniteRepeatable(tween(1600), RepeatMode.Restart),
                label = "pulse",
            )
            time
        } else {
            null
        }
    Box(
        Modifier
            .clearAndSetSemantics {}
            .size(DOT)
            .graphicsLayer {
                val bloom = if (node.solved && motion.bloom < 1f) pop(part(motion.bloom, 0f, 0.6f)) else 1f
                scaleX = bloom
                scaleY = bloom
                clip = false
            }.drawBehind {
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(outline, if (node.solved) colors.accent else colors.bg)
                val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                drawOutline(
                    outline,
                    lerp(colors.line, colors.accent, if (node.solved) 1f else opened),
                    style = Stroke(2.dp.toPx(), pathEffect = dashes.takeIf { opened < 0.5f && !node.solved }),
                )
                if (pulse != null) {
                    val grow = 1f + 0.6f * pulse
                    val ring = shape.createOutline(size * grow, layoutDirection, this)
                    drawContext.transform.translate(size.width * (1 - grow) / 2, size.height * (1 - grow) / 2)
                    drawOutline(ring, colors.accent.copy(alpha = 0.9f * (1 - pulse)), style = Stroke(2.dp.toPx()))
                    drawContext.transform.translate(-size.width * (1 - grow) / 2, -size.height * (1 - grow) / 2)
                }
                if (node.solved && motion.bloom > 0f && motion.bloom < 1f) petals(motion.bloom, colors.accent, style.id)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (locked || (unlocking && unlock < 0.85f)) {
            val gone = part(unlock, 0.7f, 0.85f).takeIf { unlocking } ?: 0f
            Canvas(
                Modifier.size(24.dp).graphicsLayer {
                    // The padlock rattles before it gives way.
                    rotationZ = if (unlocking && unlock < 0.32f) 14f * sin(unlock / 0.32f * 6 * PI.toFloat()) else 0f
                    alpha = 1f - gone
                    scaleX = 1f - 0.7f * gone
                    scaleY = scaleX
                },
            ) {
                val color = if (unlocking) lerp(colors.muted, colors.accent, opened) else colors.muted
                padlock(color, colors.bg, if (unlocking) part(unlock, 0.32f, 0.62f) else 0f)
            }
        } else {
            val appear = if (unlocking) part(unlock, 0.75f, 1f) else 1f
            Text(
                if (node.solved) "✔" else node.number.toString(),
                Modifier.graphicsLayer {
                    scaleX = if (unlocking) pop(appear) else 1f
                    scaleY = scaleX
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (node.solved) colors.onAccent else colors.accent,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.petals(
    time: Float,
    color: Color,
    theme: ThemeId,
) {
    val width = if (theme == ThemeId.TERMINAL) 6.dp.toPx() else 10.dp.toPx()
    val height = 16.dp.toPx()
    val distance = 10.dp.toPx() + 42.dp.toPx() * time
    repeat(10) {
        rotate(it * 36f) {
            val at = Offset(center.x - width / 2, center.y - distance - height / 2)
            val petal = color.copy(alpha = 1f - time)
            if (theme == ThemeId.TERMINAL) {
                drawRect(petal, at, Size(width, height))
            } else {
                drawOval(petal, at, Size(width, height))
            }
        }
    }
}
