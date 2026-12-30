package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.ChallengeLoader
import codehax.design.AppSettings
import codehax.design.CodeHaxTheme
import codehax.design.LocalAppSettings
import codehax.design.ThemeId
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

internal val overload = ChallengeLoader.load(File("../../content/challenges/act1_basics/stop_overload"))

/** Block mode, on a narrow phone where the blocks have the least room. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
class BlocksScreenshotTest {
    private val start = "# Add cells 1 to n\nfunc safe_charge(n, limit)\n  return 0\nend"
    private val built =
        "func safe_charge(n, limit)\n  let total = 0\n  for i from 1 to n do\n    if i % 4 == 0 then\n" +
            "      continue\n    end\n    if ▢ then\n      break\n    end\n    total += i\n  end\n" +
            "  return total\nend"

    private fun state(
        code: String,
        cursor: String,
    ) = ChallengeUiState(
        challenge = overload.challenge,
        code = TextFieldValue(code, TextRange(code.indexOf(cursor) + cursor.length)),
    )

    @Test fun blocksStart() = screen("blocks_start", state(start, "safe_charge(n, limit)"))

    @Test fun blocksBuilt() = screen("blocks_built", state(built, "continue"), ThemeId.RELAY)

    @Test fun blocksBlank() =
        screen("blocks_blank_es", state(built, "if ▢").copy(blankLine = 7), ThemeId.STUDIO, spanish = true)

    @Test fun blocksLargeText() = screen("blocks_large_text", state(built, "continue"), spanish = true, fontScale = 2f)

    @Test fun blocksRefused() = screen("blocks_refused", state("func safe_charge(n, limit)\n  return 0", "return 0"))

    @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    @Test
    fun blocksLandscape() = screen("blocks_landscape", state(built, "continue"))

    private fun screen(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, theme, spanish, fontScale) {
        CompositionLocalProvider(LocalAppSettings provides AppSettings(blocks = true)) {
            ChallengeWorkspaceScreen(state, onEvent = {}, theme, onThemeChange = {}, onBack = {})
        }
    }

    private fun capture(
        name: String,
        theme: ThemeId,
        spanish: Boolean,
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) { Surface { content() } }
        }
    }
}
