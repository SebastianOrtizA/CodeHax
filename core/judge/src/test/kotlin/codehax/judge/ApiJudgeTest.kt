package codehax.judge

import codehax.content.ChallengeLoader
import codehax.lang.ErrorCode
import codehax.lang.SourceFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiJudgeTest {
    private val judge =
        Judge.of(
            ChallengeLoader.parse(
                """
                {"id": "t", "act": 2, "chapter": "c", "order": 1, "version": 1, "type": "api",
                 "title": {"en": "t", "es": "t"}, "description": {"en": "d", "es": "d"}, "hints": [],
                 "bannedBuiltins": ["sort"],
                 "visibleTests": [{"script": "let c = Counter()\nc.add(2)\nexpect(c.total()).toBe(2)"}],
                 "hiddenTests": [{"script": "let c = Counter()\nexpect(sort([c.total()])).toBe([0])",
                                  "category": {"en": "new", "es": "nuevo"}}]}
                """,
            ),
        )

    private val good =
        """
        class Counter
          private n: number
          init()
            self.n = 0
          end
          func add(x)
            self.n = self.n + x
          end
          func total()
            return self.n
          end
        end
        """.trimIndent()

    private fun code(source: String) = listOf(SourceFile("main.hax", source))

    @Test
    fun aContractBuildsARecordFromItsFields() {
        val challenge =
            ChallengeLoader.parse(
                """
                {"id": "t", "act": 5, "chapter": "c", "order": 1, "version": 1, "type": "api",
                 "title": {"en": "t", "es": "t"}, "description": {"en": "d", "es": "d"}, "hints": [],
                 "visibleTests": [{"script": "expect(1).toBe(1)"}],
                 "contracts": [{"of": "Shape", "args": ["2"], "script": "expect(subject.area()).toBe(4)"}]}
                """,
            )
        val player =
            "interface Shape\n  func area()\nend\n" +
                "record Square implements Shape\n  side\n  func area() return self.side * self.side end\nend"
        val cases =
            Judge
                .of(challenge)
                .submit(code(player))
                .cases
                .filter { it.kind == TestKind.CONTRACT }
        assertEquals(listOf(true), cases.map { it.passed })
    }

    @Test
    fun scriptsUseThePlayersClasses() {
        assertEquals(listOf(TestKind.VISIBLE), judge.run(code(good)).cases.map { it.kind })
        val verdict = judge.submit(code(good))
        assertTrue(verdict.passed)
        assertEquals(3, judge.stars(verdict, hintsUsed = 0).count)
    }

    @Test
    fun aFailedExpectationIsExplainedOnlyForVisibleTests() {
        val verdict = judge.submit(code(good.replace("self.n + x", "self.n + x + 1").replace("n = 0", "n = 7")))
        val (visible, hidden) = verdict.cases
        assertEquals("2", visible.details?.expected)
        assertEquals("10", visible.details?.actual)
        assertEquals(
            3,
            visible.details
                ?.error
                ?.span
                ?.line,
        )
        assertEquals(ErrorCode.E_EXPECT_FAILED, hidden.errorCode)
        assertNull(hidden.details)
        assertEquals("new", hidden.category?.en)
    }

    @Test
    fun aMissingClassFailsEveryTest() {
        val verdict = judge.submit(code("let x = 1"))
        assertTrue(verdict.compileErrors.isEmpty())
        assertTrue(verdict.cases.all { it.errorCode == ErrorCode.E_UNDEFINED_VAR })
    }

    @Test
    fun thePlayersVariablesAndTestsDoNotGetInTheWay() {
        val extra = "\nlet c = 1\ntest \"mine\"\n  expect(1).toBe(2)\nend"
        assertTrue(judge.submit(code(good + extra)).passed)
    }

    @Test
    fun thePlayerCannotReplaceExpect() {
        val verdict = judge.submit(code("$good\nfunc expect(x) return x end"))
        assertEquals(ErrorCode.E_NAME_RESERVED, verdict.compileErrors.single().code)
        assertTrue(verdict.cases.isEmpty())
    }

    @Test
    fun bansApplyToThePlayerButNotToScripts() {
        val verdict = judge.run(code("$good\nprint(sort([1]))"))
        assertFalse(verdict.passed)
        assertEquals(ErrorCode.E_BUILTIN_BANNED, verdict.compileErrors.single().code)
    }

    @Test
    fun anEndlessLoopIsStopped() {
        val verdict = judge.run(code(good.replace("self.n = self.n + x", "while true do end")))
        assertEquals(ErrorCode.E_STEP_LIMIT, verdict.cases.single().errorCode)
    }

    @Test
    fun aBrokenRuleFailsEvenWhenTheTestsPass() {
        val ruled =
            Judge.of(
                ChallengeLoader.parse(
                    """
                    {"id": "t", "act": 2, "chapter": "c", "order": 1, "version": 1, "type": "api",
                     "title": {"en": "t", "es": "t"}, "description": {"en": "d", "es": "d"}, "hints": [],
                     "rules": [{"rule": "noPublicFields", "message": "rule.noPublicFields"}],
                     "visibleTests": [{"script": "expect(Counter().n).toBe(0)"}]}
                    """,
                ),
            )
        val verdict = ruled.run(code("class Counter\n  n = 0\nend"))
        assertTrue(verdict.cases.all { it.passed })
        assertEquals(
            mapOf("class" to "Counter", "field" to "n"),
            verdict.rules
                .single()
                .violations
                .single(),
        )
        assertFalse(verdict.passed)
    }
}
