package codehax.benchmark

import android.content.Intent
import android.view.KeyEvent
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

private const val APP = "com.sebastianortiz.codehax.benchmark"
private const val ACTIVITY = "codehax.app.EditorBenchmarkActivity"
private const val TIMEOUT = 5_000L
private const val KEYS = 30
private const val SWIPES = 4

/** How long the editor's frames take while the player types and scrolls, for short and long programs. */
@RunWith(Parameterized::class)
class EditorBenchmark(
    private val lines: Int,
) {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun typing() =
        measure(
            setup = {
                open()
                checkNotNull(device.findObject(By.desc("code"))).click()
                device.waitForIdle()
            },
        ) {
            repeat(KEYS) {
                device.pressKeyCode(KeyEvent.KEYCODE_A)
                device.waitForIdle()
            }
        }

    @Test
    fun scrolling() {
        // A short program fits on the screen: there is nothing to scroll, so no frames to time.
        assumeTrue(lines > 30)
        measure(setup = { open() }) {
            val x = device.displayWidth / 2
            val low = device.displayHeight * 3 / 4
            val high = device.displayHeight / 4
            repeat(SWIPES) {
                device.swipe(x, low, x, high, 10)
                device.waitForIdle()
            }
        }
    }

    private fun measure(
        setup: MacrobenchmarkScope.() -> Unit,
        block: MacrobenchmarkScope.() -> Unit,
    ) = rule.measureRepeated(
        packageName = APP,
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        setupBlock = setup,
        measureBlock = block,
    )

    private fun MacrobenchmarkScope.open() {
        killProcess()
        startActivityAndWait(Intent("$APP.EDITOR").setClassName(APP, ACTIVITY).putExtra("lines", lines))
        check(device.wait(Until.hasObject(By.desc("code")), TIMEOUT)) { "the editor did not show" }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}lines")
        fun sizes() = listOf(30, 60, 150, 500)
    }
}
