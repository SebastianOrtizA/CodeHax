package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class RecordsAndEnumsTest {
    private fun out(source: String): String {
        val result = Hax.run(source.trimIndent())
        assertEquals(null, result.error, "unexpected error")
        return result.output
    }

    private fun code(source: String): ErrorCode =
        Hax.run(source.trimIndent()).error?.code ?: throw AssertionError("expected an error")

    private val point =
        """
        record Point
          x: number
          y: number
          func moved(dx: number): Point
            return Point(self.x + dx, self.y)
          end
        end
        """.trimIndent()

    private val color =
        """
        enum Color
          RED
          GREEN, BLUE
        end
        """.trimIndent()

    @Test
    fun recordsTakeTheirFieldsInOrderAndCompareByThem() {
        val source = "$point\nlet a = Point(1, 2)\nlet b = a.moved(3)\nprint(a, b.x, a == Point(1, 2), a == b)"
        assertEquals("Point(x: 1, y: 2) 4 true false\n", out(source))
    }

    @Test
    fun objectsOfAClassStillCompareByIdentity() {
        assertEquals("false\n", out("class Cell\nend\nprint(Cell() == Cell())"))
    }

    @Test
    fun aListFindsAnEqualRecord() {
        assertEquals("true\n", out("$point\nprint(contains([Point(1, 2)], Point(1, 2)))"))
    }

    @Test
    fun recordsCanImplementAnInterface() {
        val source =
            """
            interface Shape
              func area(): number
            end
            record Square implements Shape
              side: number
              func area(): number return self.side * self.side end
            end
            let shape: Shape = Square(3)
            print(shape.area())
            """
        assertEquals("9\n", out(source))
    }

    @Test
    fun recordFieldsCannotBeChanged() {
        assertEquals(ErrorCode.E_RECORD_IMMUTABLE, code("$point\nlet a = Point(1, 2)\na.x = 5"))
        assertEquals(
            ErrorCode.E_RECORD_IMMUTABLE,
            code("$point\nlet a: Point = Point(1, 2)\nif false then a.x += 1 end"),
        )
        val inside = "record Cell\n  charge\n  func drain()\n    self.charge = 0\n  end\nend"
        assertEquals(ErrorCode.E_RECORD_IMMUTABLE, code(inside))
    }

    @Test
    fun whatARecordCannotHave() {
        val reasons =
            mapOf(
                "record A\n  x = 1\nend" to "default",
                "record A\n  private x\nend" to "private",
                "record A\n  init()\n  end\nend" to "init",
                "class B\nend\nrecord A extends B\n  x\nend" to "extends",
            )
        for ((source, reason) in reasons) {
            val errors = Hax.compile(source).errors
            assertEquals(listOf(ErrorCode.E_NOT_IN_RECORD), errors.map { it.code }, source)
            assertEquals(reason, errors.single().args["reason"])
        }
    }

    @Test
    fun aClassCannotExtendARecord() {
        assertEquals(ErrorCode.E_NOT_A_CLASS, code("$point\nclass Dot extends Point\nend"))
    }

    @Test
    fun recordArgumentsAreCounted() {
        assertEquals(ErrorCode.E_WRONG_ARG_COUNT, code("$point\nPoint(1)"))
        assertEquals(ErrorCode.E_WRONG_ARG_COUNT, code("$point\nlet make = Point\nmake(1)"))
        assertEquals(ErrorCode.E_WRONG_TYPE, code("$point\nPoint(1, \"2\")"))
    }

    @Test
    fun enumValuesAreNamedAndListed() {
        val source =
            """
            let c = Color.GREEN
            print(c, c.name, type(c), c == Color.GREEN, c == Color.RED)
            print(Color.values)
            let next: map<Color, Color> = {Color.RED: Color.GREEN}
            print(next[Color.RED], has(next, c))
            """.trimIndent()
        val expected =
            "Color.GREEN GREEN Color true false\n[Color.RED, Color.GREEN, Color.BLUE]\nColor.GREEN false\n"
        assertEquals(expected, out("$color\n$source"))
    }

    @Test
    fun anEnumIsVisibleBeforeItIsDeclared() {
        val source = "func first(): Color return Color.RED end\nprint(first())\n$color"
        assertEquals("Color.RED\n", out(source))
    }

    @Test
    fun enumMistakesAreFoundBeforeRunning() {
        assertEquals(ErrorCode.E_NO_SUCH_MEMBER, code("$color\nif false then print(Color.PINK) end"))
        assertEquals(ErrorCode.E_NO_SUCH_MEMBER, code("$color\nlet c: Color = Color.RED\nif false then c.size end"))
        assertEquals(ErrorCode.E_CANNOT_INSTANTIATE, code("$color\nif false then Color() end"))
        assertEquals(ErrorCode.E_WRONG_TYPE, code("$color\nlet c: Color = \"RED\""))
        assertEquals(ErrorCode.E_ALREADY_DECLARED, code("enum A\n  X\n  X\nend"))
        assertEquals(ErrorCode.E_ALREADY_DECLARED, code("enum A\n  values\nend"))
        assertEquals(ErrorCode.E_ENUM_WITHOUT_VALUES, code("enum A\nend"))
        assertEquals(ErrorCode.E_CANNOT_ASSIGN_MEMBER, code("$color\nColor.RED = 1"))
    }

    @Test
    fun declarationsInsideABlockAreRefused() {
        assertEquals(ErrorCode.E_CLASS_NOT_TOP_LEVEL, code("if true then\n  enum A\n    X\n  end\nend"))
        assertEquals(ErrorCode.E_CLASS_NOT_TOP_LEVEL, code("if true then\n  record A\n    x\n  end\nend"))
    }

    @Test
    fun recordAndEnumAreStillOrdinaryNames() {
        val source =
            """
            class Journal
              func record(line)
                print(line)
              end
            end
            let enum = 2
            enum += 1
            Journal().record(enum)
            let show = fn(record)
              print(record)
            end
            show(4)
            """
        assertEquals("3\n4\n", out(source))
    }

    @Test
    fun aDeclarationInsideBracketsKeepsTheLinesAroundIt() {
        val source = "$color\nprint(map(Color.values, fn(c) -> c.name))"
        assertEquals("[\"RED\", \"GREEN\", \"BLUE\"]\n", out(source))
    }
}
