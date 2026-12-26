package codehax.i18n

import codehax.lang.HaxError
import java.util.Locale

/**
 * Turns a [HaxError] into text for the player.
 *
 * Templates are keyed `E_CODE`, or `E_CODE.reason` when the error carries a `reason` argument
 * (a more specific variant of the same error). `{name}` placeholders are filled from the error's
 * arguments. Values such as type names ("list") and "end of line" are translated too.
 * A language without an entry falls back to English.
 */
object Messages {
    fun format(
        error: HaxError,
        locale: Locale = Locale.ENGLISH,
    ): String {
        val language = if (locale.language == "es") "es" else "en"
        val table = if (language == "es") Spanish.templates else English.templates
        val reason = error.args["reason"]
        val template =
            listOfNotNull(reason?.let { "${error.code}.$it" }, error.code.name)
                .firstNotNullOfOrNull { table[it] ?: English.templates[it] }
                ?: return "${error.code} ${error.args}"
        var text = template
        for ((key, value) in error.args) {
            text = text.replace("{$key}", localizeValue(value, language))
        }
        return text
    }

    /** Placeholder names a template uses, e.g. `{name}` -> "name". Used to keep languages in sync. */
    fun placeholders(template: String): Set<String> = PLACEHOLDER.findAll(template).map { it.groupValues[1] }.toSet()

    // Both braces are escaped: Android rejects a lone "}", although desktop Java accepts it.
    private val PLACEHOLDER = Regex("\\{(\\w+)\\}")

    private fun localizeValue(
        value: String,
        language: String,
    ): String = if (language == "es") Spanish.words[value] ?: value else value

    /** Every template key of a language; exposed for the completeness test. */
    fun keys(language: String): Set<String> = (if (language == "es") Spanish.templates else English.templates).keys

    fun template(
        language: String,
        key: String,
    ): String? = (if (language == "es") Spanish.templates else English.templates)[key]
}
