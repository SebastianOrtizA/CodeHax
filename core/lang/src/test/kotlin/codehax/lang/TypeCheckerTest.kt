package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class TypeCheckerTest {
    private val shapes =
        """
        interface Sensor
          func read(): number
        end
        class Fake implements Sensor
          value: number = 1
          func read(): number return self.value end
          func reset() self.value = 0 end
        end
        class Other end
        """.trimIndent()

    private fun errors(source: String) = Hax.compile("$shapes\n${source.trimIndent()}").errors

    private fun accepts(source: String) = assertEquals(emptyList(), errors(source), source)

    private fun rejects(
        source: String,
        code: ErrorCode = ErrorCode.E_WRONG_TYPE,
    ) = assertEquals(listOf(code), errors(source).map { it.code }, source)

    @Test
    fun unannotatedCodeIsNotTyped() {
        accepts("let x = 1\nx = \"a\"\nprint(x + 1)")
        accepts("func f(a) return a.anything() end")
        accepts("let s = Fake()\ns = Other()\ns.whatever()")
    }

    @Test
    fun variablesAndFields() {
        accepts("let x: number = 1\nx += 2\nx = nil")
        rejects("let x: number = \"a\"")
        rejects("let x: number = 1\nx = \"a\"")
        rejects("let x: text = \"a\"\nx += 1")
        rejects("class A\n  n: number = true\nend")
        rejects("class A\n  n: number\n  func f() self.n = \"a\" end\nend")
        rejects("let f = Fake()\nlet g: Fake = f\ng.value = \"a\"")
        rejects("let x: number = 1\nfunc f() x = \"a\" end")
    }

    @Test
    fun argumentsAndReturns() {
        val f = "func twice(n: number): number return n * 2 end\n"
        accepts(f + "let y: number = twice(2)")
        rejects(f + "twice(\"a\")")
        rejects(f + "let y: text = twice(2)")
        rejects("func f(): text return 1 end")
        rejects("class A\n  init(n: number) end\nend\nA(\"x\")")
        rejects("class A\n  func f(n: text) end\n  func g() self.f(1) end\nend")
        rejects("let f = fn(n: number) return n end\nfunc g(): number\n  let h = fn(s: text) -> s\n  return \"a\"\nend")
        accepts("func g(): number\n  let h = fn(s) return \"text\" end\n  return 1\nend")
    }

    @Test
    fun listsAndMaps() {
        accepts("let xs: list<number> = [1, 2]\npush(xs, 3)\nfor x in xs do\n  let n: number = x\nend")
        accepts(
            "let all: list<Sensor> = [Fake()]\nlet m: map<text, number> = {\"a\": 1}\nlet n: list<list<number>> = []",
        )
        rejects("let xs: list<number> = [1, \"a\"]")
        rejects("let xs: list<number> = [1]\npush(xs, \"a\")")
        rejects("let xs: list<number> = [1]\nxs[0] = \"a\"")
        rejects("let all: list<Sensor> = [Fake(), Other()]")
        rejects("let m: map<text, number> = {\"a\": \"b\"}")
        rejects("let m: map<text, number> = {}\nprint(m[1])")
        rejects("let xs: list<text> = [\"a\"]\nfor x in xs do\n  let n: number = x\nend")
    }

    @Test
    fun aLoopVariableThatIsReassignedLosesItsInferredType() {
        accepts("for c in \"ab\" do\n  c = 1\n  let n: number = c\nend")
    }

    @Test
    fun interfacesLimitWhatCanBeUsed() {
        accepts("func f(s: Sensor): number return s.read() end\nf(Fake())")
        rejects("func f(s: Sensor) s.reset() end", ErrorCode.E_NO_SUCH_MEMBER)
        rejects("func f(s: Sensor) print(s.value) end", ErrorCode.E_NO_SUCH_MEMBER)
        rejects("func f(s: Sensor) s.read(1) end", ErrorCode.E_WRONG_ARG_COUNT)
        rejects("func f(s: Sensor) end\nf(Other())")
        rejects("func f(s: Sensor) let x: Fake = s end")
        rejects("class A\n  private s: Sensor\n  func f() self.s.reset() end\nend", ErrorCode.E_NO_SUCH_MEMBER)
    }

    @Test
    fun classesAcceptSubclasses() {
        accepts("class Sub extends Fake end\nlet a: Fake = Sub()\nlet b: Sensor = Sub()")
        rejects("class Sub extends Fake end\nlet a: Sub = Fake()")
        accepts("class Bad extends Error end\nlet e: Error = Bad(\"x\")\nprint(e.message, Bad(\"y\").kind)")
        rejects("Fake().missing()", ErrorCode.E_NO_SUCH_MEMBER)
    }

    @Test
    fun aMethodMayUseWhatSubclassesProvide() {
        accepts(
            "class Base\n  func run() return self.hook() end\nend\nclass Impl extends Base\n  func hook() return 1 end\nend",
        )
    }

    @Test
    fun overridesAndImplementationsMustAgree() {
        rejects("class Bad implements Sensor\n  func read(): text return \"\" end\nend", ErrorCode.E_SIGNATURE_MISMATCH)
        accepts("class Loose implements Sensor\n  func read() return 1 end\nend")
        val base = "class A\n  func f(s: Sensor): Sensor return s end\nend\n"
        accepts(base + "class B extends A\n  func f(s: Sensor): Fake return Fake() end\nend")
        rejects(base + "class B extends A\n  func f(s: Fake): Sensor return s end\nend", ErrorCode.E_SIGNATURE_MISMATCH)
    }

    @Test
    fun badAnnotations() {
        rejects("let x: Nope = 1", ErrorCode.E_UNKNOWN_TYPE)
        rejects("func f(a: list<Nope>) end", ErrorCode.E_UNKNOWN_TYPE)
        rejects("let x: number<text> = 1", ErrorCode.E_TYPE_ARGUMENTS)
        rejects("let x: map<text> = {}", ErrorCode.E_TYPE_ARGUMENTS)
        accepts("let x: any = 1\nlet f: function = print")
    }

    @Test
    fun nothingRunsWhenTypesAreWrong() {
        val result = Hax.run("print(1)\nlet x: number = \"a\"")
        assertEquals(ErrorCode.E_WRONG_TYPE, result.error?.code)
        assertEquals("", result.output)
    }
}
