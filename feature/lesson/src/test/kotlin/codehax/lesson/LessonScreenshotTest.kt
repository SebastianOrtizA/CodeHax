package codehax.lesson

import androidx.compose.material3.Surface
import androidx.compose.ui.text.input.TextFieldValue
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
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
class LessonScreenshotTest {
    private val loops = lesson("loops")
    private val openClosed = lesson("open_closed")

    /** Card [card] of the loops lesson, with its code as written or as one of its changes left it. */
    private fun at(
        card: Int,
        change: Int? = null,
        run: Boolean = false,
        running: Boolean = false,
    ): LessonUiState {
        val tryIt = loops.cards.getOrNull(card)?.tryIt
        val code = if (change == null) tryIt?.code else tryIt?.changes?.get(change)?.code
        return LessonUiState(
            loops,
            card = card,
            code = TextFieldValue(code.orEmpty()),
            running = running,
            result = if (run) Hax.run(code.orEmpty()) else null,
        )
    }

    @Test fun firstCard() = screen("lesson_first", at(0))

    @Test fun firstCardRelaySpanish() = screen("lesson_first_es", at(0), ThemeId.RELAY, spanish = true)

    @Test fun tryIt() = screen("lesson_try", at(1))

    @Test fun running() = screen("lesson_running", at(1, running = true))

    @Test fun output() = screen("lesson_output", at(1, change = 0, run = true), ThemeId.STUDIO)

    @Test fun errorInCode() = screen("lesson_error", at(2, change = 1, run = true))

    @Test fun tooLong() = screen("lesson_too_long_es", at(3, change = 1, run = true), ThemeId.RELAY, spanish = true)

    @Test fun largeText() = screen("lesson_large_es", at(2, change = 1, run = true), spanish = true, fontScale = 2f)

    @Test fun summary() = screen("lesson_summary", at(loops.cards.size))

    @Test fun summaryLargeSpanish() =
        screen("lesson_summary_large_es", at(loops.cards.size), ThemeId.STUDIO, spanish = true, fontScale = 2f)

    @Test fun before() = screen("lesson_before", LessonUiState(openClosed, card = 1))

    @Test fun after() = screen("lesson_after_es", LessonUiState(openClosed, card = 1, after = true), spanish = true)

    @Test fun design() = screen("lesson_design", LessonUiState(lesson("dependency_inversion"), card = 1))

    @Test fun designAfter() =
        screen(
            "lesson_design_after_es",
            LessonUiState(lesson("dependency_inversion"), card = 1, after = true),
            spanish = true,
        )

    @Test fun loading() = screen("lesson_loading", LessonUiState())

    @Test fun failed() = screen("lesson_failed", LessonUiState(failed = true))

    private fun screen(
        name: String,
        state: LessonUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        val title = if (spanish) "Bucles" else "Loops"
        val leadsTo = LeadsTo(codehax.content.Localized("Charge the node", "Carga el nodo"), 0)
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                Surface { LessonScreen(title, state, leadsTo, {}, {}, {}, theme, {}) }
            }
        }
    }
}
