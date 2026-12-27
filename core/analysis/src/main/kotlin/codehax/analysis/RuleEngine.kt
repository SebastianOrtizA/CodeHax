package codehax.analysis

import codehax.lang.ClassDecl
import codehax.lang.FuncDecl
import codehax.lang.Ident
import codehax.lang.Lambda
import codehax.lang.Program
import codehax.lang.Return

/** One place where a program breaks a rule. [args] fill the placeholders of the rule's message. */
data class Violation(val args: Map<String, String>)

/** Design rules a challenge can ask of the player's code, checked on the AST without running it. */
object RuleEngine {
    private val rules: Map<String, (Program) -> List<Violation>> =
        mapOf(
            "noPublicFields" to ::noPublicFields,
            "noTypeSwitch" to ::noTypeSwitch,
            "allTyped" to ::allTyped,
        )

    /** Rules that ask for a number to stay at or under the parameter `max`. */
    private val limits: Map<String, (Program, Int) -> List<Violation>> =
        mapOf(
            "maxMethodLines" to ::maxMethodLines,
            "maxMethodsPerClass" to ::maxMethodsPerClass,
            "maxCyclomatic" to ::maxCyclomatic,
        )

    val names: Set<String> get() = rules.keys + limits.keys

    /** The parameters [rule] cannot do without. */
    fun parameters(rule: String): Set<String> = if (rule in limits) setOf("max") else emptySet()

    /** Where [program] breaks [rule]; empty when it follows it. [rule] must be one of [names]. */
    fun check(
        program: Program,
        rule: String,
        params: Map<String, Int> = emptyMap(),
    ): List<Violation> {
        limits[rule]?.let { return it(program, requireNotNull(params["max"]) { "rule `$rule` needs `max`" }) }
        return requireNotNull(rules[rule]) { "unknown rule `$rule`" }(program)
    }

    private fun maxMethodLines(
        program: Program,
        max: Int,
    ): List<Violation> = over(Metrics.functions(program).map { (name, f) -> name to Metrics.lines(f) }, max)

    private fun maxCyclomatic(
        program: Program,
        max: Int,
    ): List<Violation> = over(Metrics.functions(program).map { (name, f) -> name to Metrics.complexity(f) }, max)

    /** The constructor is not counted: every class is allowed one. */
    private fun maxMethodsPerClass(
        program: Program,
        max: Int,
    ): List<Violation> = over(program.body.filterIsInstance<ClassDecl>().map { it.name to it.methods.size }, max)

    private fun over(
        measured: List<Pair<String, Int>>,
        max: Int,
    ): List<Violation> =
        measured
            .filter { (_, value) -> value > max }
            .map { (name, value) -> Violation(mapOf("name" to name, "value" to "$value", "max" to "$max")) }

    private fun noPublicFields(program: Program): List<Violation> =
        program.body.filterIsInstance<ClassDecl>().flatMap { cls ->
            cls.fields
                .filterNot { it.isPrivate }
                .map { Violation(mapOf("class" to cls.name, "field" to it.name)) }
        }

    /**
     * Every field, parameter and returned value of a named function carries an annotation. Lambdas
     * are left alone: they are short, and what they are given usually says enough.
     */
    private fun allTyped(program: Program): List<Violation> {
        val fields =
            program.body.filterIsInstance<ClassDecl>().flatMap { cls ->
                cls.fields.filter { it.type == null }.map { "${cls.name}.${it.name}" }
            }
        val signatures =
            Metrics.functions(program).flatMap { (name, f) ->
                val params =
                    f.params
                        .filterIndexed { i, _ -> f.paramTypes.getOrNull(i) == null }
                        .map { "$name($it)" }
                if (f.returnType == null && returnsValue(f)) params + "$name(): …" else params
            }
        return (fields + signatures).map { Violation(mapOf("name" to it)) }
    }

    /** True when [function] itself returns something; a `return` inside a lambda is the lambda's. */
    private fun returnsValue(function: FuncDecl): Boolean {
        val nodes = function.body.flatMap { it.walk().toList() }
        val inLambdas =
            nodes
                .filterIsInstance<Lambda>()
                .flatMap { it.walk().toList() }
                .toSet()
        return nodes.any { it is Return && it.value != null && it !in inLambdas }
    }

    /** Any use of the built-in `type`: whatever is done with the answer, it ties the code to the types it knows. */
    private fun noTypeSwitch(program: Program): List<Violation> =
        program
            .nodes()
            .filterIsInstance<Ident>()
            .filter { it.name == "type" }
            .map { it.span.line }
            .distinct()
            .map { Violation(mapOf("line" to "$it")) }
            .toList()
}
