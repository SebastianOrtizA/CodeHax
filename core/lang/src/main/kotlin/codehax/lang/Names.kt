package codehax.lang

/** The name among [candidates] that [name] was most likely meant to be, or null if none is near. */
internal fun closest(
    name: String,
    candidates: Collection<String>,
): String? {
    // Short names get no suggestions: nearly every other short name is "close" to them.
    val limit =
        when {
            name.length <= 2 -> 0
            name.length <= 4 -> 1
            else -> 2
        }
    return candidates
        .filter { it != name }
        .map { it to editDistance(name, it) }
        .filter { it.second <= limit }
        .minWithOrNull(compareBy({ it.second }, { it.first }))
        ?.first
}

private fun editDistance(
    a: String,
    b: String,
): Int {
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
        }
        previous = current
    }
    return previous[b.length]
}
