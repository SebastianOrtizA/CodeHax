package codehax.analysis

import codehax.lang.Hax
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordsAndEnumsTest {
    private val source =
        """
        enum Signal
          RED
          GREEN
        end

        record Lamp
          signal: Signal
          watts: number
        end

        class Panel
          private lamps: list<Lamp> = []

          func add(watts: number)
            push(self.lamps, Lamp(Signal.RED, watts))
          end
        end
        """.trimIndent()

    private val program = Hax.compile(source).program

    @Test
    fun theDesignShowsRecordsAndEnums() {
        val design = Design.of(program)
        assertEquals(listOf(DesignKind.ENUM, DesignKind.RECORD, DesignKind.CLASS), design.types.map { it.kind })
        assertEquals(
            listOf("RED", "GREEN"),
            design.types
                .first()
                .members
                .map { it.name },
        )
        val links = design.links.map { "${it.from} ${it.kind} ${it.to}" }
        assertEquals(listOf("Lamp USES Signal", "Panel USES Lamp"), links)
    }

    @Test
    fun aRecordIsAValueSoItsFieldsAndCreationBreakNoRule() {
        assertTrue(RuleEngine.check(program, "noPublicFields").isEmpty())
        assertTrue(RuleEngine.check(program, "noConstructionInClasses").isEmpty())
    }

    @Test
    fun aRecordCanBeATool() {
        val report = ToolCheck.check("record Pair\n  left\n  right\nend")
        assertEquals("Pair(left, right)", report.signature)
        assertTrue(report.ok)
    }
}
