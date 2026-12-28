package codehax.analysis

import codehax.lang.AstPrinter
import codehax.lang.Call
import codehax.lang.ClassDecl
import codehax.lang.EnumDecl
import codehax.lang.Expr
import codehax.lang.FloatLit
import codehax.lang.ForIn
import codehax.lang.ForRange
import codehax.lang.FuncDecl
import codehax.lang.Ident
import codehax.lang.IntLit
import codehax.lang.InterfaceDecl
import codehax.lang.Lambda
import codehax.lang.Let
import codehax.lang.Program
import codehax.lang.Return
import codehax.lang.Unary

/** One place where a program breaks a rule. [args] fill the placeholders of the rule's message. */
data class Violation(val args: Map<String, String>)

/** The shortest name that says something, and the short ones everybody reads. */
private const val CLEAR_LENGTH = 3
private val SHORT_NAMES = setOf("i", "id")

/** The smallest expression, counted in its parts, that is worth a name of its own. */
private const val REPEATABLE_SIZE = 5

/** Numbers that need no name. */
private val PLAIN_NUMBERS = setOf(0.0, 1.0)

/** Design rules a challenge can ask of the player's code, checked on the AST without running it. */
object RuleEngine {
    private val rules: Map<String, (Program) -> List<Violation>> =
        mapOf(
            "noPublicFields" to ::noPublicFields,
            "noTypeSwitch" to ::noTypeSwitch,
            "allTyped" to ::allTyped,
            "clearNames" to ::clearNames,
            "noMagicNumbers" to ::noMagicNumbers,
            "noDuplication" to ::noDuplication,
            "noConstructionInClasses" to ::noConstructionInClasses,
        )

    /** Rules that ask for a number to stay at or under the parameter `max`. */
    private val limits: Map<String, (Program, Int) -> List<Violation>> =
        mapOf(
            "maxMethodLines" to ::maxMethodLines,
            "maxMethodsPerClass" to ::maxMethodsPerClass,
            "maxCyclomatic" to ::maxCyclomatic,
            "maxInterfaceMethods" to ::maxInterfaceMethods,
            "maxTypes" to ::maxTypes,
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

    private fun maxInterfaceMethods(
        program: Program,
        max: Int,
    ): List<Violation> = over(program.body.filterIsInstance<InterfaceDecl>().map { it.name to it.methods.size }, max)

    /** A ceiling on the classes and interfaces, for code that has more design than its job needs. */
    private fun maxTypes(
        program: Program,
        max: Int,
    ): List<Violation> =
        over(
            listOf(
                "program" to program.body.count { (it is ClassDecl && !it.isRecord) || it is InterfaceDecl },
            ),
            max,
        )

    private fun over(
        measured: List<Pair<String, Int>>,
        max: Int,
    ): List<Violation> =
        measured
            .filter { (_, value) -> value > max }
            .map { (name, value) -> Violation(mapOf("name" to name, "value" to "$value", "max" to "$max")) }

    /** Records are left out: they are plain values, whose fields cannot be changed from outside or in. */
    private fun noPublicFields(program: Program): List<Violation> =
        program.body.filterIsInstance<ClassDecl>().filterNot { it.isRecord }.flatMap { cls ->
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

    /**
     * Functions, classes, fields, parameters and variables. Lambda parameters and the name of a
     * caught error are left alone: they live for a line or two.
     */
    private fun clearNames(program: Program): List<Violation> =
        program
            .nodes()
            .flatMap { node ->
                when (node) {
                    is Let -> listOf(node.name)
                    is ForIn -> listOf(node.variable)
                    is ForRange -> listOf(node.variable)
                    is FuncDecl -> listOf(node.name) + node.params
                    is ClassDecl -> listOf(node.name) + node.fields.map { it.name }
                    is EnumDecl -> listOf(node.name)
                    else -> emptyList()
                }
            }.filter { it.length < CLEAR_LENGTH && it !in SHORT_NAMES }
            .distinct()
            .map { Violation(mapOf("name" to it)) }
            .toList()

    /** A number is named when it is the whole value of a variable or of a field. */
    private fun noMagicNumbers(program: Program): List<Violation> {
        val named =
            program
                .nodes()
                .flatMap { node ->
                    when (node) {
                        is Let -> listOf(node.value)
                        is ClassDecl -> node.fields.mapNotNull { it.default }
                        else -> emptyList()
                    }
                }.map { if (it is Unary) it.operand else it }
                .toSet()
        return program
            .nodes()
            .filter { it !in named }
            .mapNotNull { node ->
                val value =
                    when (node) {
                        is IntLit -> node.value.toString().takeIf { node.value.toDouble() !in PLAIN_NUMBERS }
                        is FloatLit -> node.value.toString().takeIf { node.value !in PLAIN_NUMBERS }
                        else -> null
                    }
                value?.let { Violation(mapOf("value" to it, "line" to "${node.span.line}")) }
            }.toList()
    }

    /** The same expression written twice. Of one repeated inside another, only the outer one is reported. */
    private fun noDuplication(program: Program): List<Violation> {
        val repeated =
            program
                .nodes()
                .filterIsInstance<Expr>()
                .filter { it.walk().count() >= REPEATABLE_SIZE }
                .groupBy { AstPrinter.print(it) }
                .values
                .filter { it.size > 1 }
        val inside = repeated.flatten().flatMap { it.walk().drop(1).toList() }.toSet()
        return repeated
            .filterNot { copies -> copies.all { it in inside } }
            .map { (first, second) ->
                Violation(mapOf("first" to "${first.span.line}", "line" to "${second.span.line}"))
            }
    }

    /**
     * A class is given the objects it works with: none of its code creates one of the program's
     * classes. Errors are the exception, as they are made where they are thrown, and so are records,
     * which are values.
     */
    private fun noConstructionInClasses(program: Program): List<Violation> {
        val classes = program.body.filterIsInstance<ClassDecl>().associateBy { it.name }

        fun isError(name: String): Boolean =
            name == "Error" || classes[name]?.superclass?.let { isError(it.name) } == true

        return classes.values.flatMap { cls ->
            cls
                .walk()
                .filterIsInstance<Call>()
                .mapNotNull { (it.callee as? Ident)?.name }
                .filter { classes[it]?.isRecord == false && !isError(it) }
                .distinct()
                .map { Violation(mapOf("class" to cls.name, "made" to it)) }
                .toList()
        }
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
