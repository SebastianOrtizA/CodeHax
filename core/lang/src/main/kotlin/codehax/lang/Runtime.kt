package codehax.lang

import java.math.BigDecimal
import kotlin.math.abs

/** A callable value: a function the player wrote, a class, or a built-in. */
sealed interface HaxFunction {
    val name: String
}

/** A function the player wrote. [closure] is the scope it was created in; its variables stay alive with it. */
internal class UserFunction(
    override val name: String,
    val params: List<String>,
    val body: List<Stmt>,
    val closure: Environment,
) : HaxFunction

internal class BuiltinFunction(
    override val name: String,
    val minArgs: Int,
    val maxArgs: Int,
    val impl: (CallContext) -> Any?,
) : HaxFunction

internal sealed interface Signal

internal object BreakSignal : Signal

internal object ContinueSignal : Signal

internal class ReturnSignal(val value: Any?) : Signal

/** A task as a program holds it. */
internal class TaskValue(val task: Task)

/** An interface name at run time. It can only be named: what it requires is checked before running. */
internal class HaxInterface(val name: String)

/**
 * A scope. Looking up a name walks outwards through the parents.
 * [owner] is the class whose code is running here, if any.
 */
internal class Environment(
    val parent: Environment?,
    val owner: HaxClass? = parent?.owner,
) {
    private val vars = LinkedHashMap<String, Any?>()

    /** This scope's own names, in the order they were made. */
    val variables: Map<String, Any?> get() = vars

    fun declare(
        name: String,
        value: Any?,
    ) {
        vars[name] = value
    }

    /** Returns [UNDEFINED] when the name is not declared in this scope or any parent. */
    fun lookup(name: String): Any? {
        var env: Environment? = this
        while (env != null) {
            val value = env.vars[name]
            if (value != null || env.vars.containsKey(name)) return value
            env = env.parent
        }
        return UNDEFINED
    }

    fun assign(
        name: String,
        value: Any?,
    ): Boolean {
        var env: Environment? = this
        while (env != null) {
            if (env.vars.containsKey(name)) {
                env.vars[name] = value
                return true
            }
            env = env.parent
        }
        return false
    }

    companion object {
        val UNDEFINED = Any()
    }
}

/**
 * Hax values are plain Kotlin values:
 * number = [Long] or [Double], text = [String], bool = [Boolean], nil = null,
 * list = [MutableList], map = [MutableMap] (insertion ordered), function or class = [HaxFunction],
 * object = [HaxObject].
 */
object Values {
    fun typeName(v: Any?): String =
        when (v) {
            null -> "nil"
            is Boolean -> "bool"
            is Long, is Double -> "number"
            is String -> "text"
            is List<*> -> "list"
            is Map<*, *> -> "map"
            is HaxClass -> "class"
            is HaxFunction -> "function"
            is HaxInterface -> "interface"
            is HaxEnum -> "enum"
            is HaxEnumValue -> v.type
            is Expectation -> "expectation"
            is TaskValue -> "task"
            is HaxObject -> if (v.cls.name == ERROR_CLASS) "error" else v.cls.name
            else -> "unknown"
        }

    /** Whole numbers keep no ".0": 5.0 prints as 5. */
    fun formatDouble(d: Double): String {
        if (d == Math.rint(d) && abs(d) < 1e15) return d.toLong().toString()
        val s = d.toString()
        return if ('E' in s) BigDecimal(s).toPlainString() else s
    }

    /** The text form used by `print` and `str`. Text inside lists and maps is quoted. */
    fun show(
        v: Any?,
        quoted: Boolean = false,
        depth: Int = 0,
    ): String =
        when (v) {
            null -> "nil"
            is Boolean -> v.toString()
            is Long -> v.toString()
            is Double -> formatDouble(v)
            is String -> if (quoted) quote(v) else v
            is List<*> ->
                if (depth > MAX_SHOW_DEPTH) "[...]" else v.joinToString(", ", "[", "]") { show(it, true, depth + 1) }
            is Map<*, *> ->
                if (depth > MAX_SHOW_DEPTH) {
                    "{...}"
                } else {
                    v.entries.joinToString(", ", "{", "}") {
                        show(it.key, true, depth + 1) + ": " + show(it.value, true, depth + 1)
                    }
                }
            is HaxClass -> "<class ${v.name}>"
            is HaxFunction -> "<function ${v.name}>"
            is HaxInterface -> "<interface ${v.name}>"
            is HaxEnum -> "<enum ${v.name}>"
            is HaxEnumValue -> "${v.type}.${v.name}"
            is Expectation -> "<expectation>"
            is TaskValue -> "<task>"
            is HaxObject -> showObject(v, depth)
            else -> v.toString()
        }

    /** Errors show as `kind: message`; other objects show their public fields. */
    private fun showObject(
        v: HaxObject,
        depth: Int,
    ): String {
        if (v.cls.isError) return "${v.fields["kind"]}: " + show(v.fields["message"], depth = depth + 1)
        // Objects often point back at each other, so only the outer levels are expanded.
        if (depth > MAX_OBJECT_DEPTH) return "${v.cls.name}(...)"
        return v.fields.entries
            .filter {
                v.cls
                    .findField(it.key)
                    ?.second
                    ?.isPrivate == false
            }.joinToString(", ", "${v.cls.name}(", ")") { "${it.key}: " + show(it.value, true, depth + 1) }
    }

    private fun quote(s: String): String =
        "\"" +
            s
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\t", "\\t") + "\""

    /** Equality as the language defines it: 2 == 2.0, lists and maps compare by content. */
    fun equal(
        a: Any?,
        b: Any?,
        depth: Int = 0,
    ): Boolean {
        if (depth > MAX_SHOW_DEPTH * 4) return false
        return when {
            a is Long && b is Long -> a == b
            a is Number && b is Number -> a.toDouble() == b.toDouble()
            a is String && b is String -> a == b
            a is Boolean && b is Boolean -> a == b
            a == null && b == null -> true
            a is List<*> && b is List<*> ->
                a.size == b.size && a.indices.all { equal(a[it], b[it], depth + 1) }
            a is Map<*, *> && b is Map<*, *> ->
                a.size == b.size && a.all { (k, v) -> b.containsKey(k) && equal(v, b[k], depth + 1) }
            a is HaxObject && b is HaxObject -> a === b || equalRecords(a, b, depth)
            else -> a === b
        }
    }

    /** Records compare by their fields; other objects are equal only to themselves. */
    private fun equalRecords(
        a: HaxObject,
        b: HaxObject,
        depth: Int,
    ): Boolean = a.cls.isRecord && a.cls === b.cls && a.fields.all { (k, v) -> equal(v, b.fields[k], depth + 1) }

    /** The whole number a value stands for (3 or 3.0), or null. */
    fun asIntegral(v: Any?): Long? =
        when {
            v is Long -> v
            v is Double && v == Math.rint(v) && abs(v) < 9.0e18 -> v.toLong()
            else -> null
        }

    fun compareNumbers(
        a: Number,
        b: Number,
    ): Int = if (a is Long && b is Long) a.compareTo(b) else a.toDouble().compareTo(b.toDouble())

    /** Map keys are text, numbers or enum values; 2 and 2.0 are the same key. Returns null for anything else. */
    fun normalizeKey(v: Any?): Any? =
        when (v) {
            is Long, is String, is HaxEnumValue -> v
            is Double -> asIntegral(v) ?: v
            else -> null
        }

    private const val MAX_SHOW_DEPTH = 20
    private const val MAX_OBJECT_DEPTH = 1
}
