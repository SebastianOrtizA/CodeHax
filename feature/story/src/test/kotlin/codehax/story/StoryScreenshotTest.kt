package codehax.story

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import codehax.content.Story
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
class StoryScreenshotTest {
    private val story = Story.parse(File("../../content/story.json").readText())

    @Test fun uplink() = story("story_uplink", "prologue")

    @Test fun typing() = story("story_typing", "prologue", time = 3200f)

    @Test fun sceneHalfway() = story("story_breach_halfway", "conditionals", time = 1200f)

    @Test fun breach() = story("story_breach_studio", "conditionals", ThemeId.STUDIO)

    @Test fun power() = story("story_power_relay_es", "variables", ThemeId.RELAY, spanish = true)

    @Test fun scan() = story("story_scan", "loops")

    @Test fun decode() = story("story_decode", "strings", ThemeId.RELAY)

    @Test fun core() = story("story_core", "boss")

    @Test fun largeText() = story("story_large_es", "output", spanish = true, fontScale = 2f)

    @Test fun replay() = story("story_replay", "output", replay = true)

    @Test fun log() = log("story_log", passed = 5, next = "recursion")

    @Test fun logAtTheStart() = log("story_log_start_es", passed = 0, next = "output", spanish = true)

    @Test fun logLargeText() = log("story_log_large", passed = 3, next = "loops", fontScale = 2f)

    private fun story(
        name: String,
        id: String,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
        time: Float? = null,
        replay: Boolean = false,
    ) = capture(name, theme, spanish, fontScale) {
        val transmission = story.find(id)!!
        val typing = Typing(transmission.lines.map { if (spanish) it.text.es.length else it.text.en.length })
        StoryContent(transmission, story.number(id), typing, time ?: typing.duration.toFloat(), replay, {}, {})
    }

    private fun log(
        name: String,
        passed: Int,
        next: String,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, ThemeId.TERMINAL, spanish, fontScale) {
        val entries =
            story.transmissions.take(passed + 1).mapIndexed {
                i,
                it,
                ->
                LogEntry(it, i, new = passed > 0 && i == passed)
            }
        LogScreen(entries, next, {}, {})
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
