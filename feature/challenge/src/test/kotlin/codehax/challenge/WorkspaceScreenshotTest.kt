package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.ui.text.input.TextFieldValue
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.judge.IoJudge
import codehax.lang.SourceFile
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Golden images in src/test/screenshots. Re-record on purpose with `recordRoborazziDebug`, check with `verifyRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class WorkspaceScreenshotTest {
    private val solution = sumTo.reference.single().source
    private val starter = sumTo.starter.single().source

    private fun state(
        code: String,
        tab: Tab = Tab.CODE,
        run: Boolean = false,
    ) = ChallengeUiState(
        challenge = sumTo.challenge,
        code = TextFieldValue(code),
        tab = tab,
        verdict = if (run) IoJudge(sumTo.challenge).run(listOf(SourceFile("main.hax", code))) else null,
    )

    private val passed get() = state(solution, Tab.TESTS, run = true)
    private val failed get() = state(starter, Tab.TESTS, run = true)
    private val error get() = state("func sum_to(n)\n  return 0\n", run = true)

    @Test fun terminalIdle() = capture("terminal_idle", state(starter))

    @Test fun terminalRunning() = capture("terminal_running", state(starter).copy(running = true))

    @Test fun terminalPassed() = capture("terminal_passed", passed)

    @Test fun terminalFailed() = capture("terminal_failed", failed)

    @Test fun terminalError() = capture("terminal_error", error)

    @Test fun terminalProblemSpanish() = capture("terminal_problem_es", state(starter, Tab.PROBLEM), spanish = true)

    @Test fun terminalErrorSpanish() = capture("terminal_error_es", error, spanish = true)

    @Test fun terminalLargeText() = capture("terminal_large_text", failed, fontScale = 2f)

    @Test fun terminalLargeTextSpanish() =
        capture(
            "terminal_large_text_es",
            state(starter),
            spanish = true,
            fontScale = 2f,
        )

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun terminalLandscapeError() = capture("terminal_landscape_error", error)

    @Test fun relayProblem() = capture("relay_problem", state(starter, Tab.PROBLEM), ThemeId.RELAY)

    @Test fun relayPassed() = capture("relay_passed", passed, ThemeId.RELAY)

    @Test fun studioCode() = capture("studio_code", state(solution), ThemeId.STUDIO)

    @Test fun studioDarkFailed() = capture("studio_dark_failed", failed, ThemeId.STUDIO, dark = true)

    private fun capture(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        dark: Boolean = false,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        // A small tolerance absorbs anti-aliasing differences between the recording machine and CI.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = dark, reducedMotion = true) {
                Surface { ChallengeWorkspaceScreen(state, onEvent = {}, theme, onThemeChange = {}, onBack = {}) }
            }
        }
    }
}
