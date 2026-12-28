package codehax.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.analysis.Design
import codehax.analysis.DesignBreak
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.codeSp
import codehax.lang.ErrorCode
import codehax.lang.HaxError
import codehax.lang.Program
import codehax.lang.Span

/**
 * A program as far as it can be drawn.
 *
 * @property unfinished why the code could not be read to the end, if it could not
 * @property old the design is the one from before the code stopped reading
 */
data class ReadDesign(
    val design: Design,
    val program: Program,
    val unfinished: HaxError? = null,
    val old: Boolean = false,
)

/** Keeps the last design that could be read, so that half-typed code does not wipe the picture. */
class DesignMemory {
    private var last: ReadDesign? = null

    /** @param errors what compiling [program] found */
    fun read(
        program: Program,
        errors: List<HaxError>,
    ): ReadDesign {
        // Everything up to here is about reading the text; what comes after does not change its shape.
        val unfinished = errors.firstOrNull { it.code <= ErrorCode.E_IMPORT_NOT_TOP_LEVEL }
        if (unfinished == null) return ReadDesign(Design.of(program), program).also { last = it }
        val before = last
        return before?.copy(unfinished = unfinished, old = true)
            ?: ReadDesign(Design.of(program), program, unfinished)
    }
}

/** A broken rule, said in words, and the line it is about. */
data class DesignProblem(
    val text: AnnotatedString,
    val span: Span,
)

/**
 * The design of a program, as a diagram or as a list. It does not scroll by itself.
 *
 * @param onShow takes the player to a place in the code
 */
@Composable
fun DesignView(
    read: ReadDesign,
    breaks: List<DesignBreak>,
    problems: List<DesignProblem>,
    onShow: (Span) -> Unit,
    modifier: Modifier = Modifier,
) {
    var list by rememberSaveable { mutableStateOf(false) }
    val style = LocalStyle.current
    val colors = style.colors
    val design = read.design
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(false to R.string.design_diagram, true to R.string.design_list).forEach { (value, name) ->
                val on = list == value
                OutlinedButton(
                    onClick = { list = value },
                    shape = style.buttonShape,
                    border = BorderStroke(1.dp, if (on) colors.accent else colors.line),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = if (on) colors.accent else colors.muted,
                        ),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).semantics { selected = on },
                ) { Text(stringResource(name)) }
            }
        }
        read.unfinished?.let { error ->
            val line = error.span.line
            val text = if (read.old) R.string.design_old else R.string.design_partial
            Note(AnnotatedString(stringResource(text, line)), line, bad = false) { onShow(error.span) }
        }
        problems.forEach { problem ->
            Note(problem.text, problem.span.line, bad = true) { onShow(problem.span) }
        }
        when {
            design.types.isEmpty() && (!list || design.functions.isEmpty()) -> Empty()
            list -> Outline(design, onShow)
            else -> {
                ClassDiagram(design, breaks = breaks, onPick = { onShow(it.span) })
                DiagramLegend(design, breaks = breaks)
            }
        }
    }
}

@Composable
private fun Note(
    text: AnnotatedString,
    line: Int,
    bad: Boolean,
    onGo: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(colors.bg)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (bad) colors.fail else colors.hint))
        Column(Modifier.padding(start = 12.dp, top = 8.dp, end = 8.dp)) {
            if (bad) {
                Text(
                    "✘ " + stringResource(R.string.design_broken),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.fail,
                )
            }
            Text(text, style = MaterialTheme.typography.bodyMedium)
            TextButton(onGo, Modifier.defaultMinSize(minHeight = 48.dp)) {
                Text(stringResource(R.string.design_go_to_line, line), color = colors.accent)
            }
        }
    }
}

@Composable
private fun Empty() {
    val colors = LocalStyle.current.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.design_empty),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.design_empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
    }
}

/** Every type with its members, then the functions outside them. */
@Composable
private fun Outline(
    design: Design,
    onShow: (Span) -> Unit,
) {
    val interfaceName = stringResource(R.string.design_interface)
    val className = stringResource(R.string.design_class)
    val private = stringResource(R.string.design_private)
    Column {
        design.types.forEach { type ->
            Entry(type.name, if (type.isInterface) interfaceName else className, type.span, onShow, strong = true)
            type.members.forEach { member ->
                val name = if (member.method) "${member.name}()" else member.name
                Entry(name, private.takeIf { member.private }, member.span, onShow, inside = true)
            }
        }
        if (design.functions.isNotEmpty()) {
            Text(
                stringResource(R.string.design_functions),
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = LocalStyle.current.colors.muted,
            )
            design.functions.forEach { Entry("${it.name}()", null, it.span, onShow) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Entry(
    name: String,
    detail: String?,
    span: Span,
    onShow: (Span) -> Unit,
    strong: Boolean = false,
    inside: Boolean = false,
) {
    val colors = LocalStyle.current.colors
    val line = stringResource(R.string.design_line, span.line)
    FlowRow(
        Modifier
            .fillMaxWidth()
            .clickable { onShow(span) }
            .heightIn(min = 48.dp)
            .padding(start = if (inside) 24.dp else 0.dp, top = 12.dp, bottom = 4.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                name,
                fontFamily = CodeFont,
                fontSize = codeSp(13),
                fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            )
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
        Text(
            // The file only says something when there is more than one.
            if (span.file.isEmpty()) line else "${span.file} · $line",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
    }
    HorizontalDivider(color = colors.line)
}
