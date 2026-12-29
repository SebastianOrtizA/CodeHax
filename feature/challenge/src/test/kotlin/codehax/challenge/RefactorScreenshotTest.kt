package codehax.challenge

import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.lang.SourceFile
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class RefactorScreenshotTest {
    private val names =
        "func fittingWeight(c, l)\n  let t = 0\n  for x in c do\n    if x <= l then\n" +
            "      t += x\n    end\n  end\n  return t\nend"

    private val report =
        "class Report\n  private readings = []\n" +
            "  private mark = \"=\"\n\n  func total()\n    return sum(self.readings)\n  end\n\n" +
            "  func rule()\n    return self.mark + self.mark\n  end\n\n  func header(title)\n    return self.rule() + title\n  end\nend"

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun state(
        code: String,
        vararg events: RefactorEvent,
    ): ChallengeUiState {
        val model = ChallengeViewModel(sumTo.challenge, listOf(SourceFile("main.hax", code)))
        model.onEvent(ChallengeEvent.TabSelected(Tab.CODE))
        events.forEach { model.onEvent(ChallengeEvent.Refactor(it)) }
        return model.state.value
    }

    private fun rename(name: String) =
        run {
            val model = ChallengeViewModel(sumTo.challenge, listOf(SourceFile("main.hax", names)))
            model.onEvent(ChallengeEvent.TabSelected(Tab.CODE))
            val at =
                androidx.compose.ui.text
                    .TextRange(names.indexOf("(c") + 1)
            model.onEvent(
                ChallengeEvent.CodeChanged(
                    androidx.compose.ui.text.input
                        .TextFieldValue(names, at),
                ),
            )
            if (name.isNotEmpty()) {
                model.onEvent(ChallengeEvent.Refactor(RefactorEvent.Open(ChangeKind.RENAME)))
                model.onEvent(ChallengeEvent.Refactor(RefactorEvent.NameTyped(name)))
            }
            model
        }

    private val lines = arrayOf(RefactorEvent.LineTapped(2), RefactorEvent.LineTapped(7))
    private val extract =
        arrayOf(*lines, RefactorEvent.Open(ChangeKind.FUNCTION), RefactorEvent.NameTyped("weigh"))
    private val half =
        arrayOf(RefactorEvent.LineTapped(3), RefactorEvent.LineTapped(4), RefactorEvent.Open(ChangeKind.FUNCTION))
    private val split =
        arrayOf(
            RefactorEvent.LineTapped(1),
            RefactorEvent.Open(ChangeKind.CLASS),
            RefactorEvent.MethodToggled("rule"),
            RefactorEvent.MethodToggled("header"),
            RefactorEvent.NameTyped("Banner"),
        )

    @Test fun nameSelected() = capture("refactor_name_selected", rename("").state.value)

    @Test fun renaming() = capture("refactor_rename", rename("crates").state.value)

    @Test fun taken() = capture("refactor_taken_es", rename("l").state.value, spanish = true)

    @Test
    fun renamed() {
        val model = rename("crates")
        model.onEvent(ChallengeEvent.Refactor(RefactorEvent.Apply))
        capture("refactor_done_es", model.state.value, spanish = true)
    }

    @Test fun linesSelected() = capture("refactor_lines", state(names, *lines))

    @Test fun function() = capture("refactor_function_relay", state(names, *extract), ThemeId.RELAY)

    @Test fun half() =
        capture(
            "refactor_half_studio_es",
            state(
                names,
                RefactorEvent.LineTapped(3),
                RefactorEvent.LineTapped(4),
                RefactorEvent.Open(ChangeKind.FUNCTION),
            ),
            ThemeId.STUDIO,
            spanish = true,
        )

    @Test fun splitClass() = capture("refactor_class", state(report, *split))

    @Test fun largeText() = capture("refactor_large_text_es", state(names, *extract), spanish = true, fontScale = 2f)

    @Test fun largeTextKeys() = capture("refactor_keys_large_es", state(names, *lines), spanish = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun landscape() = capture("refactor_landscape", state(names, *extract))

    private fun capture(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                ChallengeWorkspaceScreen(state, {}, theme, {}, {})
            }
        }
    }
}
