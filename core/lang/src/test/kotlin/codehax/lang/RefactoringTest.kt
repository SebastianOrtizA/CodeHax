package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class RefactoringTest {
    private fun refactoring(
        vararg sources: String,
        kept: Set<String> = emptySet(),
    ) = Refactoring(sources.mapIndexed { at, source -> SourceFile("$at.hax", source.trimIndent()) }, kept)

    private fun Refactored.sources(): List<String> =
        (this as? Refactored.Done)?.files?.map { it.source } ?: error("$this")

    private fun Refactored.why() = (this as Refactored.Refused).why

    private fun refused(
        why: Refusal,
        vararg names: String,
    ) = Refactored.Refused(why, names.toList())

    private fun String.run(): String {
        val compiled = Hax.compile(this)
        assertEquals(emptyList(), compiled.errors, this)
        val result = Hax.execute(compiled.program)
        assertEquals(null, result.error, this)
        return result.output.toString()
    }

    private val weight =
        """
        func fittingWeight(c, l)
          let t = 0
          for x in c do
            if x <= l then
              t += x
            end
          end
          return t
        end
        """.trimIndent()

    @Test
    fun renamesAParameterWhereverItIsMeant() {
        val done = refactoring(weight).rename("0.hax", weight.indexOf("(c") + 1, "crates")
        assertEquals(weight.replace("(c,", "(crates,").replace("in c do", "in crates do"), done.sources().single())
        assertEquals(2, (done as Refactored.Done).places)
    }

    @Test
    fun renamingALocalLeavesOtherScopesAlone() {
        val source = "let n = 1\nfunc f()\n  let n = 2\n  return n\nend\nprint(f() + n) # n"
        val done = refactoring(source).rename("0.hax", source.indexOf("n = 2"), "m")
        assertEquals("let n = 1\nfunc f()\n  let m = 2\n  return m\nend\nprint(f() + n) # n", done.sources().single())
        val outer = refactoring(source).rename("0.hax", 4, "total")
        assertEquals(
            "let total = 1\nfunc f()\n  let n = 2\n  return n\nend\nprint(f() + total) # n",
            outer.sources().single(),
        )
    }

    @Test
    fun renamesAClassAndAMethodAcrossFiles() {
        val square = "class Square\n  func area()\n    return 4\n  end\nend"
        val main = "let s = Square()\nprint(s.area())"
        val classes = refactoring(square, main).rename("1.hax", main.indexOf("Square"), "Tile")
        assertEquals(listOf(square.replace("Square", "Tile"), main.replace("Square", "Tile")), classes.sources())
        val methods = refactoring(square, main).rename("0.hax", square.indexOf("area"), "size")
        assertEquals(listOf(square.replace("area", "size"), main.replace("area", "size")), methods.sources())
    }

    @Test
    fun refusesNamesThatCannotBeUsed() {
        val at = weight.indexOf("(c") + 1
        assertEquals(Refusal.TAKEN, refactoring(weight).rename("0.hax", at, "l").why())
        assertEquals(Refusal.MEANS_SOMETHING, refactoring(weight).rename("0.hax", at, "for").why())
        assertEquals(Refusal.MEANS_SOMETHING, refactoring(weight).rename("0.hax", at, "print").why())
        assertEquals(Refusal.BAD_NAME, refactoring(weight).rename("0.hax", at, "2c").why())
        assertEquals(Refusal.BAD_NAME, refactoring(weight).rename("0.hax", at, "a b").why())
        val name = weight.indexOf("fitting")
        assertEquals(Refusal.KEPT, refactoring(weight, kept = setOf("fittingWeight")).rename("0.hax", name, "f").why())
        assertEquals(Refusal.BROKEN, refactoring("let = 1").rename("0.hax", 0, "a").why())
    }

    @Test
    fun offersOnlyNamesThePlayerMade() {
        assertEquals("c", refactoring(weight).nameAt("0.hax", weight.indexOf("(c") + 2))
        assertEquals(null, refactoring("print(1)").nameAt("0.hax", 1))
        assertEquals(null, refactoring(weight).nameAt("0.hax", weight.indexOf("return")))
    }

    private val receipt =
        """
        func receipt(prices)
          let total = 0
          for price in prices do
            total += price
          end
          if total > 100 then
            total -= 10
          end
          return "total: " + str(total)
        end

        print(receipt([80, 40]))
        """.trimIndent()

    @Test
    fun takesOutAFunctionThatGivesBackWhatIsUsedAfter() {
        val done = refactoring(receipt).extractFunction("0.hax", 2, 5, "add_up") as Refactored.Done
        assertEquals(listOf("prices"), done.takes)
        assertEquals("total", done.gives)
        val after = done.sources().single()
        assertEquals(
            """
            func add_up(prices)
              let total = 0
              for price in prices do
                total += price
              end
              return total
            end

            func receipt(prices)
              let total = add_up(prices)
              if total > 100 then
            """.trimIndent(),
            after.lines().take(11).joinToString("\n"),
        )
        assertEquals(receipt.run(), after.run())
    }

    @Test
    fun passesInAndGivesBackAVariableItChanges() {
        val done = refactoring(receipt).extractFunction("0.hax", 6, 8, "discount") as Refactored.Done
        assertEquals(listOf("total"), done.takes)
        assertEquals("total", done.gives)
        val after = done.sources().single()
        assert("  total = discount(total)\n" in after) { after }
        assertEquals(receipt.run(), after.run())
    }

    @Test
    fun refusesLinesThatCannotBeTakenOut() {
        fun why(
            first: Int,
            last: Int,
        ) = refactoring(receipt).extractFunction("0.hax", first, last, "f").why()
        assertEquals(Refusal.HALF_BLOCK, why(2, 4))
        assertEquals(Refusal.HAS_RETURN, why(9, 9))
        assertEquals(Refusal.NOT_IN_FUNCTION, why(1, 10))
        assertEquals(Refusal.NOT_IN_FUNCTION, why(12, 12))
        val two = "func f()\n  let a = 1\n  let b = 2\n  return a + b\nend"
        assertEquals(Refusal.TWO_VALUES, refactoring(two).extractFunction("0.hax", 2, 3, "g").why())
        val loop = "func f()\n  while true do\n    break\n  end\nend"
        assertEquals(Refusal.LEAVES_LOOP, refactoring(loop).extractFunction("0.hax", 3, 3, "g").why())
    }

    @Test
    fun aMethodThatUsesSelfBecomesAPrivateMethod() {
        val source =
            """
            class Tank
              level = 3

              func show()
                print(self.level)
                print("ok")
              end
            end

            Tank().show()
            """.trimIndent()
        val after = refactoring(source).extractFunction("0.hax", 5, 5, "say").sources().single()
        assert("  private func say()\n    print(self.level)\n  end\n" in after) { after }
        assert("    self.say()\n" in after) { after }
        assertEquals(source.run(), after.run())
    }

    private val report =
        """
        class Report
          private readings = []
          private mark = "="

          func add(value)
            push(self.readings, value)
          end

          func total()
            return sum(self.readings)
          end

          func rule()
            return self.mark + self.mark
          end

          func header(title)
            return self.rule() + " " + title
          end
        end

        let r = Report()
        r.add(2)
        print(r.total(), r.header("A"))
        """.trimIndent()

    @Test
    fun takesOutAClassAndPassesCallsOn() {
        assertEquals(
            ClassOffer("Report", listOf("add", "total", "rule", "header")),
            refactoring(report).classAt("0.hax", 1),
        )
        val done =
            refactoring(
                report,
            ).extractClass("0.hax", "Report", setOf("rule", "header"), "Banner") as Refactored.Done
        assertEquals(1, done.forwards)
        val after = done.sources().single()
        assertEquals(
            """
            class Banner
              private mark = "="

              func rule()
                return self.mark + self.mark
              end

              func header(title)
                return self.rule() + " " + title
              end
            end

            class Report
              private readings = []
              private banner = Banner()

              func add(value)
                push(self.readings, value)
              end

              func total()
                return sum(self.readings)
              end

              func header(title)
                return self.banner.header(title)
              end
            end

            let r = Report()
            r.add(2)
            print(r.total(), r.header("A"))
            """.trimIndent(),
            after,
        )
        assertEquals(report.run(), after.run())
    }

    @Test
    fun refusesToSplitWhatBelongsTogether() {
        fun why(vararg methods: String) = refactoring(report).extractClass("0.hax", "Report", methods.toSet(), "Part")
        assertEquals(refused(Refusal.SHARED, "total", "add", "readings"), why("total"))
        assertEquals(refused(Refusal.STAYS_BEHIND, "header", "rule"), why("header"))
        assertEquals(Refusal.NOTHING_PICKED, why().why())
    }
}
