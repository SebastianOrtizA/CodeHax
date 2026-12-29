package codehax.challenge

import androidx.compose.material3.Surface
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.judge.CaseResult
import codehax.judge.IoJudge
import codehax.judge.Judge
import codehax.judge.TestKind
import codehax.lang.Hax
import codehax.lang.SourceFile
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
class StepScreenshotTest {
    private fun example(code: String): StepState {
        val files = listOf(SourceFile("main.hax", code))
        val traced = IoJudge(sumTo.challenge).trace(files, 1)!!
        return StepState(traced.trace, files, traced.result, listOf("sum_to(3)", "sum_to(10)"))
    }

    private fun program(code: String): StepState {
        val files = listOf(SourceFile("main.hax", code))
        return StepState(Hax.trace(Hax.compile(files).program), files)
    }

    private val wrong get() = example(OFF_BY_ONE)

    /** Inside the second call of `add`, where there are calls to show and variables to tell apart. */
    private val middle
        get() = wrong.let { s -> s.copy(at = s.trace.steps.indexOfLast { it.calls.size == 3 }) }

    private val end get() = wrong.let { it.copy(at = it.last) }
    private val crash
        get() =
            program("let signals = [3, 9]\nlet i = 0\nwhile i <= len(signals) do\n  print(signals[i])\n  i += 1\nend")
                .let { it.copy(at = it.last) }
    private val endless
        get() =
            program("let power = 1\nwhile power < 10 do\n  print(\"charging\")\nend")
                .let { it.copy(at = it.last) }
    private val object_
        get() =
            run {
                val code = battery.reference.single().source
                val traced = Judge.of(battery.challenge).trace(listOf(SourceFile("main.hax", code)), 1)!!
                val files = listOf(SourceFile("main.hax", code), traced.script!!)
                val inside = traced.trace.steps.indexOfLast { it.calls.size > 1 }
                StepState(traced.trace, files, traced.result, listOf(null, null), at = inside)
            }

    @Test
    fun printedWrong() =
        capture(
            "step_wrong_output_es",
            program("print(\"=====\")").let {
                it.copy(at = it.last, checksOutput = true, result = CaseResult(TestKind.VISIBLE, 1, false, 1))
            },
            spanish = true,
        )

    @Test fun start() = capture("step_start", wrong)

    @Test fun middle() = capture("step_middle", middle.copy(marks = setOf(Mark("main.hax", 10))))

    @Test fun wrongAnswer() = capture("step_wrong", end)

    @Test fun crashed() = capture("step_crash_studio_es", crash, ThemeId.STUDIO, spanish = true)

    @Test fun tooLong() = capture("step_too_long", endless.copy(output = true))

    @Test fun objects() = capture("step_object_relay", object_, ThemeId.RELAY)

    @Test fun largeText() = capture("step_large_text", middle, fontScale = 2f)

    @Test fun largeTextSpanish() = capture("step_large_text_es", end, spanish = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun landscape() = capture("step_landscape", middle)

    private fun capture(
        name: String,
        state: StepState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                Surface { StepScreen(state, "Charge the node") {} }
            }
        }
    }
}
