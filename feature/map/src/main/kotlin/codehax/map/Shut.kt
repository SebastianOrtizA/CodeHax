package codehax.map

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.part
import kotlin.math.PI
import kotlin.math.sin

private val SMALL_DOT = 32.dp

/** A dashed outline, filled so that the cable does not show through it. */
private fun Modifier.dashed(
    shape: Shape,
    color: Color,
    fill: Color,
    dashed: Boolean = true,
): Modifier =
    drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, fill)
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        drawOutline(outline, color, style = Stroke(1.5.dp.toPx(), pathEffect = dashes.takeIf { dashed }))
    }

/**
 * A chapter with nothing to play yet: a padlock on the cable and its name.
 *
 * @param unlock how far its padlock has opened; 0 while it stays locked
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShutChapterRow(
    name: String,
    unlock: Float,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val opened = part(unlock, 0.3f, 0.65f)
    val dot = if (style.id == ThemeId.TERMINAL) style.cardShape else CircleShape
    Row(
        Modifier
            .fillMaxWidth()
            .cable(colors.line, colors.accent, top = false, bottom = false, gap = SMALL_DOT)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(DOT, SMALL_DOT), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(SMALL_DOT)
                    .dashed(dot, lerp(colors.line, colors.accent, opened), colors.bg, dashed = opened < 0.5f),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    Modifier.size(20.dp).graphicsLayer {
                        // The padlock rattles before it gives way.
                        rotationZ =
                            if (unlock > 0f && unlock < 0.32f) 14f * sin(unlock / 0.32f * 6 * PI.toFloat()) else 0f
                    },
                ) {
                    padlock(lerp(colors.muted, colors.accent, opened), colors.bg, part(unlock, 0.32f, 0.62f))
                }
            }
        }
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name.uppercase(), style = MaterialTheme.typography.labelMedium, color = colors.muted)
            Text(stringResource(R.string.locked), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

/** A whole act with nothing to play yet, and what it will teach. */
@Composable
internal fun ShutActRow(
    number: Int,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Row(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .dashed(style.cardShape, colors.line, colors.bg)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Canvas(Modifier.size(24.dp)) { padlock(colors.muted, colors.bg) }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(
                    R.string.act_header,
                    ACT_NUMBERS[number - 1],
                    stringArrayResource(R.array.act_names)[number - 1],
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            val learn = stringArrayResource(R.array.act_learn)[number - 1]
            Text(
                stringResource(R.string.locked) + " · " + learn,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}
