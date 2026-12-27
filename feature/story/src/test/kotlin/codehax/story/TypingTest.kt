package codehax.story

import codehax.design.DurationTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypingTest {
    private val typing = Typing(listOf(100, 5))
    private val start = DurationTokens.storyStartMs.toFloat()
    private val letter = DurationTokens.storyCharMs

    @Test fun `nothing shows before the first line begins`() = assertNull(typing.typed(0, start - 1))

    @Test fun `letters appear one at a time`() {
        assertEquals(0, typing.typed(0, start))
        assertEquals(3, typing.typed(0, start + letter * 3))
    }

    @Test fun `a line waits for the one before it`() {
        val first = start + 100 * letter
        assertEquals(100, typing.typed(0, first))
        assertNull(typing.typed(1, first))
        assertEquals(0, typing.current(first))
    }

    @Test fun `at the end everything has been typed`() {
        val end = typing.duration.toFloat()
        assertEquals(100, typing.typed(0, end))
        assertEquals(5, typing.typed(1, end))
        assertEquals(1, typing.current(end))
    }

    @Test fun `a very short text still lasts as long as its scene`() =
        assertEquals(DurationTokens.storySceneMs, Typing(listOf(1)).duration)
}
