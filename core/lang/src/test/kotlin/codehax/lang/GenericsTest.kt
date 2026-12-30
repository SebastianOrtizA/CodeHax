package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class GenericsTest {
    private fun errors(source: String) = Hax.compile(source.trimIndent()).errors.map { it.code }

    private fun fits(source: String) = assertEquals(emptyList(), errors(source))

    private fun wrong(source: String) = assertEquals(listOf(ErrorCode.E_WRONG_TYPE), errors(source))

    private val stack =
        """
        class Stack<T>
          private items: list<T> = []
          func push_item(x: T)
            push(self.items, x)
          end
          func top(): T
            return self.items[len(self.items) - 1]
          end
        end
        """.trimIndent()

    private val shapes =
        """
        interface Shape
          func area(): number
        end
        class Circle implements Shape
          func area(): number return 3 end
        end
        class Square implements Shape
          func area(): number return 4 end
        end
        """.trimIndent()

    @Test
    fun aGenericClassRunsLikeAnyOther() {
        val source = "$stack\nlet s: Stack<number> = Stack()\ns.push_item(1)\ns.push_item(2)\nprint(s.top())"
        val result = Hax.run(source)
        assertEquals(null, result.error)
        assertEquals("2\n", result.output)
    }

    @Test
    fun theTypeGivenIsHeldTo() {
        wrong("$stack\nlet s: Stack<number> = Stack()\ns.push_item(\"a\")")
        wrong("$stack\nlet s: Stack<number> = Stack()\nlet t: text = s.top()")
        fits("$stack\nlet s: Stack<number> = Stack()\nlet n: number = s.top()")
        // With no type given, anything goes.
        fits("$stack\nlet s = Stack()\ns.push_item(1)\ns.push_item(\"a\")")
        wrong("$stack\nlet s: Stack<number> = Stack()\nlet t: Stack<text> = s")
    }

    @Test
    fun insideItTheTypeIsSomeTypeAndNotAParticularOne() {
        wrong("class Box<T>\n  func get(): T\n    return 1\n  end\nend")
        fits("class Box<T>\n  value: T\n  func get(): T\n    return self.value\n  end\nend")
    }

    @Test
    fun aGenericFunctionWorksOutItsTypesFromTheArguments() {
        val first = "func first<T>(xs: list<T>): T\n  return xs[0]\nend"
        fits("$first\nlet n: number = first([1, 2])")
        wrong("$first\nlet t: text = first([1, 2])")
        val both = "func both<T>(a: T, b: T): list<T>\n  return [a, b]\nend"
        wrong("$both\nboth(1, \"a\")")
        // Two shapes are not the same class, but they are both shapes.
        fits("$shapes\n$both\nlet s: list<Shape> = both(Circle(), Square())")
    }

    @Test
    fun recordsTakeTheirTypesFromTheirFields() {
        val pair = "record Pair<A, B>\n  a: A\n  b: B\nend"
        fits("$pair\nlet p: Pair<number, text> = Pair(1, \"a\")")
        wrong("$pair\nlet p: Pair<number, text> = Pair(1, 2)")
    }

    @Test
    fun aGenericInterfaceIsMetWithTheTypeItWasGiven() {
        val source = "interface Source<T>\n  func next(): T\nend"
        fits("$source\nclass Ones implements Source<number>\n  func next(): number return 1 end\nend")
        assertEquals(
            listOf(ErrorCode.E_SIGNATURE_MISMATCH),
            errors("$source\nclass Ones implements Source<number>\n  func next(): text return \"1\" end\nend"),
        )
        val use =
            "class Ones implements Source<number>\n  func next(): number return 1 end\nend\n" +
                "func take(s: Source<number>): number\n  return s.next()\nend\nlet n: number = take(Ones())"
        fits("$source\n$use")
    }

    @Test
    fun aSubclassCanFixItsParentsType() {
        val numbers = "class Numbers extends Stack<number>\nend"
        wrong("$stack\n$numbers\nNumbers().push_item(\"a\")")
        fits("$stack\n$numbers\nlet s: Stack<number> = Numbers()")
        wrong("$stack\n$numbers\nlet s: Stack<text> = Numbers()")
    }

    @Test
    fun aTypeParameterNeedsAFreeName() {
        assertEquals(listOf(ErrorCode.E_ALREADY_DECLARED), errors("class Box<T, T>\nend"))
        assertEquals(listOf(ErrorCode.E_ALREADY_DECLARED), errors("class Box<number>\nend"))
    }

    @Test
    fun theNumberOfTypesMustMatch() {
        assertEquals(listOf(ErrorCode.E_TYPE_ARGUMENTS), errors("$stack\nlet s: Stack<number, text> = Stack()"))
    }
}
