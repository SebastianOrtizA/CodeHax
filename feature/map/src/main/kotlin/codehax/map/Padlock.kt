package codehax.map

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform

/** How far [value] has got from [from] to [to], between 0 and 1. */
internal fun part(
    value: Float,
    from: Float,
    to: Float,
): Float = ((value - from) / (to - from)).coerceIn(0f, 1f)

private const val SWING_DEGREES = 40f
private const val LIFT = 4f

/**
 * A padlock on a 24 by 24 grid, which by default fills the drawing area.
 *
 * @param fill the colour behind it, which hides the end of the shackle inside the body
 * @param open 0 closed, 1 with the shackle lifted and swung aside
 */
internal fun DrawScope.padlock(
    color: Color,
    fill: Color,
    open: Float = 0f,
    unit: Float = size.minDimension / 24,
    stroke: Float = 2f,
) {
    scale(unit, Offset.Zero) {
        val line = Stroke(stroke, cap = StrokeCap.Round)
        val shackle =
            Path().apply {
                moveTo(8f, 11f)
                lineTo(8f, 8f)
                arcTo(Rect(8f, 4f, 16f, 12f), 180f, 180f, false)
                lineTo(16f, 15f)
            }
        withTransform({
            translate(0f, -LIFT * part(open, 0f, 0.5f))
            rotate(SWING_DEGREES * part(open, 0.5f, 1f), Offset(16f, 11f))
        }) { drawPath(shackle, color, style = line) }
        drawRoundRect(fill, Offset(5f, 11f), Size(14f, 9f), CornerRadius(1.5f))
        drawRoundRect(color, Offset(5f, 11f), Size(14f, 9f), CornerRadius(1.5f), style = line)
    }
}
