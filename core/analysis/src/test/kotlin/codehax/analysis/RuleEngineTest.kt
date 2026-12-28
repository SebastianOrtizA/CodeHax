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
    fun everyMissingAnnotationIsNamed() {
        val source =
            """
            class A
              private x = 0
              init(x: number)
                self.x = x
              end
              func f(y, z: number)
                return y
              end
            end
            func g()
              let h = fn(a)
                return a
              end
              print(h(1))
            end
            """.trimIndent()
        val violations = RuleEngine.check(Hax.compile(source).program, "allTyped")
        assertEquals(listOf("A.x", "A.f(y)", "A.f(): …"), violations.map { it.args["name"] })
    }

    @Test
    fun anUnknownRuleIsAMistakeInTheChallenge() {
        assertFailsWith<IllegalArgumentException> { RuleEngine.check(Hax.compile("").program, "nope") }
    }

    @Test
    fun wideInterfacesAreNamed() {
        val source = "interface A\n  func f()\n  func g()\nend"
        assertTrue(measured("maxInterfaceMethods", 2, source).isEmpty())
        assertEquals("A", measured("maxInterfaceMethods", 1, source).single()["name"])
    }

    @Test
    fun classesAndInterfacesCountAsTypesButRecordsDoNot() {
        val source = "interface A\nend\nclass B\nend\nrecord C\n  x: number\nend\nenum D\n  E\nend"
        assertTrue(measured("maxTypes", 2, source).isEmpty())
        assertEquals("2", measured("maxTypes", 1, source).single()["value"])
    }

    @Test
    fun classesThatBuildTheirOwnPartsAreReported() {
        val source =
            "class Part\nend\nclass Bad extends Error\nend\nclass Box\n  func f()\n" +
                "    throw Bad(\"no\")\n  end\n  func g()\n    return Part()\n  end\nend\nlet p = Part()"
        assertEquals(listOf(mapOf("class" to "Box", "made" to "Part")), broken("noConstructionInClasses", source))
    }

    private fun broken(
        rule: String,
        source: String,
    ) = RuleEngine.check(Hax.compile(source.trimIndent()).program, rule).map { it.args }

    @Test
    fun shortNamesAreReportedOnce() {
        val source =
            "func add(a, id)\n  for i from 1 to 3 do\n    print(a + i + id)\n  end\n" +
                "  return map([a], fn(x) -> x)\nend"
        assertEquals(listOf(mapOf("name" to "a")), broken("clearNames", source))
    }

    @Test
    fun numbersNeedANameUnlessTheyArePlain() {
        val source = "let limit = 20\nlet floor = -5\nfunc f(x)\n  return x * 3 + limit + 1\nend"
        assertEquals(listOf(mapOf("value" to "3", "line" to "4")), broken("noMagicNumbers", source))
    }

    @Test
    fun onlyTheOutermostRepeatedCalculationIsReported() {
        val source = "func f(a, b)\n  print(str(a * b + 1))\n  return str(a * b + 1)\nend"
        assertEquals(listOf(mapOf("first" to "2", "line" to "3")), broken("noDuplication", source))
        assertTrue(broken("noDuplication", "func f(a, b)\n  return max(a, b) + max(b, a)\nend").isEmpty())
    }

    private fun measured(
        rule: String,
        max: Int,
        source: String,
    ) = RuleEngine.check(Hax.compile(source.trimIndent()).program, rule, mapOf("max" to max)).map { it.args }

    @Test
    fun longMethodsAreCountedByTheirLinesOfCode() {
        val source = "class A\n  func f()\n    let a = 1\n\n    # a comment\n    let b = a + 1\n  end\nend"
        assertTrue(measured("maxMethodLines", 2, source).isEmpty())
        assertEquals("A.f", measured("maxMethodLines", 1, source).single()["name"])
    }

    @Test
    fun everyBranchAddsAPath() {
        val source =
            "func f(x)\n  if x > 0 and x < 9 then\n    return 1\n  elif x == 0 then\n" +
                "    return 2\n  end\n  return 3\nend"
        assertTrue(measured("maxCyclomatic", 4, source).isEmpty())
        assertEquals("4", measured("maxCyclomatic", 3, source).single()["value"])
    }

    @Test
    fun classesWithTooManyMethodsAreNamed() {
        val source = "class A\n  func f()\n  end\n  func g()\n  end\nend"
        assertTrue(measured("maxMethodsPerClass", 2, source).isEmpty())
        assertEquals("A", measured("maxMethodsPerClass", 1, source).single()["name"])
    }
}
