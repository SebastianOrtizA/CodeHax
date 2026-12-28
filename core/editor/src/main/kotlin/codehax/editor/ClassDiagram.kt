package codehax.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import codehax.analysis.Design
import codehax.analysis.DesignBreak
import codehax.analysis.DesignKind
import codehax.analysis.DesignLink
import codehax.analysis.DesignType
import codehax.analysis.LinkKind
import codehax.design.CodeFont
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.codeSp

/** Members listed in a box before the rest are only counted. */
private const val SHOWN_MEMBERS = 4

private fun DesignLink.broken(breaks: List<DesignBreak>) = breaks.any { it.type == from && it.to == to }

/**
 * The classes and interfaces of [design] as boxes, with arrows for what depends on what. What
 * [breaks] a rule is red and marked ✘.
 *
 * @param onPick takes the player to a type in the code; null where there is nowhere to go
 */
@Composable
fun ClassDiagram(
    design: Design,
    modifier: Modifier = Modifier,
    breaks: List<DesignBreak> = emptyList(),
    onPick: ((DesignType) -> Unit)? = null,
) {
    // What has been on screen does not come in again.
    val seen = remember { mutableSetOf<String>() }
    val numbers = design.types.withIndex().associate { (i, type) -> type.name to i }
    val notAllowed = "✘ " + stringResource(R.string.design_not_allowed)
    SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val width = constraints.maxWidth
        val sizes = DiagramSizes(10.dp.roundToPx(), 12.dp.roundToPx(), 48.dp.roundToPx(), 14.dp.roundToPx())
        val room = width - 2 * sizes.margin
        val scale = fontScale.coerceAtLeast(1f)
        val narrowest = (100.dp.toPx() * scale).toInt()
        val most = if (width > 420.dp.roundToPx()) 4 else 3
        val perRow = ((room + sizes.gap) / (narrowest + sizes.gap)).coerceIn(1, most)
        val boxWidth =
            minOf((150.dp.toPx() * scale).toInt(), (room - sizes.gap * (perRow - 1)) / perRow)

        val boxes =
            subcompose("boxes") {
                design.types.forEach { type ->
                    key(type.name) {
                        val fresh = remember { type.name !in seen }
                        Box(design, type, breaks, fresh, onPick)
                        LaunchedEffect(Unit) { seen += type.name }
                    }
                }
            }.map { it.measure(Constraints.fixedWidth(boxWidth)) }

        val shape =
            layoutDiagram(
                boxes.map { it.height },
                design.links.map { numbers.getValue(it.from) to numbers.getValue(it.to) },
                boxWidth,
                perRow,
                width,
                sizes,
            )
        val size = Constraints.fixed(width, shape.height)
        val lines = subcompose("lines") { Lines(design.links, shape.paths, breaks) }.map { it.measure(size) }
        val crosses =
            subcompose("crosses") {
                design.links.filter { it.broken(breaks) }.forEach { _ -> Cross(notAllowed) }
            }.map { it.measure(Constraints(maxWidth = width)) }

        layout(width, shape.height) {
            lines.forEach { it.place(0, 0) }
            boxes.forEachIndexed { i, box -> box.place(shape.spots[i].x, shape.spots[i].y) }
            val broken = design.links.indices.filter { design.links[it].broken(breaks) }
            crosses.zip(broken).forEach { (cross, link) ->
                // Half way along a straight line, else where it turns; never over its own box.
                val path = shape.paths[link]
                val x = (path[0].x - cross.width / 2).coerceIn(0, maxOf(0, width - cross.width))
                val straight = path.all { it.x == path[0].x }
                val middle = if (straight) (path[0].y + path.last().y) / 2 else path[1].y
                val y = minOf(middle - cross.height / 2, path[0].y - cross.height - 2.dp.roundToPx())
                cross.place(IntOffset(x, y))
            }
        }
    }
}

internal fun kindName(kind: DesignKind): Int =
    when (kind) {
        DesignKind.CLASS -> R.string.design_class
        DesignKind.RECORD -> R.string.design_record
        DesignKind.ENUM -> R.string.design_enum
        DesignKind.INTERFACE -> R.string.design_interface
    }

