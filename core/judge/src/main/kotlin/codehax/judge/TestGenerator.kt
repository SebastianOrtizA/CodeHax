package codehax.judge

import codehax.content.GenSpec
import kotlin.random.Random

/** Makes up arguments from a [GenSpec]. The same seed gives the same arguments. */
internal class TestGenerator(private val random: Random) {
    fun value(spec: GenSpec): Any =
        when (spec.type) {
            "int" -> {
                val (low, high) = range(spec)
                random.nextLong(low.toLong(), high.toLong() + 1)
            }
            "float" -> {
                val (low, high) = range(spec)
                if (low == high) low else random.nextDouble(low, high)
            }
            "bool" -> random.nextBoolean()
            "text" -> String(CharArray(length(spec)) { ALPHABET.random(random) })
            "list" -> {
                val item = requireNotNull(spec.of) { "a list generator needs `of`" }
                MutableList(length(spec)) { value(item) }
            }
            else -> error("unknown generator type `${spec.type}`")
        }

    private fun range(spec: GenSpec): Pair<Double, Double> {
        val range = spec.range ?: listOf(0.0, 100.0)
        return range[0] to range[1]
    }

    private fun length(spec: GenSpec): Int {
        val len = spec.len ?: listOf(0, 10)
        return random.nextInt(len[0], len[1] + 1)
    }

    private companion object {
        const val ALPHABET = "abcdefghijklmnopqrstuvwxyzAEIOU "
    }
}
