package codehax.judge

import codehax.content.Compare
import codehax.lang.Values
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/** A JSON value as the value a Hax program sees. Lists and maps are new on every call. */
internal fun toHax(json: JsonElement): Any? =
    when (json) {
        is JsonNull -> null
        is JsonPrimitive ->
            if (json.isString) {
                json.content
            } else {
                json.booleanOrNull ?: json.longOrNull ?: json.doubleOrNull ?: error("bad JSON value ${json.content}")
            }
        is JsonArray -> json.mapTo(ArrayList<Any?>()) { toHax(it) }
        is JsonObject -> LinkedHashMap<Any, Any?>().also { map -> json.forEach { (k, v) -> map[k] = toHax(v) } }
    }

/** Whether what the program produced counts as [expected]. */
internal fun matches(
    actual: Any?,
    expected: Any?,
    compare: Compare,
): Boolean =
    if (compare.unordered && actual is List<*> && expected is List<*>) {
        val remaining = ArrayList<Any?>(actual)
        actual.size == expected.size &&
            expected.all { wanted ->
                val at = remaining.indexOfFirst { same(it, wanted, compare) }
                if (at >= 0) remaining.removeAt(at)
                at >= 0
            }
    } else {
        same(actual, expected, compare)
    }

private fun same(
    actual: Any?,
    expected: Any?,
    compare: Compare,
): Boolean =
    when {
        compare.mode != "float" -> Values.equal(actual, expected)
        actual is Number && expected is Number ->
            abs(actual.toDouble() - expected.toDouble()) <= compare.floatTolerance
        actual is List<*> && expected is List<*> ->
            actual.size == expected.size && actual.indices.all { same(actual[it], expected[it], compare) }
        actual is Map<*, *> && expected is Map<*, *> ->
            actual.keys == expected.keys && actual.keys.all { same(actual[it], expected[it], compare) }
        else -> Values.equal(actual, expected)
    }

/** Printed output is compared ignoring trailing spaces and blank lines at the end. */
internal fun normalizeOutput(text: String): String = text.lines().joinToString("\n") { it.trimEnd() }.trimEnd()