@Composable
private fun Box(
    design: Design,
    type: DesignType,
    breaks: List<DesignBreak>,
    fresh: Boolean,
    onPick: ((DesignType) -> Unit)?,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val still = LocalReducedMotion.current
    val appear = remember { Animatable(if (still || !fresh) 1f else 0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(DurationTokens.tabMs)) }
    val bad = breaks.any { it.type == type.name }
    val kind = stringResource(kindName(type.kind))
    val links = design.links.filter { it.from == type.name }.map { "${linkName(it.kind)} ${it.to}" }
    val spoken =
        (listOf("$kind ${type.name}") + links + listOfNotNull(stringResource(R.string.design_broken).takeIf { bad }))
            .joinToString()
    val corner = if (style.cardShape == style.buttonShape) 8.dp else 10.dp
    Column(
        Modifier
            .graphicsLayer {
                alpha = appear.value
                scaleX = 0.85f + 0.15f * appear.value
                scaleY = scaleX
            }.background(colors.surface, style.cardShape)
            .drawBehind {
                val stroke = (if (bad) 2.dp else 1.dp).toPx()
                drawRoundRect(
                    color =
                        when {
                            bad -> colors.fail
                            type.isInterface -> colors.muted
                            else -> colors.line
                        },
                    cornerRadius = CornerRadius(if (corner == 8.dp) 8.dp.toPx() else 2.dp.toPx()),
                    style =
                        Stroke(
                            stroke,
                            pathEffect =
                                PathEffect
                                    .dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                                    .takeIf { type.isInterface && !bad },
                        ),
                )
            }.then(if (onPick == null) Modifier else Modifier.clickable { onPick(type) })
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .padding(bottom = 4.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // A plain class needs no label.
            if (type.kind != DesignKind.CLASS) {
                Text("«$kind»", style = MaterialTheme.typography.labelSmall, color = colors.muted, maxLines = 1)
            }
            Text(
                if (bad) "✘ ${type.name}" else type.name,
                fontFamily = CodeFont,
                fontSize = codeSp(12),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (type.members.isNotEmpty()) HorizontalDivider(color = colors.line)
        // A broken member is listed even when it is past the ones that fit.
        val marked = type.members.filter { m -> breaks.any { it.type == type.name && it.member == m.name } }
        val shown = (marked + type.members).distinct().take(SHOWN_MEMBERS)
        type.members.filter { it in shown }.forEach { member ->
            val wrong = member in marked
            val name = if (member.method) "${member.name}()" else member.name
            Text(
                (if (wrong) "✘ " else "") + (if (member.private) "− " else "") + name,
                Modifier.padding(horizontal = 6.dp),
                fontFamily = CodeFont,
                fontSize = codeSp(11),
                color =
                    when {
                        wrong -> colors.fail
                        member.method -> colors.text
                        else -> colors.muted
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val more = type.members.size - shown.size
        if (more > 0) {
            Text(
                stringResource(R.string.design_more, more),
                Modifier.padding(horizontal = 6.dp),
                fontSize = codeSp(11),
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun linkName(kind: LinkKind): String =
    stringResource(
        when (kind) {
            LinkKind.EXTENDS -> R.string.design_extends
            LinkKind.IMPLEMENTS -> R.string.design_implements
            LinkKind.USES -> R.string.design_uses
        },
    )

@Composable
private fun Lines(
    links: List<DesignLink>,
    paths: List<List<Dot>>,
    breaks: List<DesignBreak>,
) {
    val colors = LocalStyle.current.colors
    Canvas(Modifier) {
        links.zip(paths).forEach { (link, path) ->
            val broken = link.broken(breaks)
            val color = if (broken) colors.fail else colors.muted
            val inherits = link.kind != LinkKind.USES
            val end = Offset(path.last().x.toFloat(), path.last().y.toFloat())
            val head = 6.dp.toPx()
            val line = Path()
            line.moveTo(path.first().x.toFloat(), path.first().y.toFloat())
            path.drop(1).dropLast(1).forEach { line.lineTo(it.x.toFloat(), it.y.toFloat()) }
            // A hollow triangle is not crossed by its own line.
            line.lineTo(end.x, if (inherits) end.y + head * 1.6f else end.y)
            drawLine(line, color, broken, dashed = link.kind == LinkKind.IMPLEMENTS)
            drawHead(end, head, color, inherits, broken)
        }
    }
}

private fun DrawScope.drawLine(
    path: Path,
    color: androidx.compose.ui.graphics.Color,
    broken: Boolean,
    dashed: Boolean,
) = drawPath(
    path,
    color,
    style =
        Stroke(
            (if (broken) 2.5.dp else 1.5.dp).toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())).takeIf { dashed },
        ),
)

private fun DrawScope.drawHead(
    tip: Offset,
    size: Float,
    color: androidx.compose.ui.graphics.Color,
    triangle: Boolean,
    broken: Boolean,
) {
    val head =
        Path().apply {
            moveTo(tip.x - size * 0.8f, tip.y + size * 1.6f)
            lineTo(tip.x, tip.y)
            lineTo(tip.x + size * 0.8f, tip.y + size * 1.6f)
            if (triangle) close()
        }
    drawPath(head, color, style = Stroke((if (broken) 2.5.dp else 1.5.dp).toPx()))
}

@Composable
private fun Cross(text: String) {
    val style = LocalStyle.current
    Text(
        text,
        Modifier
            .background(style.colors.bg, style.cardShape)
            .border(1.dp, style.colors.fail, style.cardShape)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall,
        color = style.colors.fail,
    )
}

/** What the lines and marks of the diagram mean, for those that are in it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagramLegend(
    design: Design,
    modifier: Modifier = Modifier,
    breaks: List<DesignBreak> = emptyList(),
) {
    val colors = LocalStyle.current.colors
    val kinds =
        design.links
            .filterNot { it.broken(breaks) }
            .map { it.kind }
            .distinct()
    val broken = design.links.any { it.broken(breaks) }
    val private = design.types.any { type -> type.members.any { it.private } }
    if (kinds.isEmpty() && !broken && !private) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        kinds.forEach { kind ->
            Sample(linkName(kind), kind == LinkKind.IMPLEMENTS, kind != LinkKind.USES, broken = false)
        }
        if (broken) {
            Sample(stringResource(R.string.design_creates), dashed = false, triangle = false, broken = true)
        }
        if (private) {
            Text(
                "− " + stringResource(R.string.design_private),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun Sample(
    name: String,
    dashed: Boolean,
    triangle: Boolean,
    broken: Boolean,
) {
    val colors = LocalStyle.current.colors
    val color = if (broken) colors.fail else colors.muted
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(24.dp, 8.dp)) {
            val path = Path()
            path.moveTo(0f, size.height / 2)
            path.lineTo(size.width, size.height / 2)
            drawLine(path, color, broken, dashed)
        }
        Text(
            if (triangle) "△ $name" else name,
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
        )
    }
}
