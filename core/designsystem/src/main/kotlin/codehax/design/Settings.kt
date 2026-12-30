@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package codehax.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How big code is written, as the size of the editor's letters in sp. */
enum class CodeSize(
    val editor: Int,
) {
    SMALL(12),
    NORMAL(14),
    LARGE(17),
    EXTRA_LARGE(20),
}

/** What the player can change from any screen, besides the theme and the code templates. */
class AppSettings(
    val codeSize: CodeSize = CodeSize.NORMAL,
    val setCodeSize: (CodeSize) -> Unit = {},
    /** Takes "en" or "es". */
    val setLanguage: (String) -> Unit = {},
    val sound: Boolean = true,
    val setSound: (Boolean) -> Unit = {},
    val vibration: Boolean = true,
    val setVibration: (Boolean) -> Unit = {},
    /** The phone is on silent, so no sound will be heard. */
    val silenced: () -> Boolean = { false },
    /** Write Act I programs with blocks. */
    val blocks: Boolean = false,
    val setBlocks: (Boolean) -> Unit = {},
)

val LocalAppSettings = compositionLocalOf { AppSettings() }

/** The size for code that is [normal] sp when the player has not asked for another. */
@Composable
fun codeSp(normal: Int): TextUnit =
    (
        normal * LocalAppSettings.current.codeSize.editor /
            CodeSize.NORMAL.editor.toFloat()
    ).sp

@Composable
fun SettingsSheet(
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalStyle.current.colors.surface,
    ) {
        SettingsPanel(theme, onThemeChange)
    }
}

@Composable
fun SettingsPanel(
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val title = stringResource(R.string.theme_settings)
        Text(
            if (LocalStyle.current.id == ThemeId.TERMINAL) "> $title" else title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Language()
        Themes(theme, onThemeChange)
        Size()
        Templates()
        Sound()
        Vibration()
    }
}

@Composable
private fun Section(text: Int) {
    Text(
        stringResource(text),
        Modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
}

/** Each language is named in its own words. */
@Composable
private fun Language() {
    val style = LocalStyle.current
    val settings = LocalAppSettings.current
    val current = language()
    // With large text the two no longer fit side by side.
    val stacked = LocalDensity.current.fontScale > LARGE_TEXT
    Section(R.string.language)
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (stacked) 1 else 2,
    ) {
        listOf("en" to R.string.language_english, "es" to R.string.language_spanish).forEach { (code, name) ->
            val on = code == current
            OutlinedButton(
                onClick = { if (!on) settings.setLanguage(code) },
                shape = style.buttonShape,
                border = BorderStroke(if (on) 2.dp else 1.dp, if (on) style.colors.accent else style.colors.line),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        containerColor = style.colors.bg,
                        contentColor = if (on) style.colors.accent else style.colors.text,
                    ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .semantics {
                            role = Role.RadioButton
                            selected = on
                        },
            ) {
                if (on) Text("✔ ", Modifier.clearAndSetSemantics {})
                Text(stringResource(name), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Themes(
    selected: ThemeId,
    onSelect: (ThemeId) -> Unit,
) {
    val cue = LocalCues.current
    Section(R.string.theme)
    Column(Modifier.selectableGroup()) {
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
                    .defaultMinSize(minHeight = 48.dp)
                    .selectable(selected = it == selected, role = Role.RadioButton) {
                        onSelect(it)
                        cue(Cue.SAMPLE, it)
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = it == selected, onClick = null)
                Text(stringResource(name), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** A step down, the name of the size, a step up, and code written that way. */
@Composable
private fun Size() {
    val style = LocalStyle.current
    val settings = LocalAppSettings.current
    val size = settings.codeSize
    val name =
        when (size) {
            CodeSize.SMALL -> R.string.code_size_small
            CodeSize.NORMAL -> R.string.code_size_normal
            CodeSize.LARGE -> R.string.code_size_large
            CodeSize.EXTRA_LARGE -> R.string.code_size_extra_large
        }
    Section(R.string.code_size)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Step("A−", R.string.code_smaller, CodeSize.entries.getOrNull(size.ordinal - 1))
        Text(
            stringResource(name),
            Modifier.weight(1f).padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        Step("A+", R.string.code_bigger, CodeSize.entries.getOrNull(size.ordinal + 1))
    }
    Text(
        sample(style.colors),
        Modifier
            .fillMaxWidth()
            .background(style.colors.editor, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape)
            .horizontalScroll(rememberScrollState())
            .padding(10.dp)
            .clearAndSetSemantics {},
        style = TextStyle(fontFamily = CodeFont, fontSize = codeSp(14), lineHeight = codeSp(24)),
        color = style.colors.text,
        softWrap = false,
    )
}

/** @param to the size this button goes to; null when there is none that way */
@Composable
private fun Step(
    text: String,
    label: Int,
    to: CodeSize?,
) {
    val style = LocalStyle.current
    val settings = LocalAppSettings.current
    val spoken = stringResource(label)
    OutlinedButton(
        onClick = { to?.let(settings.setCodeSize) },
        enabled = to != null,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.text),
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier =
            Modifier
                .defaultMinSize(
                    minWidth = 56.dp,
                    minHeight = 48.dp,
                ).semantics { contentDescription = spoken },
    ) { Text(text, Modifier.clearAndSetSemantics {}) }
}

/** A few lines of Hax. The editor's colouring lives above this module, so the keywords are marked by hand. */
private fun sample(colors: CodeHaxColors) =
    buildAnnotatedString {
        val keyword = SpanStyle(color = colors.keyword)

        fun word(text: String) = withStyle(keyword) { append(text) }
        word("for")
        append(" i ")
        word("from")
        append(" 1 ")
        word("to")
        append(" n ")
        word("do")
        append("\n  total = total + i\n")
        word("end")
    }

@Composable
private fun Templates() {
    val templates = LocalCodeTemplates.current
    SwitchRow(R.string.code_templates, R.string.code_templates_detail, templates.on, templates.set)
}

@Composable
private fun Sound() {
    val settings = LocalAppSettings.current
    val cue = rememberCue()
    val silenced = remember { settings.silenced() }
    SwitchRow(
        R.string.sound,
        if (settings.sound && silenced) R.string.sound_silenced else R.string.sound_detail,
        settings.sound,
    ) {
        settings.setSound(it)
        if (it) cue(Cue.SAMPLE)
    }
}

@Composable
private fun Vibration() {
    val settings = LocalAppSettings.current
    val cue = rememberCue()
    SwitchRow(R.string.vibration, R.string.vibration_detail, settings.vibration) {
        settings.setVibration(it)
        if (it) cue(Cue.NUDGE)
    }
}

/** A setting that is on or off, with a line saying what it does. */
@Composable
private fun SwitchRow(
    title: Int,
    detail: Int,
    on: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .defaultMinSize(minHeight = 56.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(detail),
                style = MaterialTheme.typography.bodySmall,
                color = LocalStyle.current.colors.muted,
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

private const val LARGE_TEXT = 1.3f
