package codehax.i18n

import java.util.Locale

/**
 * Texts of the design rules. A rule's key states what is asked; `key.broken` says where the
 * player's code does not do it, with `{name}` placeholders filled from the violation.
 */
object RuleMessages {
    private val english =
        mapOf(
            "rule.noPublicFields" to "Every field must be `private`.",
            "rule.noPublicFields.broken" to "The field `{field}` of `{class}` is public.",
            "rule.noTypeSwitch" to "Do not ask a value what `type` it is.",
            "rule.noTypeSwitch.broken" to "Line {line} calls `type`.",
        )
    private val spanish =
        mapOf(
            "rule.noPublicFields" to "Todos los campos deben ser `private`.",
            "rule.noPublicFields.broken" to "El campo `{field}` de `{class}` es público.",
            "rule.noTypeSwitch" to "No preguntes a un valor su tipo con `type`.",
            "rule.noTypeSwitch.broken" to "La línea {line} llama a `type`.",
        )

    /** Whether [key] has both of its texts in both languages. */
    fun has(key: String): Boolean = listOf(english, spanish).all { key in it && "$key.broken" in it }

    fun format(
        key: String,
        args: Map<String, String> = emptyMap(),
        locale: Locale = Locale.ENGLISH,
    ): String {
        val table = if (locale.language == "es") spanish else english
        return args.entries.fold(table[key] ?: key) { text, (name, value) -> text.replace("{$name}", value) }
    }
}
