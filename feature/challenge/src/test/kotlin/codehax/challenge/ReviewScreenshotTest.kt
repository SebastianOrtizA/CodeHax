package codehax.challenge

import androidx.compose.material3.Surface
import codehax.content.MapNode
import codehax.content.Onward
import codehax.content.Principle
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.judge.ReviewOutcome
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
class ReviewScreenshotTest {
    private val start = ReviewUiState(smell)
    private val marked = start.copy(selected = setOf(4, 6))
    private val choosing = marked.copy(choosing = true, principle = Principle.OCP)
    private val solved = marked.copy(note = ReviewNote.OUTCOME, outcome = ReviewOutcome.Correct)
    private val wrongLines =
        start.copy(
            selected = setOf(4, 7),
            note = ReviewNote.OUTCOME,
            outcome = ReviewOutcome.WrongLines(1, 1, 1),
            misses = 1,
        )

    @Test fun start() = capture("review_start", start)

    @Test fun choosing() = capture("review_choosing", choosing)

    @Test fun wrongLines() = capture("review_wrong_lines", wrongLines)

    @Test fun hint() = capture("review_hint", start.copy(note = ReviewNote.HINT, hintsShown = 1), ThemeId.RELAY)

    @Test fun solved() = capture("review_solved", solved)

    @Test fun solvedOnward() =
        capture("review_solved_onward", solved, onward = Onward.Play(MapNode(smell, 2, 0, true), false))

    @Test fun stars() = capture("review_stars", solved.copy(starsOpen = true, misses = 1), ThemeId.STUDIO)

    @Test fun startSpanish() = capture("review_start_es", start, spanish = true)

    @Test fun choosingSpanish() = capture("review_choosing_es", choosing, ThemeId.STUDIO, spanish = true)

    @Test fun wrongLargeText() = capture("review_large_text", wrongLines, fontScale = 2f)

    @Test fun choosingLargeText() = capture("review_choosing_large_text", choosing, fontScale = 2f)

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun landscape() = capture("review_landscape", wrongLines)

    private fun capture(
        name: String,
        state: ReviewUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
        onward: Onward? = null,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                Surface { ReviewScreen(state, onEvent = {}, theme, onThemeChange = {}, onBack = {}, onward) }
            }
        }
    }
}
