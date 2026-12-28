package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.ui.text.input.TextFieldValue
import codehax.data.PROGRAM_MAIN
import codehax.data.ProgramInfo
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.judge.Verdict
import codehax.lang.Hax
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class SandboxScreenshotTest {
    private val files =
        SandboxExample.SHAPES.files(spanish = false).map { CodeFile(it.name, TextFieldValue(it.content)) }
    private val editor =
        ChallengeUiState(
            relay.challenge.copy(rules = emptyList()),
            files.last().code,
            files = files,
            file = PROGRAM_MAIN,
            toolkit = true,
        )
    private val open = SandboxUiState(id = 1, name = "Shape playground with a long name", editor = editor)

    private val broken: SandboxUiState
        get() {
            val code = TextFieldValue(editor.code.text.replace("total += ", "totl += "))
            val wrong = editor.copy(code = code)
            val errors = Hax.compile(wrong.sources).errors
            return open.copy(editor = wrong.copy(verdict = Verdict(emptyList(), compileErrors = errors)))
        }

    private val finished = open.copy(outputShown = true, run = SandboxRun("Area: 13\n", 42, failed = false))

    private val programs =
        SandboxUiState(
            programs =
                listOf(
                    ProgramInfo(1, "Shape playground", 3, System.currentTimeMillis()),
                    ProgramInfo(2, "Countdown", 1, System.currentTimeMillis() - 6 * 86_400_000L),
                ),
        )

    @Test fun list() = capture("sandbox_list", programs)

    @Test fun empty() = capture("sandbox_empty_es", SandboxUiState(programs = emptyList()), spanish = true)

    @Test fun listLargeText() =
        capture(
            "sandbox_list_large_es",
            programs,
            ThemeId.RELAY,
            spanish = true,
            fontScale = 2f,
        )

    @Test fun code() = capture("sandbox_code", open)

    @Test fun codeLargeText() = capture("sandbox_code_large_es", open, ThemeId.STUDIO, spanish = true, fontScale = 2f)

    @Test fun error() = capture("sandbox_error", broken)

    @Test fun output() = capture("sandbox_output", finished)

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun landscape() = capture("sandbox_landscape", finished)

    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    @Test
    fun tablet() = capture("sandbox_tablet", finished)

    private fun capture(
        name: String,
        state: SandboxUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                Surface { SandboxScreen(state, {}, theme, {}) }
            }
        }
    }
}
