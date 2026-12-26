@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package codehax.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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

@Composable
fun ThemeSheet(
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = LocalStyle.current.colors.surface) {
        val templates = LocalCodeTemplates.current
        ThemePicker(theme, templates) {
            onThemeChange(it)
            onClose()
        }
    }
}

@Composable
fun ThemePicker(
    selected: ThemeId,
    templates: CodeTemplates,
    onSelect: (ThemeId) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
            .selectableGroup(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .padding(bottom = 8.dp)
                .toggleable(value = templates.on, role = Role.Switch, onValueChange = templates.set),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.code_templates), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.code_templates_detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalStyle.current.colors.muted,
                )
            }
            Switch(checked = templates.on, onCheckedChange = null)
        }
        Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
        ThemeId.entries.forEach {
            val name =
                when (it) {
                    ThemeId.TERMINAL -> R.string.theme_terminal
                    ThemeId.RELAY -> R.string.theme_relay
                    ThemeId.STUDIO -> R.string.theme_studio
                }
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .selectable(selected = it == selected, role = Role.RadioButton) { onSelect(it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = it == selected, onClick = null)
                Text(stringResource(name), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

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
