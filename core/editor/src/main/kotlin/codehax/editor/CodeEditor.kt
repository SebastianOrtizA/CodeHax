package codehax.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.design.CodeFont
import codehax.design.CodeHaxColors
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.codeSp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** [code] with its syntax coloured, as the editor shows it. */
fun colorCode(
    code: String,
    colors: CodeHaxColors,
): AnnotatedString =
    buildAnnotatedString {
        append(code)
        highlight(code).forEach {
            val style =
                when (it.kind) {
                    SpanKind.KEYWORD -> SpanStyle(color = colors.keyword)
                    SpanKind.NUMBER -> SpanStyle(color = colors.number)
                    SpanKind.TEXT -> SpanStyle(color = colors.hint)
                    SpanKind.COMMENT -> SpanStyle(color = colors.muted, fontStyle = FontStyle.Italic)
                }
            addStyle(style, it.start, it.end)
        }
        // Blanks stand out even inside a text.
        code.forEachIndexed { i, char ->
            if (char == BLANK) {
                addStyle(SpanStyle(color = colors.hint, background = colors.hint.copy(alpha = 0.25f)), i, i + 1)
            }
        }
    }

private const val FLASH_MS = 1100
private const val FLASH_ALPHA = 0.28f
private const val SELECTED_ALPHA = 0.24f

/**
 * @param errorLine 1-based line to mark with a cross and a wavy underline
 * @param label what a screen reader calls the field
 * @param jump a line to scroll to and light up
 */
@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorLine: Int? = null,
    /** The text can be read and selected, not changed. */
    readOnly: Boolean = false,
    jump: LineJump? = null,
    /** Whole lines, counted from 1, picked out from the rest. */
    selectedLines: IntRange? = null,
    /** Set to have a tap on a line number pick that line. */
    onLineTap: ((Int) -> Unit)? = null,
) {
    val colors = LocalStyle.current.colors
    val textStyle =
        TextStyle(fontFamily = CodeFont, fontSize = codeSp(14), lineHeight = codeSp(24), color = colors.text)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val lines = value.text.count { it == '\n' } + 1
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    val flash = remember { Animatable(0f) }
    val still = LocalReducedMotion.current
    val density = LocalDensity.current
    var gutterLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val tapped by rememberUpdatedState(onLineTap)
    val gutter =
        buildAnnotatedString {
            for (line in 1..lines) {
                if (line > 1) append('\n')
                if (selectedLines != null && line in selectedLines) {
                    pushStyle(SpanStyle(color = colors.accent, fontWeight = FontWeight.Bold))
                    append(if (line == errorLine) "✘" else line.toString())
                    pop()
                } else if (line == errorLine) {
                    pushStyle(SpanStyle(color = colors.fail))
                    append("✘")
                    pop()
                } else {
                    append(line.toString())
                }
            }
        }

    BoxWithConstraints(modifier.background(colors.editor)) {
        val height = maxHeight
        val width = maxWidth
        LaunchedEffect(jump) {
            val to = jump ?: return@LaunchedEffect
            val text = snapshotFlow { layout }.filterNotNull().first()
            val line = (to.line - 1).coerceIn(0, text.lineCount - 1)
            val cursor = value.selection.min.coerceIn(0, text.layoutInput.text.length)
            val y = with(density) { text.getLineTop(line) - (height / 3).toPx() }.toInt().coerceAtLeast(0)
            val x = with(density) { text.getHorizontalPosition(cursor, true) - (width / 2).toPx() }
            flash.snapTo(1f)
            if (still) {
                vertical.scrollTo(y)
                horizontal.scrollTo(x.toInt().coerceAtLeast(0))
                delay(FLASH_MS.toLong())
                flash.snapTo(0f)
            } else {
                vertical.animateScrollTo(y)
                horizontal.animateScrollTo(x.toInt().coerceAtLeast(0))
                delay(FLASH_MS / 2L)
                flash.animateTo(0f, tween(FLASH_MS / 2))
            }
        }
        Row(Modifier.fillMaxSize().verticalScroll(vertical)) {
            Text(
                gutter,
                style = textStyle.copy(color = colors.muted, textAlign = TextAlign.End),
                // Read aloud, the numbers would only be in the way; an error says its line in words.
                modifier =
                    Modifier
                        .widthIn(min = 40.dp)
                        .padding(start = 8.dp, top = 10.dp, end = 4.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { at ->
                                gutterLayout?.let { tapped?.invoke(it.getLineForVerticalPosition(at.y) + 1) }
                            }
                        }.clearAndSetSemantics {},
                onTextLayout = { gutterLayout = it },
            )
            // The scroll is around the field, not on it, or a screen reader takes the field for a list.
            // Inside it the field has no width limit, so lines do not wrap.
            Box(Modifier.weight(1f).horizontalScroll(horizontal)) {
                BasicTextField(
                    value = value,
                    readOnly = readOnly,
                    onValueChange = onValueChange,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(colors.accent),
                    visualTransformation = { TransformedText(colorCode(it.text, colors), OffsetMapping.Identity) },
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            // The password keyboard is the reliable way to stop capitals and corrections. Nothing is masked.
                            keyboardType = KeyboardType.Password,
                        ),
                    onTextLayout = { layout = it },
                    modifier =
                        Modifier
                            .widthIn(min = width - 40.dp)
                            .heightIn(min = height)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .semantics { contentDescription = label }
                            .drawBehind {
                                val text = layout ?: return@drawBehind

                                fun light(
                                    line: Int,
                                    alpha: Float,
                                ) {
                                    if (line - 1 !in 0 until text.lineCount) return
                                    val top = text.getLineTop(line - 1)
                                    drawRect(
                                        colors.accent.copy(alpha = alpha),
                                        Offset(0f, top),
                                        Size(size.width, text.getLineBottom(line - 1) - top),
                                    )
                                }
                                selectedLines?.forEach { light(it, SELECTED_ALPHA) }
                                if (jump != null && flash.value > 0f) {
                                    (jump.also + jump.line).forEach { light(it, FLASH_ALPHA * flash.value) }
                                }
                                val line = (errorLine ?: return@drawBehind) - 1
                                if (line !in 0 until text.lineCount) return@drawBehind
                                val y = text.getLineBottom(line) - 2.dp.toPx()
                                val wave = 3.dp.toPx()
                                val path = Path().apply { moveTo(text.getLineLeft(line), y) }
                                var x = text.getLineLeft(line)
                                var up = true
                                while (x < text.getLineRight(line)) {
                                    x += wave
                                    path.lineTo(x, if (up) y - wave / 2 else y + wave / 2)
                                    up = !up
                                }
                                drawPath(path, colors.fail, style = Stroke(1.5.dp.toPx()))
                            },
                )
            }
        }
    }
}
