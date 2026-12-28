package codehax.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagramLayoutTest {
    private val sizes = DiagramSizes(margin = 10, gap = 12, rowGap = 48, lane = 14)

    private fun layout(
        count: Int,
        vararg links: Pair<Int, Int>,
    ) = layoutDiagram(List(count) { 60 }, links.toList(), 100, 3, 360, sizes)

    @Test
    fun whatIsDependedOnGoesOnTop() {
        // 1 and 2 both depend on 0.
        val shape = layout(3, 1 to 0, 2 to 0)
        assertTrue(shape.spots[0].bottom < shape.spots[1].y)
        assertEquals(shape.spots[1].y, shape.spots[2].y)
        assertEquals(Dot(shape.spots[1].centre, shape.spots[1].y), shape.paths[0].first())
        assertEquals(shape.spots[0].bottom, shape.paths[0].last().y)
    }

    @Test
    fun aLineGoesRoundABoxInItsWay() {
        // 2 depends on 1, which depends on 0, and 2 also on 0: that line passes 1.
        val shape = layout(3, 1 to 0, 2 to 1, 2 to 0)
        val box = shape.spots[1]
        val upright = shape.paths[2].zipWithNext().filter { (a, b) -> a.x == b.x }
        assertTrue(
            upright.none { (a, b) ->
                a.x > box.x &&
                    a.x < box.right &&
                    minOf(a.y, b.y) < box.bottom &&
                    maxOf(a.y, b.y) > box.y
            },
        )
        assertEquals(6, shape.paths[2].size)
    }

    @Test
    fun aCircleOfDependenciesStillLaysOut() {
        val shape = layout(2, 0 to 1, 1 to 0)
        assertEquals(2, shape.spots.size)
        assertTrue(shape.spots[0].y != shape.spots[1].y)
    }

    @Test
    fun moreThanFitSideBySideWrap() {
        val shape = layout(4)
        assertTrue(shape.spots[3].y > shape.spots[0].bottom)
    }

    @Test
    fun nothingTakesNoRoom() {
        assertEquals(0, layout(0).height)
    }
}
