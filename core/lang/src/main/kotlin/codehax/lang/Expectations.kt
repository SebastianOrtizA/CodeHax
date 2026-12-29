package codehax.lang

import kotlin.math.abs

/** What `expect(value)` returns: it only does something once a matcher is called on it. */
internal class Expectation(val actual: Any?)

/** How far apart `toBeNear` lets two numbers be when no tolerance is given. */
private const val DEFAULT_TOLERANCE = 0.001

internal object Matchers {
    val names = listOf("toBe", "toBeNear", "toContain", "toThrow")

    /** The matcher [name] bound to [expectation], or null when there is no such matcher. */
    fun bind(
        expectation: Expectation,
        name: String,
    ): BuiltinFunction? {
        val actual = expectation.actual
        return when (name) {
            "toBe" -> BuiltinFunction(name, 1, 1) { c -> toBe(c, actual) }
            "toBeNear" -> BuiltinFunction(name, 1, 2) { c -> toBeNear(c, actual) }
            "toContain" -> BuiltinFunction(name, 1, 1) { c -> toContain(c, actual) }
            "toThrow" -> BuiltinFunction(name, 0, 0) { c -> toThrow(c, actual) }
            else -> null
        }
    }

    private fun failed(
        c: CallContext,
        reason: String,
        vararg details: Pair<String, String>,
    ): Nothing = c.fail(ErrorCode.E_EXPECT_FAILED, "reason" to reason, *details)

    private fun shown(v: Any?) = Values.show(v, quoted = true)

    private fun toBe(
        c: CallContext,
        actual: Any?,
    ): Any? {
        val expected = c.args[0]
        if (!Values.equal(actual, expected)) {
            failed(c, "be", "expected" to shown(expected), "actual" to shown(actual))
        }
        return null
    }

    private fun toBeNear(
        c: CallContext,
        actual: Any?,
    ): Any? {
        val expected = c.number(0)
        val tolerance = if (c.args.size == 2) c.number(1).toDouble() else DEFAULT_TOLERANCE
        if (actual !is Number || abs(actual.toDouble() - expected.toDouble()) > tolerance) {
            failed(c, "near", "expected" to shown(expected), "actual" to shown(actual))
        }
        return null
    }

    private fun toContain(
        c: CallContext,
        actual: Any?,
    ): Any? {
        val item = c.args[0]
        val found =
            when (actual) {
                is String -> actual.contains(c.text(0))
                is List<*> -> actual.any { Values.equal(it, item) }
                is Map<*, *> -> actual.containsKey(c.key(0))
                else -> failed(c, "not_a_container", "actual" to shown(actual))
            }
        if (!found) failed(c, "contain", "expected" to shown(item), "actual" to shown(actual))
        return null
    }

    /** The sandbox limits are not errors a test can expect: they still stop the program. */
    private fun toThrow(
        c: CallContext,
        actual: Any?,
    ): Any? {
        if (actual !is HaxFunction) failed(c, "not_a_function", "actual" to shown(actual))
        val depth = c.ip.tracer?.depth ?: 0
        try {
            c.ip.callFunction(actual, emptyList(), c.span)
        } catch (e: HaxException) {
            if (!e.error.code.isCatchable) throw e
            c.ip.tracer?.unwind(depth)
            return null
        }
        failed(c, "throw")
    }
}
