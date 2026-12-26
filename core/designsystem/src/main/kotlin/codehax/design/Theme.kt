@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package codehax.design

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The looks the player can choose from. The first one is the default. */
enum class ThemeId { TERMINAL, RELAY, STUDIO }

/** Everything a theme may change. Layout and wording are the same in all of them. */
data class CodeHaxStyle(
    val id: ThemeId,
    val colors: CodeHaxColors,
    val dark: Boolean,
    val cardShape: Shape,
    val buttonShape: Shape,
    val heading: FontFamily,
    val body: FontFamily,
)

private fun variable(resource: Int) =
    FontFamily(
        listOf(FontWeight.Normal, FontWeight.SemiBold, FontWeight.Bold).map {
            Font(resource, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )

val CodeFont = variable(R.font.jetbrains_mono)
private val SpaceGrotesk = variable(R.font.space_grotesk)
private val Inter = variable(R.font.inter)

fun codeHaxStyle(
    theme: ThemeId,
    systemDark: Boolean,
): CodeHaxStyle =
    when (theme) {
        ThemeId.TERMINAL ->
            CodeHaxStyle(
                theme,
                ColorTokens.terminal,
                true,
                RoundedCornerShape(RadiusTokens.terminalCard),
                RoundedCornerShape(RadiusTokens.terminalButton),
                CodeFont,
                CodeFont,
            )
        ThemeId.RELAY ->
            CodeHaxStyle(
                theme,
                ColorTokens.relay,
                true,
                RoundedCornerShape(RadiusTokens.relayCard),
                RoundedCornerShape(RadiusTokens.relayButton),
                SpaceGrotesk,
                Inter,
            )
        ThemeId.STUDIO ->
            CodeHaxStyle(
                theme,
                if (systemDark) ColorTokens.studioDark else ColorTokens.studioLight,
                systemDark,
                RoundedCornerShape(RadiusTokens.studioCard),
                RoundedCornerShape(RadiusTokens.studioButton),
                Inter,
                Inter,
            )
    }

val LocalStyle = staticCompositionLocalOf<CodeHaxStyle> { error("wrap the content in CodeHaxTheme") }

/** True when the player turned animations off: nothing may move. */
val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun rememberSystemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

@Composable
fun CodeHaxTheme(
    theme: ThemeId = ThemeId.TERMINAL,
    systemDark: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = rememberSystemReducedMotion(),
    content: @Composable () -> Unit,
) {
    val style = codeHaxStyle(theme, systemDark)
    val colors = style.colors
    val base = if (style.dark) darkColorScheme() else lightColorScheme()
    val scheme =
        base.copy(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.bg,
            onSurface = colors.text,
            onSurfaceVariant = colors.muted,
            surfaceContainer = colors.surface,
            surfaceContainerLow = colors.surface,
            surfaceContainerHigh = colors.surface,
            outline = colors.line,
            outlineVariant = colors.line,
            error = colors.fail,
        )
    val defaults = Typography()
    val typography =
        Typography(
            titleLarge = defaults.titleLarge.copy(fontFamily = style.heading, fontWeight = FontWeight.Bold),
            titleMedium = defaults.titleMedium.copy(fontFamily = style.heading, fontWeight = FontWeight.SemiBold),
            titleSmall = defaults.titleSmall.copy(fontFamily = style.heading, fontWeight = FontWeight.SemiBold),
            bodyLarge = defaults.bodyLarge.copy(fontFamily = style.body),
            bodyMedium = defaults.bodyMedium.copy(fontFamily = style.body),
            bodySmall = defaults.bodySmall.copy(fontFamily = style.body),
            labelLarge = defaults.labelLarge.copy(fontFamily = style.heading, fontWeight = FontWeight.Bold),
            labelMedium = defaults.labelMedium.copy(fontFamily = style.heading, fontWeight = FontWeight.Bold),
        )
    CompositionLocalProvider(LocalStyle provides style, LocalReducedMotion provides reducedMotion) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

/** The old-screen lines of the terminal theme; does nothing in the others. */
fun Modifier.scanlines(style: CodeHaxStyle): Modifier =
    if (style.id != ThemeId.TERMINAL) {
        this
    } else {
        drawWithContent {
            drawContent()
            val step = 3.dp.toPx()
            var y = step * 2 / 3
            while (y < size.height) {
                drawRect(Color.Black.copy(alpha = 0.18f), Offset(0f, y), Size(size.width, step / 3))
                y += step
            }
        }
    }
