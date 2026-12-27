package codehax.onboarding

import androidx.compose.runtime.Composable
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class OnboardingScreenshotTest {
    private val screens: Map<String, @Composable () -> Unit> =
        mapOf(
            "language" to { LanguageScreen("en", {}, {}) },
            "experience" to { ExperienceScreen({}, {}) },
            "tutorial_read" to { Tutorial(0) },
            "tutorial_write" to { Tutorial(1) },
            "tutorial_run" to { Tutorial(4) },
            "tutorial_submit" to { Tutorial(5) },
            "tutorial_done" to { Tutorial(TUTORIAL_DONE) },
            "test_intro" to { TestIntroScreen({}, {}) },
            "test_stop" to { StopTestPanel({}, {}) },
            "test_passed" to { TestPassedScreen {} },
            "test_stopped" to { TestStoppedScreen({}, {}) },
        )

    @Test fun english() = screens.forEach { (name, screen) -> capture(name, screen) }

    @Test
    fun spanish() {
        RuntimeEnvironment.setQualifiers("+es")
        screens.forEach { (name, screen) -> capture("${name}_es", screen) }
    }

    @Test
    fun largeText() {
        RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(2f)
        screens.forEach { (name, screen) -> capture("${name}_large_es", screen) }
    }

    @Test
    fun otherThemes() =
        listOf("experience", "tutorial_write", "tutorial_done").forEach { name ->
            capture("${name}_relay", screens.getValue(name), ThemeId.RELAY)
            capture("${name}_studio", screens.getValue(name), ThemeId.STUDIO)
        }

    @Composable
    private fun Tutorial(move: Int) = TutorialScreen(move, {}, {}, {})

    private fun capture(
        name: String,
        content: @Composable () -> Unit,
        theme: ThemeId = ThemeId.TERMINAL,
    ) {
        // A small tolerance absorbs anti-aliasing differences between the recording machine and CI.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true, content = content)
        }
    }
}
