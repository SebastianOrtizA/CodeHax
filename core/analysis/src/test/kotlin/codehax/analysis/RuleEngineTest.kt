package codehax.analysis

import codehax.lang.Hax
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RuleEngineTest {
    private fun check(source: String) = RuleEngine.check(Hax.compile(source).program, "noPublicFields")

    @Test
    fun privateFieldsFollowTheRule() {
        assertTrue(check("class A\n  private x: number\nend").isEmpty())
    }

    @Test
    fun aPublicFieldBreaksIt() {
        val violation = check("class A\n  private x: number\n  y: number\nend").single()
        assertEquals(mapOf("class" to "A", "field" to "y"), violation.args)
    }

    @Test
    fun anUnknownRuleIsAMistakeInTheChallenge() {
        assertFailsWith<IllegalArgumentException> { RuleEngine.check(Hax.compile("").program, "nope") }
    }
}
