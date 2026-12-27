package codehax.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TonesTest {
    private val silent = listOf(Cue.KEY, Cue.NUDGE)

    @Test
    fun keysAndNudgesMakeNoSound() {
        silent.forEach { cue -> ThemeId.entries.forEach { assertNull(tone(cue, it)) } }
    }

    @Test
    fun everyOtherCueSoundsInEveryTheme() {
        (Cue.entries - silent.toSet()).forEach { cue ->
            ThemeId.entries.forEach { theme ->
                val samples = tone(cue, theme)
                assertNotNull("$cue in $theme", samples)
                assertTrue("$cue in $theme is heard", samples!!.any { it > 1_000 })
                // Longer than this is no longer a short beep.
                assertTrue("$cue in $theme is short", samples.size < TONE_RATE * 3 / 2)
            }
        }
    }

    @Test
    fun eachThemeHasItsOwnVoice() {
        val terminal = tone(Cue.PASS, ThemeId.TERMINAL)!!
        assertFalse(terminal.contentEquals(tone(Cue.PASS, ThemeId.RELAY)))
        assertEquals(terminal.size, tone(Cue.SAMPLE, ThemeId.TERMINAL)!!.size)
    }
}
