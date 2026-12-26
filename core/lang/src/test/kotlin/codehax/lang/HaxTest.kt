package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class HaxTest {
    @Test
    fun specVersionIsOne() {
        assertEquals(1, Hax.SPEC_VERSION)
    }
}
