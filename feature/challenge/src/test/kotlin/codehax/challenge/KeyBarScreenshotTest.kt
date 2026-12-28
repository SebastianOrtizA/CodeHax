package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.design.AppSettings
import codehax.design.CodeHaxTheme
import codehax.design.CodeSize
import codehax.design.CodeTemplates
import codehax.design.LocalAppSettings
import codehax.design.LocalCodeTemplates
import codehax.design.SettingsPanel
import codehax.design.ThemeId
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The key bar, the blanks and the word list. A narrow phone, where keys have the least room. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
class KeyBarScreenshotTest {
    private val start = "func sum_to(n)\n  \nend"
    private val blanks = "func sum_to(n)\n  if ▢ then\n    ▢\n  end\nend"
    private val inside = "func sum_to(n)\n  if n > 0 then\n    return n\n  end\nend"

    private fun state(
        code: String,
        cursor: String,
    ) = ChallengeUiState(
        challenge = sumTo.challenge,
        code = TextFieldValue(code, TextRange(code.indexOf(cursor) + cursor.length)),
    )

    private val empty get() = state(start, "\n  ")
    private val unfilled
        get() =
            state(blanks, "if ").copy(
                code =
                    TextFieldValue(
                        blanks,
                        TextRange(
                            blanks.indexOf('▢'),
                            blanks.indexOf('▢') + 1,
                        ),
                    ),
                blankLine = 3,
            )

    @Test fun keysStart() = screen("keys_start", empty)

    @Test fun keysBlank() = screen("keys_blank", unfilled)

    @Test fun keysBlankSpanish() = screen("keys_blank_es", unfilled, ThemeId.RELAY, spanish = true)

    @Test fun keysBlankLargeText() = screen("keys_blank_large_text", unfilled, spanish = true, fontScale = 2f)

    @Test fun codexButton() = screen("workspace_codex", empty, codex = true)

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test
    fun codexButtonLandscape() = screen("workspace_codex_landscape", empty, codex = true)

    @Test fun keysInsideIf() = screen("keys_inside_if", state(inside, "return n"), ThemeId.STUDIO)

    @Test fun keysWithoutTemplates() = screen("keys_no_templates", empty, templates = false)

    /** About what is left of a phone once its keyboard is up. */
    @Config(qualifiers = "w360dp-h480dp-xhdpi")
    @Test
    fun keysKeyboardOpen() = screen("keys_keyboard_open", unfilled)

    @Config(qualifiers = "w411dp-h520dp-xhdpi")
    @Test
    fun keysKeyboardOpenTall() = screen("keys_keyboard_open_tall", unfilled)

    @Config(qualifiers = "w411dp-h520dp-xhdpi")
    @Test
    fun keysKeyboardOpenLargeText() = screen("keys_keyboard_open_large_text", unfilled, fontScale = 2f)

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test
    fun keysLandscape() = screen("keys_landscape", empty)

    @Test
    fun wordList() = capture("word_list") { WordList(sumTo.challenge, onPick = {}, onClose = {}) }

    @Test
    fun wordListSpanishLargeText() =
        capture("word_list_large_text_es", spanish = true, fontScale = 2f) {
            WordList(sumTo.challenge, onPick = {}, onClose = {})
        }

    @Test
    fun settings() = capture("settings_sheet") { SettingsPanel(ThemeId.TERMINAL) {} }

    @Test
    fun settingsSpanishLargeText() =
        capture("settings_sheet_large_text_es", ThemeId.RELAY, spanish = true, fontScale = 2f) {
            SettingsPanel(ThemeId.RELAY) {}
        }

    @Test
    fun settingsStudio() = capture("settings_sheet_studio", ThemeId.STUDIO) { SettingsPanel(ThemeId.STUDIO) {} }

    @Test
    fun settingsSilencedPhone() =
        capture("settings_sheet_silent_es", spanish = true) {
            CompositionLocalProvider(LocalAppSettings provides AppSettings(silenced = { true })) {
                SettingsPanel(ThemeId.TERMINAL) {}
            }
        }

    @Test
    fun codeExtraLarge() = screen("code_extra_large", unfilled, codeSize = CodeSize.EXTRA_LARGE)

    private fun screen(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
        templates: Boolean = true,
        codeSize: CodeSize = CodeSize.NORMAL,
        codex: Boolean = false,
    ) = capture(name, theme, spanish, fontScale) {
        CompositionLocalProvider(
            LocalCodeTemplates provides CodeTemplates(templates),
            LocalAppSettings provides AppSettings(codeSize),
        ) {
            ChallengeWorkspaceScreen(
                state,
                onEvent = {},
                theme,
                onThemeChange = {},
                onBack = {},
                onCodex = {}.takeIf { codex },
            )
        }
    }

    private fun capture(
        name: String,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        // A small tolerance absorbs anti-aliasing differences between the recording machine and CI.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) { Surface { content() } }
        }
    }
}
