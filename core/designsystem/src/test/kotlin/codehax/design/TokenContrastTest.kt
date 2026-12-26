package codehax.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenContrastTest {
    private val themes =
        mapOf(
            "terminal" to ColorTokens.terminal,
            "relay" to ColorTokens.relay,
            "studioLight" to ColorTokens.studioLight,
            "studioDark" to ColorTokens.studioDark,
        )

    @Test
    fun everyTextColourIsReadable() {
        val failures =
            themes.flatMap { (name, c) ->
                val text = listOf(c.text, c.muted, c.accent, c.hint, c.keyword, c.number, c.pass, c.fail)
                val pairs =
                    text.flatMap { fg -> listOf(c.bg, c.surface, c.editor).map { fg to it } } + (c.onAccent to c.accent)
                pairs.filter { (fg, bg) -> ratio(fg, bg) < 4.5f }.map { "$name: ${it.first} on ${it.second}" }
            }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun ratio(
        a: Color,
        b: Color,
    ): Float {
        val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (high + 0.05f) / (low + 0.05f)
    }
}
