package codehax.judge

import codehax.content.ChallengeLoader
import codehax.lang.ErrorCode
import codehax.lang.SourceFile
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Extension tests, on the challenge the player gets. */
class ExtensionTestsTest {
    private val relay = ChallengeLoader.load(File("../../content/challenges/act3_solid/ocp_shape_relay"))
    private val judge = Judge.of(relay.challenge)
    private val good = relay.reference.single().source

    private fun code(source: String) = listOf(SourceFile("main.hax", source))

    private fun extensions(verdict: Verdict) = verdict.cases.filter { it.kind == TestKind.EXTENSION }

    @Test
    fun theyRunOnSubmitOnly() {
        assertTrue(extensions(judge.run(code(good))).isEmpty())
        val verdict = judge.submit(code(good))
        assertTrue(verdict.passed, "$verdict")
        assertEquals(2, extensions(verdict).size)
    }

    @Test
    fun codeThatOnlyKnowsItsOwnShapesFailsThemWithoutSeeingThem() {
        // Leaves out every shape it does not know by name.
        val closed =
            good.replace(
                "total += shape.area()",
                "if type(shape) == \"Circle\" or type(shape) == \"Rect\" then\n      total += shape.area()\n    end",
            )
        assertTrue(judge.run(code(closed)).cases.all { it.passed })
        val verdict = judge.submit(code(closed))
        extensions(verdict).forEach {
            assertFalse(it.passed)
            assertNull(it.details)
        }
        assertFalse(verdict.rules.all { it.passed })
    }

    @Test
    fun aNameTheTestsInjectCannotBeDeclared() {
        val verdict = judge.run(code("$good\nclass Triangle\nend"))
        assertEquals(ErrorCode.E_NAME_RESERVED, verdict.compileErrors.single().code)
    }
}
