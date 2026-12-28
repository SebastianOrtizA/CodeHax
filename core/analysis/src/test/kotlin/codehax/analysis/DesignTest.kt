package codehax.analysis

import codehax.lang.Hax
import kotlin.test.Test
import kotlin.test.assertEquals

class DesignTest {
    private val source =
        """
        interface Store
          func save(line: text)
        end

        class MemoryStore implements Store
          lines: list<text> = []

          func save(line: text)
            push(self.lines, line)
          end
        end

        class Journal
          private store: Store = MemoryStore()

          init()
          end
        end

        func make(): Journal
          return Journal()
        end
        """.trimIndent()

    private val program = Hax.compile(source).program
    private val design = Design.of(program)

    @Test
    fun typesKeepTheirMembersInOrder() {
        assertEquals(listOf("Store", "MemoryStore", "Journal"), design.types.map { it.name })
        assertEquals(
            listOf("store", "init"),
            design.types
                .last()
                .members
                .map { it.name },
        )
        assertEquals(listOf("make"), design.functions.map { it.name })
    }

    @Test
    fun linksSayWhatDependsOnWhatAndWhatIsCreated() {
        val links = design.links.map { "${it.from} ${it.kind} ${it.to} ${it.made?.line}" }
        assertEquals(
            listOf(
                "MemoryStore IMPLEMENTS Store null",
                "Journal USES Store null",
                "Journal USES MemoryStore 14",
            ),
            links,
        )
    }

    @Test
    fun brokenRulesPointAtArrowsAndMembers() {
        val made = design.breaks(program, "noConstructionInClasses").single()
        assertEquals("Journal" to "MemoryStore", made.type to made.to)
        assertEquals(14, made.span.line)
        val field = design.breaks(program, "noPublicFields").single()
        assertEquals("MemoryStore" to "lines", field.type to field.member)
        val many = design.breaks(program, "maxMethodsPerClass", mapOf("max" to 0)).single()
        assertEquals("MemoryStore", many.type)
    }

    @Test
    fun rulesAboutTheInsideOfMethodsShowNothing() {
        assertEquals(emptyList(), design.breaks(program, "clearNames"))
    }
}
