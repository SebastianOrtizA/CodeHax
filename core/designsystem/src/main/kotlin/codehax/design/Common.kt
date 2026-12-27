package codehax.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** "es" or "en", following the phone. */
@Composable
fun language(): String = if (LocalConfiguration.current.locales[0].language == "es") "es" else "en"

@Composable
fun ThemeButton(onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.theme_settings)) }
}

/** Whether keys add whole shapes with blanks, or only words. */
class CodeTemplates(
    val on: Boolean = true,
    val set: (Boolean) -> Unit = {},
)

val LocalCodeTemplates = compositionLocalOf { CodeTemplates() }

/** The drone guide of the Relay theme. */
@Composable
fun SprigDrone(modifier: Modifier = Modifier) {
    val colors = LocalStyle.current.colors
    Canvas(modifier.size(52.dp)) {
        val unit = size.width / 52
        for (x in listOf(1f, 31f)) {
            drawOval(colors.accent.copy(alpha = 0.6f), Offset(x * unit, 10 * unit), Size(20 * unit, 8 * unit))
        }
        drawCircle(colors.line, 14 * unit, Offset(26 * unit, 29 * unit))
        drawCircle(colors.accent, 14 * unit, Offset(26 * unit, 29 * unit), style = Stroke(2 * unit))
        drawCircle(colors.accent, 7 * unit, Offset(26 * unit, 29 * unit))
        drawCircle(colors.onAccent, 2 * unit, Offset(28 * unit, 27 * unit))
        drawLine(colors.accent, Offset(26 * unit, 15 * unit), Offset(26 * unit, 9 * unit), 2 * unit)
        drawCircle(colors.hint, 3 * unit, Offset(26 * unit, 8 * unit))
    }
}
