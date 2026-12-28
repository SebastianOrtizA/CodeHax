package codehax.editor

internal data class Spot(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height
    val centre: Int get() = x + width / 2
}

internal data class Dot(
    val x: Int,
    val y: Int,
)

internal data class DiagramSizes(
    val margin: Int,
    val gap: Int,
    /** Between rows: the lines turn here. */
    val rowGap: Int,
    /** How far apart two ends or two sideways parts are kept. */
    val lane: Int,
)

/** [spots] are in the order of the heights; [paths] in the order of the links. */
internal data class DiagramShape(
    val spots: List<Spot>,
    val paths: List<List<Dot>>,
    val height: Int,
)

private const val LANES = 3

/**
 * Places boxes so that whatever something depends on is above it, then draws each link as a line
 * of right angles from the top of one box to the bottom of the other.
 *
 * @param links pairs of box numbers, from the one that depends to the one depended on
 */
internal fun layoutDiagram(
    heights: List<Int>,
    links: List<Pair<Int, Int>>,
    boxWidth: Int,
    perRow: Int,
    width: Int,
    sizes: DiagramSizes,
): DiagramShape {
    val levels = levels(heights.size, links)
    val spots = arrayOfNulls<Spot>(heights.size)
    var y = sizes.margin
    heights.indices.groupBy { levels[it] }.toSortedMap().values.forEach { level ->
        level.chunked(perRow).forEach { row ->
            val full = row.size * boxWidth + (row.size - 1) * sizes.gap
            row.forEachIndexed { i, box ->
                spots[box] = Spot((width - full) / 2 + i * (boxWidth + sizes.gap), y, boxWidth, heights[box])
            }
            y += row.maxOf { heights[it] } + sizes.rowGap
        }
    }
    val placed = spots.map { requireNotNull(it) }
    val height = if (placed.isEmpty()) 0 else y - sizes.rowGap + sizes.margin
    return DiagramShape(placed, links.map { route(placed, it.first, it.second, width, sizes) }, height)
}

/** How many dependencies deep each box is. A circle of them is cut where it closes. */
private fun levels(
    count: Int,
    links: List<Pair<Int, Int>>,
): IntArray {
    val levels = IntArray(count) { -1 }
    val open = BooleanArray(count)

    fun depth(box: Int): Int {
        if (levels[box] >= 0) return levels[box]
        if (open[box]) return 0
        open[box] = true
        levels[box] = links.filter { it.first == box }.maxOfOrNull { depth(it.second) + 1 } ?: 0
        return levels[box]
    }
    repeat(count) { depth(it) }
    return levels
}

private fun route(
    spots: List<Spot>,
    from: Int,
    to: Int,
    width: Int,
    sizes: DiagramSizes,
): List<Dot> {
    val start = spots[from]
    val end = spots[to]
    val shift =
        when {
            start.centre > end.centre -> sizes.lane
            start.centre < end.centre -> -sizes.lane
            else -> 0
        }
    val x = end.centre + shift
    // Each target has its own height for the sideways part, so that lines do not run together.
    val turn = start.y - sizes.rowGap / 4 - (to % LANES) * sizes.rowGap / 5
    // A line that would pass behind a box goes round it instead.
    val inWay =
        spots.indices.filter {
            val box = spots[it]
            it != from && it != to && x > box.x && x < box.right && box.y < turn && box.bottom > end.bottom
        }
    val path =
        if (inWay.isEmpty()) {
            listOf(Dot(start.centre, start.y), Dot(start.centre, turn), Dot(x, turn), Dot(x, end.bottom))
        } else {
            val side = minOf(inWay.maxOf { spots[it].right } + sizes.gap / 2, width - sizes.margin / 2)
            val under = end.bottom + sizes.rowGap / 2
            listOf(
                Dot(start.centre, start.y),
                Dot(start.centre, turn),
                Dot(side, turn),
                Dot(side, under),
                Dot(x, under),
                Dot(x, end.bottom),
            )
        }
    return path
}
