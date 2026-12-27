package codehax.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import codehax.content.Curriculum
import codehax.content.MapChapter
import codehax.content.RelayMap
import codehax.design.BottomPanel
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.language
import codehax.design.part
import kotlin.math.PI
import kotlin.math.sin

/** What stands for each track on its dot. */
private val TRACK_MARKS =
    mapOf(
        "series" to "1,1",
        "binary" to "01",
        "ciphers" to "a→d",
        "sorting" to "↕",
        "searching" to "?",
        "networks" to "•-•",
        "puzzles" to "()",
        "linked" to "→→",
        "trees" to "Y",
    )

/** The line that sets the side missions apart from the acts, and how far the player is with them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SideHeader(tracks: List<MapChapter>) {
    val colors = LocalStyle.current.colors
    val nodes = tracks.flatMap { it.nodes }
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        HorizontalDivider(thickness = 2.dp, color = colors.line)
        Text(
            stringResource(R.string.map_side_missions),
            Modifier.padding(top = 14.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stars(nodes, MaterialTheme.typography.titleSmall, total = false)
            Text(
                stringResource(R.string.map_side_solved, nodes.count { it.solved }, nodes.size),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        Text(stringResource(R.string.map_side_about), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

/** The side missions as one row, until the first of them opens. */
@Composable
internal fun ShutSideRow(onClick: () -> Unit) {
    val style = LocalStyle.current
    val colors = style.colors
    val after = chapterName(Curriculum.side.first().after)
    Column(Modifier.padding(top = 26.dp)) {
        HorizontalDivider(thickness = 2.dp, color = colors.line)
        Row(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .outlined(dashed = true)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 72.dp)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Canvas(Modifier.size(24.dp)) { padlock(colors.muted, colors.bg) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.map_side_missions), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.locked) + " · " + stringResource(R.string.map_side_opens_after, after),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
    }
}

/** A card outline; dashed and unfilled while locked. */
@Composable
private fun Modifier.outlined(dashed: Boolean): Modifier {
    val style = LocalStyle.current
    val colors = style.colors
    return drawBehind {
        val outline = style.cardShape.createOutline(size, layoutDirection, this)
        drawOutline(outline, if (dashed) colors.bg else colors.surface)
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        drawOutline(outline, colors.line, style = Stroke(1.dp.toPx(), pathEffect = dashes.takeIf { dashed }))
    }
}

/**
 * A side track: a tap folds its challenges open, or says what opens it.
 *
 * @param unlock how far its padlock has opened; null once it is gone
 * @param after the chapter that opens it
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrackRow(
    track: MapChapter,
    open: Boolean,
    unlock: Float?,
    after: String?,
    onClick: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val locked = unlock != null
    val folded = stringResource(if (open) R.string.map_expanded else R.string.map_collapsed)
    Row(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .outlined(dashed = locked)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { if (!locked) stateDescription = folded }
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TrackDot(track, unlock)
        Column(Modifier.weight(1f)) {
            Text(
                chapterName(track.id),
                style = MaterialTheme.typography.titleSmall,
                color = if (locked) colors.muted else colors.text,
            )
            if (locked) {
                val opens =
                    after?.let { stringResource(R.string.map_side_opens_after, chapterName(it)) }
                        ?: stringResource(R.string.locked)
                Text(opens, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.map_side_solved, track.solved, track.nodes.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    Stars(track.nodes, MaterialTheme.typography.bodySmall, total = true)
                }
            }
        }
        if (!locked) {
            Text(
                if (open) "▲" else "▼",
                Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun TrackDot(
    track: MapChapter,
    unlock: Float?,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val shape = if (style.id == ThemeId.TERMINAL) style.cardShape else CircleShape
    val full = unlock == null && track.solved == track.nodes.size
    val opened = if (unlock == null) 1f else part(unlock, 0.3f, 0.65f)
    Box(
        Modifier
            .clearAndSetSemantics {}
            .size(40.dp)
            .background(if (full) colors.accent else colors.bg, shape)
            .border(BorderStroke(2.dp, lerp(colors.line, colors.accent, opened)), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (unlock != null) {
            Canvas(
                Modifier.size(20.dp).graphicsLayer {
                    // The padlock rattles before it gives way.
                    rotationZ = if (unlock > 0f && unlock < 0.32f) 14f * sin(unlock / 0.32f * 6 * PI.toFloat()) else 0f
                },
            ) {
                padlock(lerp(colors.muted, colors.accent, opened), colors.bg, part(unlock, 0.32f, 0.62f))
            }
        } else {
            Text(
                if (full) "✔" else TRACK_MARKS[track.id].orEmpty(),
                // The mark is a drawing more than text: it keeps its size so that it stays inside the dot.
                style =
                    MaterialTheme.typography.labelMedium.copy(
                        fontSize = with(LocalDensity.current) { 13.dp.toSp() },
                    ),
                color = if (full) colors.onAccent else colors.accent,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Tells of side tracks that have just opened, which are too far down the map to be noticed. */
@Composable
internal fun NewTracks(
    tracks: List<String>,
    onShow: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val names = tracks.map { chapterName(it) }.joinToString(", ")
    val text = if (tracks.size == 1) R.string.map_side_new else R.string.map_side_new_many
    Row(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
            .fillMaxWidth()
            .background(colors.surface, style.cardShape)
            .border(1.dp, colors.accent, style.cardShape)
            .padding(start = 12.dp, top = 6.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(text, names),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = onShow,
            shape = style.buttonShape,
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.map_side_show)) }
    }
}

/** What has to be solved before [track] opens. */
@Composable
internal fun WhyTrackLocked(
    map: RelayMap,
    track: MapChapter,
    onClose: () -> Unit,
    onGo: (String) -> Unit,
) {
    val before = map.chapterBefore(track) ?: return
    // Its chapter may itself be locked still, and then the way there starts further back.
    val first = before.nodes.firstOrNull { it.open && !it.solved } ?: map.next ?: return
    val only = before.nodes.first()
    val title = if (language() == "es") only.challenge.title.es else only.challenge.title.en
    val style = LocalStyle.current
    BottomPanel(stringResource(R.string.still_locked), onClose) {
        Text(
            if (before.nodes.size == 1) {
                stringResource(R.string.solve_one, title, chapterName(track.id))
            } else {
                stringResource(R.string.solve_more, before.missing, chapterName(before.id), chapterName(track.id))
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        MainButton(stringResource(R.string.go_there), null) { onGo(first.id) }
        OutlinedButton(
            onClick = onClose,
            shape = style.buttonShape,
            border = BorderStroke(1.dp, style.colors.line),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.close)) }
    }
}
