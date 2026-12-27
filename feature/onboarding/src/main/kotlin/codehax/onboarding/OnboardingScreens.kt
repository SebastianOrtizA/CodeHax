package codehax.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import codehax.design.BottomPanel
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.scanlines

/** The languages the game ships with, as [code] and each in its own words. */
private enum class GameLanguage(
    val code: String,
    @StringRes val title: Int,
    @StringRes val invitation: Int,
) {
    ENGLISH("en", R.string.onboarding_english, R.string.onboarding_english_invitation),
    SPANISH("es", R.string.onboarding_spanish, R.string.onboarding_spanish_invitation),
}

/** @param selected "en" or "es" */
@Composable
fun LanguageScreen(
    selected: String,
    onSelect: (String) -> Unit,
    onContinue: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    Page(footer = { PrimaryButton(stringResource(R.string.onboarding_continue), onContinue) }) {
        Text(
            stringResource(R.string.onboarding_logo),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 36.sp, lineHeight = 44.sp),
            color = colors.accent,
        )
        Heading(stringResource(R.string.onboarding_pick_language))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GameLanguage.entries.forEach {
                val on = it.code == selected
                Choice(
                    stringResource(it.title),
                    stringResource(it.invitation),
                    mark = if (on) "✔" else "",
                    strong = on,
                    modifier = Modifier.selectable(on, role = Role.RadioButton) { onSelect(it.code) },
                )
            }
        }
        Body(stringResource(R.string.onboarding_change_later))
    }
}

@Composable
fun ExperienceScreen(
    onNew: () -> Unit,
    onKnows: () -> Unit,
) {
    Page {
        Heading(stringResource(R.string.onboarding_before))
        Choice(
            stringResource(R.string.onboarding_new),
            stringResource(R.string.onboarding_new_detail),
            mark = "›",
            modifier = Modifier.selectable(false, role = Role.Button, onClick = onNew),
        )
        Choice(
            stringResource(R.string.onboarding_knows),
            stringResource(R.string.onboarding_knows_detail),
            mark = "›",
            modifier = Modifier.selectable(false, role = Role.Button, onClick = onKnows),
        )
    }
}

@Composable
fun TestIntroScreen(
    onStart: () -> Unit,
    onNotNow: () -> Unit,
) {
    Page(
        footer = {
            PrimaryButton(stringResource(R.string.onboarding_test_start), onStart)
            SecondaryButton(stringResource(R.string.onboarding_test_not_now), onNotNow)
        },
    ) {
        Heading(stringResource(R.string.onboarding_test))
        Body(stringResource(R.string.onboarding_test_detail))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                R.string.onboarding_test_tries,
                R.string.onboarding_test_pass,
                R.string.onboarding_test_free,
            ).forEach {
                Text("› " + stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun TestPassedScreen(onDone: () -> Unit) {
    Page(footer = { PrimaryButton(stringResource(R.string.onboarding_to_map), onDone) }) {
        Text("✔", style = MaterialTheme.typography.displayMedium, color = LocalStyle.current.colors.pass)
        Heading(stringResource(R.string.onboarding_passed))
        Body(stringResource(R.string.onboarding_passed_detail))
    }
}

@Composable
fun TestStoppedScreen(
    onTutorial: () -> Unit,
    onDone: () -> Unit,
) {
    Page(
        footer = {
            PrimaryButton(stringResource(R.string.onboarding_show_tutorial), onTutorial)
            SecondaryButton(stringResource(R.string.onboarding_to_map), onDone)
        },
    ) {
        Heading(stringResource(R.string.onboarding_stopped))
        Body(stringResource(R.string.onboarding_stopped_detail))
    }
}

/** Over a task of the test, to make sure that leaving it is meant. */
@Composable
fun StopTestPanel(
    onKeep: () -> Unit,
    onStop: () -> Unit,
) {
    // It sits outside the screen's surface, which is where the text colour usually comes from.
    CompositionLocalProvider(LocalContentColor provides LocalStyle.current.colors.text) {
        BottomPanel(stringResource(R.string.onboarding_stop_title), onKeep) {
            Text(stringResource(R.string.onboarding_stop_detail), style = MaterialTheme.typography.bodyMedium)
            PrimaryButton(stringResource(R.string.onboarding_keep_going), onKeep)
            Box(Modifier.navigationBarsPadding()) {
                SecondaryButton(stringResource(R.string.onboarding_stop), onStop)
            }
        }
    }
}

/** A screen with something to say in the middle and, under it, what to do about it. */
@Composable
private fun Page(
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalStyle.current
    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        Column(Modifier.safeDrawingPadding()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .fillMaxWidth()
                        .heightIn(min = maxHeight)
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content,
                )
            }
            if (footer != null) {
                HorizontalDivider(color = style.colors.line)
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = footer,
                )
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        if (LocalStyle.current.id == ThemeId.TERMINAL) "> $text" else text,
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
}

@Composable
private fun Choice(
    title: String,
    detail: String,
    mark: String,
    modifier: Modifier,
    strong: Boolean = false,
) {
    val style = LocalStyle.current
    Surface(
        color = style.colors.surface,
        shape = style.cardShape,
        border = BorderStroke(if (strong) 2.dp else 1.dp, if (strong) style.colors.accent else style.colors.line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier.fillMaxWidth().defaultMinSize(minHeight = 68.dp).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = style.colors.muted)
            }
            Box(Modifier.padding(start = 12.dp)) {
                Text(mark, style = MaterialTheme.typography.titleLarge, color = style.colors.accent)
            }
        }
    }
}

@Composable
internal fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    Button(
        onClick,
        shape = style.buttonShape,
        colors =
            ButtonDefaults.buttonColors(containerColor = style.colors.accent, contentColor = style.colors.onAccent),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
    ) { Text(text, textAlign = TextAlign.Center) }
}

@Composable
private fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.text),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
    ) { Text(text, textAlign = TextAlign.Center) }
}
