package codehax.i18n

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleMessagesTest {
    @Test
    fun messagesAreFilledInTheAskedLanguage() {
        assertTrue(RuleMessages.has("rule.noPublicFields"))
        val args = mapOf("class" to "A", "field" to "x")
        assertEquals(
            "El campo `x` de `A` es público.",
            RuleMessages.format("rule.noPublicFields.broken", args, Locale.forLanguageTag("es")),
        )
    }
}
