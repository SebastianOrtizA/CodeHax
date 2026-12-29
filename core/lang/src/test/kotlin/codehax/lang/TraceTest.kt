package codehax.lang

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TraceTest {
    private fun trace(
        source: String,
        entry: String? = null,
        args: List<Any?> = emptyList(),
        maxSteps: Int = Hax.TRACE_STEPS,
    ): Trace {
        val compiled = Hax.compile(listOf(SourceFile("main.hax", source.trimIndent())))
        assertTrue(compiled.ok, "${compiled.errors}")
        return Hax.trace(compiled.program, entry, args, maxSteps = maxSteps)
    }

    private fun TraceStep.shown() = variables.joinToString { "${it.name}=${it.value}" }

    @Test
    fun aLoopIsAStepForEveryTurnAndEveryLine() {
        val trace =
            trace(
                """
                func sum_to(n)
                  let total = 0
                  for i from 1 to n do
                    total += i
                  end
                  return total
                end
                """,
                "sum_to",
                listOf(2L),
            )

        assertEquals(listOf(2, 3, 4, 3, 4, 3, 6, 6), trace.steps.map { it.line })
        assertEquals("n=2, total=1, i=1", trace.steps[3].shown())
        assertEquals("n=2, total=1, i=2", trace.steps[4].shown())
        assertEquals("n=2, total=3", trace.steps.last().shown())
        assertEquals(
            TraceNote.Returned("sum_to(2)", "3"),
            trace.steps
                .last()
                .notes
                .last(),
        )
    }

    @Test
    fun callsAreSeenComingAndGoing() {
        val trace =
            trace(
                """
                func down(n)
                  if n == 0 then
                    return 0
                  end
                  return down(n - 1)
                end
                let result = down(1)
                """,
            )

        assertEquals(listOf("", "down(1)", "down(0)"), trace.steps.maxBy { it.calls.size }.calls)
        val back = trace.steps.first { step -> step.notes.any { it == TraceNote.Returned("down(0)", "0") } }
        assertEquals(listOf("", "down(1)"), back.calls)
        assertEquals(5, back.line)
        assertEquals("result=0", trace.steps.last().shown())
    }

    @Test
    fun whileConditionsSayHowTheyCameOut() {
        val trace =
            trace(
                """
                let x = 0
                while x < 1 do
                  x += 1
                end
                print(x)
                """,
            )

        val conditions = trace.steps.flatMap { it.notes }.filterIsInstance<TraceNote.Condition>()
        assertEquals(listOf(true, false), conditions.map { it.holds })
        assertEquals("1\n", trace.output.take(trace.steps.last().outputLength))
    }

    @Test
    fun aCrashEndsOnItsLineWithTheCallStillStanding() {
        val trace =
            trace(
                """
                func third(xs)
                  let i = 2
                  return xs[i]
                end
                third([1])
                """,
            )

        val end = trace.steps.last()
        assertEquals(ErrorCode.E_INDEX_OUT_OF_RANGE, trace.error?.code)
        assertEquals(3, end.line)
        assertEquals(listOf("", "third([1])"), end.calls)
        assertEquals("xs=[1], i=2", end.shown())
    }

    @Test
    fun aCaughtErrorEndsTheCallsMadeInsideTheTry() {
        val trace =
            trace(
                """
                func boom()
                  throw Error("no")
                end
                try
                  boom()
                catch e
                  print(e.message)
                end
                """,
            )

        assertEquals(listOf(""), trace.steps.last().calls)
        assertTrue(trace.steps.any { TraceNote.Caught in it.notes })
    }

    @Test
    fun objectsShowPrivateFieldsAndMethodsAreNamedByClass() {
        val trace =
            trace(
                """
                class Cell
                  private charge = 4
                  func read()
                    return self.charge
                  end
                end
                let c = Cell()
                c.read()
                """,
            )

        assertTrue(trace.steps.any { it.calls.last() == "Cell.read()" })
        assertEquals("c=Cell { charge: 4 }", trace.steps.last().shown())
    }

    @Test
    fun aLongRunKeepsItsFirstStepsAndItsEnd() {
        val trace = trace("let x = 0\nwhile true do\n  x += 1\nend", maxSteps = 10)

        assertTrue(trace.cut)
        assertEquals(11, trace.steps.size)
        assertEquals(ErrorCode.E_STEP_LIMIT, trace.error?.code)
    }

    @Test
    fun aShortRunIsWhole() {
        assertFalse(trace("print(1)").cut)
    }
}
