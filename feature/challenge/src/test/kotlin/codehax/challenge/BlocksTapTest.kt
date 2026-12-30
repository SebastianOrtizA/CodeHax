package codehax.challenge

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import codehax.design.AppSettings
import codehax.design.CodeHaxTheme
import codehax.design.LocalAppSettings
import codehax.design.ThemeId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real screen over the real view model: what taps do to the program. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h914dp-xhdpi")
class BlocksTapTest {
    @get:Rule val compose = createComposeRule()

    private val model = ChallengeViewModel(overload.challenge, overload.starter)
    private var blocks by mutableStateOf(false)

    private val code get() = model.state.value.code.text

    private fun show() {
        model.onEvent(ChallengeEvent.TabSelected(Tab.CODE))
        compose.setContent {
            val state by model.state.collectAsStateWithLifecycle()
            CodeHaxTheme(ThemeId.TERMINAL, systemDark = false, reducedMotion = true) {
                CompositionLocalProvider(
                    LocalAppSettings provides AppSettings(blocks = blocks, setBlocks = { blocks = it }),
                ) {
                    ChallengeWorkspaceScreen(state, model::onEvent, ThemeId.TERMINAL, onThemeChange = {}, onBack = {})
                }
            }
        }
    }

    @Test
    fun theGapBeingFilledIsInSight() {
        model.onEvent(
            ChallengeEvent.CodeChanged(
                TextFieldValue(
                    "func safe_charge(n, limit)\n" + "  print(n)\n".repeat(30) + "  return ▢\nend",
                ),
            ),
        )
        show()
        tap("Blocks")
        tap("Run")
        compose.waitForIdle()
        tap("Jump to line")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("empty gap").assertIsDisplayed()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun press(description: String) = compose.onNodeWithContentDescription(description).performClick()

    @Test
    fun aProgramIsBuiltFilledAndTakenApart() {
        show()
        val starter = code
        tap("Blocks")
        compose.waitForIdle()
        assertEquals("Looking at it as blocks changes nothing", starter, code)

        press("Add let")
        // Inside the function, above what was there.
        assertEquals("  let ▢ = ▢", code.lines()[2])
        compose
            .onAllNodesWithContentDescription("empty gap")
            .onFirst()
            .performScrollTo()
            .performClick()
        compose.onNode(hasSetTextAction()).performTextInput("total")
        tap("Next gap ▸")
        press("Erase the last piece")
        compose.onAllNodesWithText("0").onLast().performClick()
        tap("Done")
        assertEquals("  let total = 0", code.lines()[2])

        press("Add if")
        press("Add break")
        assertEquals("  if ▢ then\n    break\n  end", code.lines().subList(3, 6).joinToString("\n"))

        compose.onAllNodesWithText("break").onFirst().performClick()
        press("Delete")
        assertEquals("  if ▢ then\n  end", code.lines().subList(3, 5).joinToString("\n"))

        tap("Text")
        compose.waitForIdle()
        model.onEvent(ChallengeEvent.Undo)
        assertEquals("    break", code.lines()[4])
    }

    @Test
    fun aRunWithABlankOpensTheGap() {
        show()
        tap("Blocks")
        compose.waitForIdle()
        press("Add return")
        tap("Run")
        compose.waitForIdle()
        tap("Jump to line")
        compose.onNodeWithText("Fill the gap").assertExists()
    }
}
