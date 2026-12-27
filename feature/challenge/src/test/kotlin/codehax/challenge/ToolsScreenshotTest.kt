package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.ChallengeLoader
import codehax.data.SavedTool
import codehax.design.CodeHaxTheme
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

private val CLAMP =
    SavedTool("clamp", "func clamp(n, low, high)\n  return max(low, min(n, high))\nend", changedAt = 1)

private val BIGGEST = SavedTool("biggest", "func biggest(xs)\n  return sort(xs)[0]\nend", changedAt = 3)

private const val CODE = "import clamp\n\nfunc sum_to(n)\n  return clamp(n, 0, 100)\nend"

/** The key, the size and the sheet of the player's tools on a challenge. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class ToolsScreenshotTest {
    private fun offers(openedAt: Long) = listOf(BIGGEST, CLAMP).map { offer(it, sumTo.challenge, openedAt) }

    private fun state(openedAt: Long = 2) =
        ChallengeUiState(sumTo.challenge, TextFieldValue(CODE), tools = offers(openedAt), toolkit = true)

    private val banned =
        offer(BIGGEST, sumTo.challenge.copy(bannedBuiltins = listOf("sort")), openedAt = 2)

    @Test fun workspace() = workspace("tools_workspace", state())

    @Test fun workspaceSpanishLarge() = workspace("tools_workspace_large_es", state(), spanish = true, fontScale = 2f)

    @Test fun sizeOverThePar() {
        val boost = ChallengeLoader.load(File("../../content/challenges/act2_objects/boost_signals")).challenge
        val offers = listOf(offer(CLAMP, boost, openedAt = 0))
        val code = TextFieldValue("import clamp\n\nlet x = clamp(1, 2, 3)")
        val sized = ChallengeUiState(boost, code, tools = offers, toolkit = true)
        workspace(
            "tools_size",
            ChallengeUiState(
                boost,
                TextFieldValue("import clamp\n\nlet x = clamp(1, 2, 3)"),
                tools = offers,
                toolkit = true,
            ),
        )
    }

    @Test fun sheet() = sheet("tools_sheet", offers(2))

    @Test fun sheetBanned() = sheet("tools_sheet_banned_studio", listOf(banned), ThemeId.STUDIO)

    @Test fun sheetEmpty() = sheet("tools_sheet_empty_relay_es", emptyList(), ThemeId.RELAY, spanish = true)

    private fun workspace(
        name: String,
        state: ChallengeUiState,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, ThemeId.TERMINAL, spanish, fontScale) {
        ChallengeWorkspaceScreen(state, onEvent = {}, ThemeId.TERMINAL, onThemeChange = {}, onBack = {})
    }

    private fun sheet(
        name: String,
        offers: List<ToolOffer>,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
    ) = capture(name, theme, spanish, 1f) {
        ToolSheet(offers, canSave = true, onPick = {}, onSave = {}, onClose = {})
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
