package codehax.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import codehax.content.Curriculum
import codehax.content.MapChapter
import codehax.design.LocalStyle
import codehax.design.language
import kotlin.math.PI
import kotlin.math.sin

/**
 * The mission that closes an act: amber and double-edged, so that it is not taken for a node.
 *
 * @param unlock how far it has opened; 0 while it stays locked
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BossCard(
    boss: MapChapter,
    locked: Boolean,
    unlock: Float,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val node = boss.nodes.single()
    val required = boss.id == Curriculum.FINALE
    val tint = if (locked) colors.muted else colors.hint
    val act = ACT_NUMBERS[node.challenge.act - 1]
    val frame =
        if (locked) {
            Modifier.drawBehind {
                val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                val outline = style.cardShape.createOutline(size, layoutDirection, this)
                drawOutline(outline, colors.line, style = Stroke(2.dp.toPx(), pathEffect = dashes))
            }
        } else {
            Modifier
                .border(BorderStroke(1.dp, tint), style.cardShape)
                .padding(3.dp)
                .border(BorderStroke(1.dp, tint), style.cardShape)
                .clickable(role = Role.Button, onClick = onClick)
        }
    Row(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .graphicsLayer {
                // Swells once as it opens.
                scaleX = 1f + 0.06f * sin(unlock.coerceIn(0f, 1f) * PI.toFloat())
                scaleY = scaleX
            }.then(frame)
            .heightIn(min = 84.dp)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            if (locked) {
                Canvas(Modifier.size(24.dp)) { padlock(colors.muted, colors.bg) }
            } else {
                Text(if (node.solved) "✔" else "◆", style = MaterialTheme.typography.headlineSmall, color = tint)
            }
        }
        Column(Modifier.weight(1f)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.map_boss).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    color = tint,
                )
                if (node.solved) {
                    val spoken = stringResource(R.string.map_boss_stars, node.stars)
                    Text(
                        "★".repeat(node.stars) + "☆".repeat(3 - node.stars),
                        Modifier.semantics { contentDescription = spoken },
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                    )
                } else {
                    Text(
                        stringResource(if (required) R.string.map_boss_required else R.string.map_boss_optional)
                            .uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                        color = tint,
                    )
                }
            }
            val title = node.challenge.title
            Text(
                if (language() == "es") title.es else title.en,
                style = MaterialTheme.typography.titleMedium,
                color = if (locked) colors.muted else colors.text,
            )
            val about =
                when {
                    locked -> R.string.map_boss_locked
                    // Only an optional mission ends by restoring its region.
                    node.solved && !required -> R.string.region_restored
                    else -> R.string.map_boss_about
                }
            Text(stringResource(about, act), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}
