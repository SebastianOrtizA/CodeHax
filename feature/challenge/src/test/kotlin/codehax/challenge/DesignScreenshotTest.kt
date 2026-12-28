package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.ChallengeLoader
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.editor.DesignMemory
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private val store = ChallengeLoader.load(File("../../content/challenges/act3_solid/swap_the_store"))
private val core = ChallengeLoader.load(File("../../content/challenges/act3_solid/boss_relay_core"))

private val INTERFACE = File("../../content/challenges/act3_solid/swap_the_store/Store.hax").readText()

private val MEMORY =
    """
    class MemoryStore implements Store
      private lines: list<text> = []

      func save(line: text)
        push(self.lines, line)
      end

      func all(): list<text>
        return self.lines
      end
    end
    """.trimIndent()

private val JOURNAL =
    """
    class Journal
      private store: Store

      init(store: Store)
        self.store = store
      end

      func count(): number
        return len(self.store.all())
      end
    end
    """.trimIndent()

private val WIRED_IN =
    """
    class Journal
      store: Store = MemoryStore()

      func count(): number
        return len(self.store.all())
      end
    end
    """.trimIndent()

/** The diagram and the list of a challenge's design, on a phone and beside the code. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class DesignScreenshotTest {
    private fun state(
        journal: String = JOURNAL,
        tab: Tab = Tab.CODE,
    ): ChallengeUiState {
        val files =
            listOf(
                CodeFile("Store.hax", TextFieldValue(INTERFACE), locked = true),
                CodeFile("MemoryStore.hax", TextFieldValue(MEMORY)),
                CodeFile("Journal.hax", TextFieldValue(journal)),
            )
        return ChallengeUiState(store.challenge, files[2].code, tab = tab, files = files, file = "Journal.hax")
    }

    private val many: ChallengeUiState
        get() {
            val code = File("../../content/challenges/act3_solid/boss_relay_core/solution.hax").readText()
            return ChallengeUiState(core.challenge, TextFieldValue(code))
        }

    @Test fun button() = screen("design_button", state())

    @Test fun buttonBroken() = screen("design_button_broken", state(WIRED_IN))

    @Test fun oneFile() = screen("design_one_file", many)

    @Test fun diagram() = panel("design_diagram", state())

    @Test fun broken() = panel("design_broken_es", state(WIRED_IN), spanish = true)

    @Test fun manyClasses() = panel("design_many", many, ThemeId.RELAY)

    @Test fun unfinished() = panel("design_unfinished", state("$JOURNAL\nclass"), ThemeId.STUDIO)

    @Test fun empty() = panel("design_empty", ChallengeUiState(core.challenge, TextFieldValue("# Start here.")))

    @Test fun largeText() = panel("design_large_es", state(WIRED_IN), spanish = true, fontScale = 2f)

    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    @Test
    fun tablet() = screen("design_tablet", state(WIRED_IN, Tab.DESIGN))

    private fun screen(
        name: String,
        state: ChallengeUiState,
    ) = shoot(name, ThemeId.TERMINAL, spanish = false, fontScale = 1f) {
        ChallengeWorkspaceScreen(state, onEvent = {}, ThemeId.TERMINAL, onThemeChange = {}, onBack = {})
    }

    private fun panel(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = shoot(name, theme, spanish, fontScale) {
        DesignPanel(rememberDesign(state, DesignMemory()), onShow = {}, onClose = {})
    }

    private fun shoot(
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
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                Surface { content() }
            }
        }
    }
}
