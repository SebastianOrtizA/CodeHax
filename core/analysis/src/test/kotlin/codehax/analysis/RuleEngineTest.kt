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
    fun askingForATypeIsFoundAnywhere() {
        val source =
            """
            class A
              func f(x)
                for y in [x] do
                  if type(y) == "A" then
                    return 1
                  end
                end
                return fn(z) -> type(z)
              end
            end
            """.trimIndent()
        val violations = RuleEngine.check(Hax.compile(source).program, "noTypeSwitch")
        assertEquals(listOf("4", "8"), violations.map { it.args["line"] })
    }

    @Test
    fun anUnknownRuleIsAMistakeInTheChallenge() {
        assertFailsWith<IllegalArgumentException> { RuleEngine.check(Hax.compile("").program, "nope") }
    }
}
