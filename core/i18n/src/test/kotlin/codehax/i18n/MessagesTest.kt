package codehax.i18n

import codehax.lang.ErrorCode
import codehax.lang.Hax
import codehax.lang.HaxError
import codehax.lang.Span
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MessagesTest {
    private val spanish = Locale.forLanguageTag("es")

    @Test
    fun everyErrorCodeHasAMessageInBothLanguages() {
        for (code in ErrorCode.entries) {
            assertTrue(Messages.template("en", code.name) != null, "missing English message for $code")
            assertTrue(Messages.template("es", code.name) != null, "missing Spanish message for $code")
        }
    }

    @Test
    fun bothLanguagesHaveExactlyTheSameKeys() {
        assertEquals(Messages.keys("en"), Messages.keys("es"))
    }

    @Test
    fun noMessageExistsForAnUnknownCode() {
        val codes = ErrorCode.entries.map { it.name }.toSet()
        for (key in Messages.keys("en")) {
            assertTrue(key.substringBefore('.') in codes, "message $key does not belong to an ErrorCode")
        }
    }

    @Test
    fun translationsUseTheSamePlaceholders() {
        for (key in Messages.keys("en")) {
            val en = Messages.placeholders(Messages.template("en", key)!!)
            val es = Messages.placeholders(Messages.template("es", key)!!)
            assertEquals(en, es, "placeholders differ for $key")
        }
    }

    @Test
    fun placeholdersAreFilledFromTheErrorArguments() {
        val error = HaxError(ErrorCode.E_UNDEFINED_VAR, Span(1, 1), mapOf("name" to "cuont", "suggestion" to "count"))
        assertEquals("I don't know `cuont`. Did you mean `count`?", Messages.format(error))
        assertEquals("No conozco `cuont`. ¿Quisiste decir `count`?", Messages.format(error, spanish))
    }

    @Test
    fun theReasonSelectsAMoreSpecificMessage() {
        val plain = HaxError(ErrorCode.E_UNDEFINED_VAR, Span(1, 1), mapOf("name" to "zzz", "reason" to "plain"))
        assertEquals("I don't know `zzz`. Did you create it with `let` first?", Messages.format(plain))
        val useStr =
            HaxError(
                ErrorCode.E_TYPE_MISMATCH,
                Span(1, 1),
                mapOf(
                    "op" to "+",
                    "left" to "text",
                    "right" to "number",
                    "reason" to "use_str",
                ),
            )
        assertTrue("str(" in Messages.format(useStr))
    }

    @Test
    fun typeAndTokenNamesAreTranslated() {
        val error =
            HaxError(
                ErrorCode.E_TYPE_MISMATCH,
                Span(1, 1),
                mapOf(
                    "op" to "+",
                    "left" to "text",
                    "right" to "number",
                ),
            )
        assertEquals("Can't use `+` with text and number.", Messages.format(error))
        assertEquals("No se puede usar `+` con texto y número.", Messages.format(error, spanish))
        val unexpected =
            HaxError(
                ErrorCode.E_UNEXPECTED_TOKEN,
                Span(1, 1),
                mapOf(
                    "expected" to "then",
                    "found" to "end of line",
                ),
            )
        assertEquals("Esperaba then aquí, pero encontré el fin de la línea.", Messages.format(unexpected, spanish))
    }

    @Test
    fun otherLanguagesFallBackToEnglish() {
        val error = HaxError(ErrorCode.E_DIV_ZERO, Span(1, 1))
        assertEquals("You can't divide by zero.", Messages.format(error, Locale.FRENCH))
    }

    @Test
    fun realErrorsFromTheLanguageAreFullyFilledIn() {
        val sources =
            listOf(
                "print(1 / 0)",
                "print(\"a\" + 1)",
                "let x = 1\nx()",
                "print(zzzzzz)",
                "if 1 then\nend",
                "print([1][5])",
                "print(len(1))",
                "print(num(\"abc\"))",
                "while true do\nend",
                "func f(a)\nend\nf()",
                "let = 5",
                "if x = 1 then\nend",
                "print(range(2.5))",
                "let s = \"a\" + ",
                "print({}[\"k\"])",
                "for x in 5 do\nend",
            )
        for (src in sources) {
            val error = Hax.run(src).error ?: error("expected an error for <$src>")
            for (locale in listOf(Locale.ENGLISH, spanish)) {
                val text = Messages.format(error, locale)
                assertTrue('{' !in text, "unfilled placeholder in \"$text\" for <$src>")
                assertTrue(!text.startsWith("E_"), "no message for ${error.code}")
            }
        }
    }
}
