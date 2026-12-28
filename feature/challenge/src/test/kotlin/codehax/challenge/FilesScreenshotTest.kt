package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.ui.text.input.TextFieldValue
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.judge.Judge
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A challenge of several files, upright, on its side and on a tablet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class FilesScreenshotTest {
    private val files =
        relay.starter.map {
            val locked = it.name == "Shape.hax"
            CodeFile(it.name, TextFieldValue(if (locked) it.source else relayPart(it.name)), locked)
        }

    private fun state(
        file: String = "Circle.hax",
        tab: Tab = Tab.CODE,
    ) = ChallengeUiState(
        relay.challenge,
        files.single { it.name == file }.code,
        tab = tab,
        files = files,
        file = file,
    )

    private val broken: ChallengeUiState
        get() {
            val state = state("Rect.hax")
            val code =
                state.code.text
                    .trimEnd()
                    .removeSuffix("end")
            val wrong = state.copy(code = TextFieldValue(code))
            return wrong.copy(verdict = Judge.of(relay.challenge).run(wrong.sources))
        }

    private val submitted: ChallengeUiState
        get() {
            val state = state(tab = Tab.TESTS)
            return state.copy(verdict = Judge.of(relay.challenge).submit(state.sources, seed = 1), submitted = true)
        }

    @Test fun code() = capture("files_code", state())

    @Test fun lastFile() = capture("files_last", state("main.hax"))

    @Test fun locked() = capture("files_locked", state("Shape.hax"))

    @Test fun lockedSpanish() = capture("files_locked_es", state("Shape.hax"), ThemeId.STUDIO, spanish = true)

    @Test fun error() = capture("files_error", broken)

    @Test fun errorSpanishLargeText() =
        capture("files_error_large_text_es", broken, ThemeId.RELAY, spanish = true, fontScale = 2f)

    @Test fun list() = captureList("files_list", broken, side = false)

    @Test fun listSpanish() = captureList("files_list_es", state("Shape.hax"), side = false, spanish = true)

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun landscape() = capture("files_landscape", state())

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun landscapeSpanish() = capture("files_landscape_es", state(), spanish = true)

    @Config(qualifiers = "w891dp-h200dp-land-xhdpi")
    @Test
    fun landscapeKeyboard() = capture("files_landscape_keyboard", state())

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun landscapeResults() = capture("files_landscape_results", submitted)

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun landscapeList() = captureList("files_landscape_list", state(), side = true)

    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    @Test
    fun tablet() = capture("files_tablet", state())

    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    @Test
    fun tabletError() = capture("files_tablet_error_es", broken, spanish = true)

    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    @Test
    fun tabletUpright() = capture("files_tablet_upright", submitted)

    private fun capture(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = shoot(name, theme, spanish, fontScale) {
        ChallengeWorkspaceScreen(state, onEvent = {}, theme, onThemeChange = {}, onBack = {})
    }

    private fun captureList(
        name: String,
        state: ChallengeUiState,
        side: Boolean,
        spanish: Boolean = false,
    ) = shoot(name, ThemeId.TERMINAL, spanish, 1f) { FileList(state, side, onPick = {}) {} }

    private fun shoot(
        name: String,
        theme: ThemeId,
        spanish: Boolean,
        fontScale: Float,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                Surface { content() }
            }
        }
    }
}
