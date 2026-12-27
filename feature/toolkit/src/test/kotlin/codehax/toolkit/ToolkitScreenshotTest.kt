package codehax.toolkit

import androidx.compose.ui.text.input.TextFieldValue
import codehax.analysis.ToolCheck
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

private const val CLAMP = "func clamp(n, low, high)\n  return max(low, min(n, high))\nend"

private const val STACK =
    "class Stack\n  private items = []\n  func add(x)\n    push(self.items, x)\n  end\nend"

private val TOO_BIG = "func sort_all(a, b, c, d, e)\n" + "  print(a)\n".repeat(13) + "end"

private const val BROKEN = "func clamp(n, low, high)\n  if n < low then\n    return low\n  return n\nend"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class ToolkitScreenshotTest {
    private val cards =
        listOf(
            ToolCard("Stack", STACK, ToolCheck.check(STACK), 0),
            ToolCard("clamp", CLAMP, ToolCheck.check(CLAMP), 3),
        )

    private fun draft(
        saved: String?,
        code: String,
        checked: Boolean = true,
    ) = ToolDraft(saved, TextFieldValue(code), if (checked) ToolCheck.check(code) else null)

    private fun editing(draft: ToolDraft) = ToolkitUiState(tools = cards, draft = draft)

    @Test fun list() = capture("toolkit_list", ToolkitUiState(tools = cards, fresh = "clamp"))

    @Test fun empty() = capture("toolkit_empty", ToolkitUiState(tools = emptyList()))

    @Test fun locked() =
        capture(
            "toolkit_locked_relay_es",
            ToolkitUiState(emptyList(), locked = true),
            ThemeId.RELAY,
            true,
        )

    @Test fun loading() = capture("toolkit_loading", ToolkitUiState())

    @Test fun failed() = capture("toolkit_failed", ToolkitUiState(failed = true))

    @Test fun new() = capture("toolkit_new", editing(draft(null, "", checked = false)))

    @Test fun ready() = capture("toolkit_ready_studio", editing(draft("clamp", CLAMP)), ThemeId.STUDIO)

    @Test fun refused() = capture("toolkit_refused", editing(draft(null, TOO_BIG)))

    @Test fun syntax() = capture("toolkit_syntax_es", editing(draft("clamp", BROKEN)), spanish = true)

    @Test fun saved() = capture("toolkit_saved", editing(draft("clamp", CLAMP).copy(justSaved = "clamp")))

    @Test fun delete() = capture("toolkit_delete", editing(draft("clamp", CLAMP).copy(askingDelete = true)))

    @Test fun listLarge() =
        capture(
            "toolkit_list_large_es",
            ToolkitUiState(tools = cards),
            spanish = true,
            fontScale = 2f,
        )

    @Test fun refusedLarge() =
        capture("toolkit_refused_large_es", editing(draft(null, TOO_BIG)), spanish = true, fontScale = 2f)

    private fun capture(
        name: String,
        state: ToolkitUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                ToolkitScreen(state, {}, theme, {}, {})
            }
        }
    }
}
