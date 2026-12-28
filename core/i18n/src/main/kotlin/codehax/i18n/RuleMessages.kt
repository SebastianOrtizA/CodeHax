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
            "rule.allTyped" to "Every field, parameter and returned value must have a type.",
            "rule.allTyped.broken" to "A type is missing: `{name}`.",
            "rule.clearNames" to "Every name must say what it holds: at least 3 letters (`i` and `id` are fine).",
            "rule.clearNames.broken" to "`{name}` does not say what it is.",
            "rule.noMagicNumbers" to "Every number except 0 and 1 must be given a name with `let`.",
            "rule.noMagicNumbers.broken" to "Line {line} uses {value} without a name.",
            "rule.noDuplication" to "Do not write the same calculation twice.",
            "rule.noDuplication.broken" to "The code on line {first} is written again on line {line}.",
            "rule.noConstructionInClasses" to "A class must be given the objects it uses, not create them.",
            "rule.noConstructionInClasses.broken" to "`{class}` creates a `{made}` itself.",
            "rule.maxInterfaceMethods" to "No interface may ask for more than {max} methods.",
            "rule.maxInterfaceMethods.broken" to "`{name}` asks for {value} methods.",
            "rule.maxTypes" to "Declare no more than {max} classes and interfaces.",
            "rule.maxTypes.broken" to "The program declares {value}.",
            "rule.maxMethodLines" to "No function or method may have more than {max} lines of code.",
            "rule.maxMethodLines.broken" to "`{name}` has {value} lines of code.",
            "rule.maxMethodsPerClass" to "No class may have more than {max} methods.",
            "rule.maxMethodsPerClass.broken" to "`{name}` has {value} methods.",
            "rule.maxCyclomatic" to "No function or method may have more than {max} paths through it.",
            "rule.maxCyclomatic.broken" to "`{name}` has {value} paths: use fewer `if`, loops, `and` and `or`.",
        )
    private val spanish =
        mapOf(
            "rule.noPublicFields" to "Todos los campos deben ser `private`.",
            "rule.noPublicFields.broken" to "El campo `{field}` de `{class}` es público.",
            "rule.noTypeSwitch" to "No preguntes a un valor su tipo con `type`.",
            "rule.noTypeSwitch.broken" to "La línea {line} llama a `type`.",
            "rule.allTyped" to "Todo campo, parámetro y valor devuelto debe tener un tipo.",
            "rule.allTyped.broken" to "Falta un tipo: `{name}`.",
            "rule.clearNames" to "Todo nombre debe decir qué guarda: al menos 3 letras (`i` e `id` valen).",
            "rule.clearNames.broken" to "`{name}` no dice lo que es.",
            "rule.noMagicNumbers" to "Todo número salvo 0 y 1 debe recibir un nombre con `let`.",
            "rule.noMagicNumbers.broken" to "La línea {line} usa {value} sin nombre.",
            "rule.noDuplication" to "No escribas dos veces el mismo cálculo.",
            "rule.noDuplication.broken" to "El código de la línea {first} se repite en la línea {line}.",
            "rule.noConstructionInClasses" to "Una clase debe recibir los objetos que usa, no crearlos.",
            "rule.noConstructionInClasses.broken" to "`{class}` crea un `{made}` por su cuenta.",
            "rule.maxInterfaceMethods" to "Ninguna interfaz puede pedir más de {max} métodos.",
            "rule.maxInterfaceMethods.broken" to "`{name}` pide {value} métodos.",
            "rule.maxTypes" to "Declara como mucho {max} clases e interfaces.",
            "rule.maxTypes.broken" to "El programa declara {value}.",
            "rule.maxMethodLines" to "Ninguna función o método puede tener más de {max} líneas de código.",
            "rule.maxMethodLines.broken" to "`{name}` tiene {value} líneas de código.",
            "rule.maxMethodsPerClass" to "Ninguna clase puede tener más de {max} métodos.",
            "rule.maxMethodsPerClass.broken" to "`{name}` tiene {value} métodos.",
            "rule.maxCyclomatic" to "Ninguna función o método puede tener más de {max} caminos.",
            "rule.maxCyclomatic.broken" to "`{name}` tiene {value} caminos: usa menos `if`, bucles, `and` y `or`.",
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
