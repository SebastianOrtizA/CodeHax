package codehax.analysis

import codehax.lang.ClassDecl
import codehax.lang.Program

/** One place where a program breaks a rule. [args] fill the placeholders of the rule's message. */
data class Violation(val args: Map<String, String>)

/** Design rules a challenge can ask of the player's code, checked on the AST without running it. */
object RuleEngine {
    private val rules: Map<String, (Program) -> List<Violation>> =
        mapOf("noPublicFields" to ::noPublicFields)

    val names: Set<String> get() = rules.keys

    /** Where [program] breaks [rule]; empty when it follows it. [rule] must be one of [names]. */
    fun check(
        program: Program,
        rule: String,
    ): List<Violation> = requireNotNull(rules[rule]) { "unknown rule `$rule`" }(program)

    private fun noPublicFields(program: Program): List<Violation> =
        program.body.filterIsInstance<ClassDecl>().flatMap { cls ->
            cls.fields
                .filterNot { it.isPrivate }
                .map { Violation(mapOf("class" to cls.name, "field" to it.name)) }
        }
}
