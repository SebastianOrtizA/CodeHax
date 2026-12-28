package codehax.i18n

import codehax.lang.CompileOptions
import codehax.lang.ErrorCode
import codehax.lang.Hax
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExplanationsTest {
    private val spanish = Locale.forLanguageTag("es")
    private val tools =
        mapOf(
            "clamp" to "func clamp(n, low, high)\n  return max([low, min([n, high])])\nend",
            "biggest" to "func biggest(xs)\n  return max(xs)\nend",
        )

    private fun options(
        code: ErrorCode,
        right: Boolean,
    ) = CompileOptions(
        bannedBuiltins =
            if (code == ErrorCode.E_BUILTIN_BANNED || code == ErrorCode.E_TOOL_BANNED) setOf("max") else emptySet(),
        tools = tools,
    ).takeUnless { code == ErrorCode.E_UNKNOWN_TOOL && !right } ?: CompileOptions()

    /** The error the program stops with, or null. */
    private fun stop(
        source: String,
        options: CompileOptions,
    ): ErrorCode? {
        val compiled = Hax.compile(source, options)
        compiled.errors.firstOrNull()?.let { return it.code }
        Hax.execute(compiled.program).error?.let { return it.code }
        return Hax.runTests(compiled.program).tests.firstNotNullOfOrNull { it.error?.code }
    }

    @Test
    fun everyErrorCodeIsExplainedInBothLanguages() {
        for (code in ErrorCode.entries) {
            val english = Explanations.of(code)
            val translated = Explanations.of(code, spanish)
            assertTrue(english.title.isNotBlank() && english.text.isNotBlank(), "no English for $code")
            assertNotEquals(english.text, translated.text, "no Spanish for $code")
        }
    }

    @Test
    fun theWrongExampleStopsWithItsErrorAndTheRightOneDoesNot() {
        for (code in ErrorCode.entries) {
            val explanation = Explanations.of(code)
            val wrong = explanation.wrong ?: continue
            assertEquals(code, stop(wrong, options(code, right = false)), "wrong example of $code:\n$wrong")
            assertNull(stop(explanation.right!!, options(code, right = true)), "right example of $code")
        }
    }
}
