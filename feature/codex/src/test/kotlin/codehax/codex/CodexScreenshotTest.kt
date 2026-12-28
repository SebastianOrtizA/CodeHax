package codehax.codex

import androidx.compose.material3.Surface
import codehax.content.Codex
import codehax.content.Curriculum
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class CodexScreenshotTest {
    private val codex = Codex.parse(File("../../content/codex.json").readText())

    @Test fun words() = capture("codex_words", CodexUiState())

    @Test fun wordOpen() = capture("codex_word_open_es", CodexUiState(open = "word/return"), spanish = true)

    @Test fun locked() = capture("codex_locked", CodexUiState(locked = "interfaces"), at = "variables")

    @Test fun ideas() = capture("codex_idea_open", CodexUiState(CodexSection.IDEAS, open = "idea/DRY"), at = "observer")

    @Test fun lessons() = capture("codex_lessons_relay", CodexUiState(CodexSection.LESSONS), ThemeId.RELAY)

    @Test fun errors() =
        capture(
            "codex_error_open_studio",
            CodexUiState(CodexSection.ERRORS, open = "error/E_UNEXPECTED_CHAR"),
            ThemeId.STUDIO,
        )

    @Test fun search() = capture("codex_search_es", CodexUiState(query = "list"), spanish = true)

    @Test fun nothingFound() = capture("codex_nothing", CodexUiState(query = "quantum"))

    @Test fun overCode() = capture("codex_over_code", CodexUiState(), overCode = true)

    @Test fun largeText() = capture("codex_large_es", CodexUiState(), spanish = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "w420dp-h411dp-xhdpi")
    fun beside() = capture("codex_beside", CodexUiState(), overCode = true)

    private fun capture(
        name: String,
        state: CodexUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
        at: String = "inheritance",
        overCode: Boolean = false,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val main = Curriculum.chapters
        val shelf =
            CodexShelf(
                reached = main.take(main.indexOf(at) + 1).toSet(),
                acts = mapOf(1 to main.subList(0, 10), 2 to main.subList(10, 18)),
                side = listOf("series", "binary"),
            )
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme) {
                Surface { CodexScreen(state, codex, shelf, {}, {}, {}, overCode = overCode) }
            }
        }
    }
}
