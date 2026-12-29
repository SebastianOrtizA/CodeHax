package codehax.editor

/** Asks the editor to scroll to a 1-based [line] and light it up once. A new [id] asks again. */
data class LineJump(
    val line: Int,
    val id: Int,
    /** Other lines to light up with it. */
    val also: Set<Int> = emptySet(),
)
