package codehax.story

import codehax.design.DurationTokens

/** When each letter of a transmission appears, its lines typed one after another. */
internal class Typing(private val lengths: List<Int>) {
    private val starts =
        lengths.runningFold(DurationTokens.storyStartMs) { at, length ->
            at + length * DurationTokens.storyCharMs + DurationTokens.storyLineMs
        }

    /** Long enough for the text and for the scene above it. */
    val duration: Int = maxOf(starts.last(), DurationTokens.storySceneMs)

    /** How many letters of line [line] show at [time]; null before the line begins. */
    fun typed(
        line: Int,
        time: Float,
    ): Int? {
        if (time < starts[line]) return null
        return ((time - starts[line]) / DurationTokens.storyCharMs).toInt().coerceAtMost(lengths[line])
    }

    /** The line being typed at [time]: the last one that has begun. */
    fun current(time: Float): Int = lengths.indices.lastOrNull { time >= starts[it] } ?: 0
}
