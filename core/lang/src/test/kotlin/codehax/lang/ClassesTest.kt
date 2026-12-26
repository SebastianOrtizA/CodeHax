package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClassesTest {
    private fun out(source: String): String {
        val result = Hax.run(source.trimIndent())
        assertEquals(null, result.error, "unexpected error")
        return result.output
    }

    private fun error(source: String): HaxError =
        Hax.run(source.trimIndent()).error ?: throw AssertionError("expected an error")

    private fun code(source: String) = error(source).code

    private val counter =
        """
        class Counter
          private count = 0
          func add()
            self.count += 1
            return self
          end
          func value() return self.count end
        end
        """.trimIndent()

    @Test
    fun objectsKeepTheirOwnState() {
        val source = "$counter\nlet a = Counter()\nlet b = Counter()\na.add().add()\nprint(a.value(), b.value())"
        assertEquals("2 0\n", out(source))
    }

    @Test
    fun initReceivesTheArguments() {
        val source =
            """
            class Point
              x: number
              y: number
              init(x: number, y: number)
                self.x = x
                self.y = y
              end
            end
            let p = Point(1, 2)
            p.x += 10
            print(p.x, p.y, p)
            print([p], type(p), type(Point), Point)
            """
        assertEquals("11 2 Point(x: 11, y: 2)\n[Point(x: 11, y: 2)] Point class <class Point>\n", out(source))
    }

    @Test
    fun fieldDefaultsAreFreshForEveryObject() {
        val source =
            """
            class Bag
              items: list<text> = []
              private names: map<text, list<number>>
              func put(x) push(self.items, x) end
            end
            let a = Bag()
            let b = Bag()
            a.put("x")
            print(a.items, b.items)
            """
        assertEquals("[\"x\"] []\n", out(source))
    }

    @Test
    fun classesAndFunctionsCanBeUsedBeforeTheyAreDeclared() {
        val source =
            """
            print(make().name())
            func make() return Dog() end
            class Dog extends Animal
              func name() return "dog" end
            end
            class Animal end
            """
        assertEquals("dog\n", out(source))
    }

    @Test
    fun inheritanceOverridingAndSuper() {
        val source =
            """
            class Logger
              prefix: text
              init(prefix) self.prefix = prefix end
              func log(msg) print(self.prefix, self.format(msg)) end
              func format(msg) return msg end
            end
            class Timed extends Logger
              func format(msg) return "[t] " + msg end
            end
            class Loud extends Timed
              volume: number
              init(prefix, volume)
                super.init(prefix + "!")
                self.volume = volume
              end
              func format(msg) return upper(super.format(msg)) end
            end
            Timed(">").log("a")
            Loud(">", 3).log("b")
            """
        assertEquals("> [t] a\n>! [T] B\n", out(source))
    }

    @Test
    fun methodsAreValuesThatRememberTheirObject() {
        val source =
            """
            class Doubler
              factor = 2
              func apply(x) return x * self.factor end
              func all(xs) return map(xs, fn(x) -> x * self.factor) end
            end
            let d = Doubler()
            print(map([1, 2], d.apply), d.all([3]))
            """
        assertEquals("[2, 4] [6]\n", out(source))
    }

    @Test
    fun privateMembersAreVisibleOnlyInsideTheirClass() {
        assertEquals(ErrorCode.E_PRIVATE_MEMBER, code("$counter\nprint(Counter().count)"))
        assertEquals(ErrorCode.E_PRIVATE_MEMBER, code("$counter\nlet c = Counter()\nc.count = 5"))
        val inSubclass = "$counter\nclass Sub extends Counter\n  func peek() return self.count end\nend\nSub().peek()"
        assertEquals(ErrorCode.E_PRIVATE_MEMBER, code(inSubclass))
        val method = "class A\n  private func secret() return 1 end\nend\nA().secret()"
        assertEquals(ErrorCode.E_PRIVATE_MEMBER, code(method))
        // Another object of the same class is fine.
        assertEquals(
            "true\n",
            out(
                "$counter\nclass B\n  private v = 1\n  func same(o) return o.v == self.v end\nend\nprint(B().same(B()))",
            ),
        )
    }

    @Test
    fun aParentsPrivateMethodIsNotReplacedByASubclass() {
        val source =
            """
            class A
              private func name() return "a" end
              func show() return self.name() end
            end
            class B extends A
              func name() return "b" end
            end
            print(B().show(), B().name())
            """
        assertEquals("a b\n", out(source))
    }

    @Test
    fun memberMistakesAtRunTime() {
        assertEquals(ErrorCode.E_NO_SUCH_MEMBER, code("$counter\nCounter().missing()"))
        assertEquals(ErrorCode.E_NO_SUCH_MEMBER, code("$counter\nlet c = Counter()\nc.cuont = 1"))
        assertEquals(ErrorCode.E_CANNOT_ASSIGN_MEMBER, code("$counter\nlet c = Counter()\nc.add = 1"))
        assertEquals(ErrorCode.E_WRONG_ARG_COUNT, code("$counter\nCounter().add(1)"))
        assertEquals(ErrorCode.E_WRONG_ARG_COUNT, code("$counter\nlet make = Counter\nmake(1)"))
    }

    @Test
    fun mistakesFoundBeforeRunning() {
        fun check(
            expected: ErrorCode,
            source: String,
        ) {
            val result = Hax.run("print(\"ran\")\n" + source.trimIndent())
            assertEquals(expected, result.error?.code, source)
            assertEquals("", result.output, "nothing should run: $source")
        }
        check(ErrorCode.E_SELF_OUTSIDE_CLASS, "print(self)")
        check(ErrorCode.E_SELF_OUTSIDE_CLASS, "class A\n  x = 1\n  y = self.x\nend")
        check(ErrorCode.E_SELF_OUTSIDE_CLASS, "func f() return super.x() end")
        check(ErrorCode.E_NO_SUPERCLASS, "class A\n  func f() super.f() end\nend")
        check(ErrorCode.E_NO_SUCH_MEMBER, "class A end\nclass B extends A\n  func f() super.f() end\nend")
        check(ErrorCode.E_NOT_A_CLASS, "class B extends Missing end")
        check(ErrorCode.E_NOT_AN_INTERFACE, "class A end\nclass B implements A end")
        check(ErrorCode.E_INHERITANCE_CYCLE, "class A extends B end\nclass B extends A end")
        check(ErrorCode.E_INHERITANCE_CYCLE, "class A extends A end")
        check(ErrorCode.E_ALREADY_DECLARED, "class A end\nfunc A() end")
        check(ErrorCode.E_ALREADY_DECLARED, "class Error end")
        check(ErrorCode.E_ALREADY_DECLARED, "class A\n  x\n  func x() end\nend")
        check(ErrorCode.E_MEMBER_CONFLICT, "class A\n  private x\nend\nclass B extends A\n  x\nend")
        check(ErrorCode.E_MEMBER_CONFLICT, "class E extends Error\n  message\nend")
        check(ErrorCode.E_OVERRIDE_MISMATCH, "class A\n  func f(x) end\nend\nclass B extends A\n  func f() end\nend")
        check(
            ErrorCode.E_OVERRIDE_MISMATCH,
            "class A\n  func f() end\nend\nclass B extends A\n  private func f() end\nend",
        )
        check(ErrorCode.E_CANNOT_INSTANTIATE, "interface S end\nlet s = S()")
        check(ErrorCode.E_WRONG_ARG_COUNT, "class A\n  init(x) end\nend\nlet a = A()")
        check(ErrorCode.E_WRONG_ARG_COUNT, "class E extends Error end\nthrow E()")
        check(ErrorCode.E_RETURN_VALUE_IN_INIT, "class A\n  init() return 1 end\nend")
        check(ErrorCode.E_CLASS_NOT_TOP_LEVEL, "if true then\n  class A end\nend")
        check(ErrorCode.E_UNDEFINED_VAR, "class A\n  x\n  func f() return x end\nend")
    }

    @Test
    fun aBareMemberNameSuggestsSelf() {
        assertEquals("member", error("class A\n  x\n  func f() return x end\nend").args["reason"])
        assertEquals("member", error("class A\n  x\n  func f() x = 1 end\nend").args["reason"])
    }

    @Test
    fun interfacesMustBeFullyImplemented() {
        val shape = "interface Shape\n  func area(): number\n  func scale(k: number)\nend"
        val missing = error("$shape\nclass C implements Shape\n  func area() return 1 end\nend")
        assertEquals(ErrorCode.E_INTERFACE_NOT_IMPLEMENTED, missing.code)
        assertEquals("scale", missing.args["method"])
        val arity = error("$shape\nclass C implements Shape\n  func area() return 1 end\n  func scale() end\nend")
        assertEquals("parameters", arity.args["reason"])
        val hidden =
            error("$shape\nclass C implements Shape\n  private func area() return 1 end\n  func scale(k) end\nend")
        assertEquals("private", hidden.args["reason"])
    }

    @Test
    fun severalInterfacesAndInheritedMethodsCount() {
        val source =
            """
            interface Named
              func name(): text
            end
            interface Sized
              func size(): number
            end
            class Base
              func name() return "box" end
            end
            class Box extends Base implements Named, Sized
              func size() return 3 end
            end
            print(Box().name(), Box().size())
            """
        assertEquals("box 3\n", out(source))
    }

    @Test
    fun customErrorClasses() {
        val source =
            """
            class NotFound extends Error end
            class BadId extends NotFound
              id: number
              init(id)
                super.init("no item " + str(id))
                self.id = id
              end
            end
            try
              throw NotFound("gone")
            catch e
              print(e.kind, e.message, type(e))
            end
            try
              throw BadId(7)
            catch e
              print(e, e.id)
            end
            """
        assertEquals("NotFound gone NotFound\nBadId: no item 7 7\n", out(source))
        val uncaught = error("class Boom extends Error end\nthrow Boom(\"x\")")
        assertEquals(ErrorCode.E_UNCAUGHT, uncaught.code)
        assertEquals("Boom", uncaught.args["kind"])
    }

    @Test
    fun throwingAPlainObjectIsAnError() {
        assertEquals(ErrorCode.E_THROW_NOT_ERROR, code("class A end\nthrow A()"))
    }

    @Test
    fun endlessConstructionHitsTheDepthLimit() {
        assertEquals(ErrorCode.E_RECURSION_DEPTH, code("class Node\n  next = Node()\nend\nNode()"))
        assertEquals(ErrorCode.E_RECURSION_DEPTH, code("class Node\n  init() Node() end\nend\nNode()"))
    }

    @Test
    fun objectsThatPointAtEachOtherCanBePrinted() {
        val source =
            """
            class Node
              a = nil
              b = nil
            end
            let n = Node()
            n.a = n
            n.b = n
            print(n)
            """
        assertEquals("Node(a: Node(a: Node(...), b: Node(...)), b: Node(a: Node(...), b: Node(...)))\n", out(source))
    }

    @Test
    fun annotationsEndingInAngleBracketsKeepTheLineBreak() {
        val source = "func f(): list<list<number>>\n  return [[1]]\nend\nlet x: list<list<number>> = f()\nprint(x)"
        assertEquals("[[1]]\n", out(source))
        assertEquals("false\n", out("print(1 >\n 2)"))
    }

    @Test
    fun parsesClassesAndInterfaces() {
        val parsed =
            Parser.parse(
                "class B extends A implements I\n  private x = 1\n  func f() return super.f() end\nend",
            )
        assertTrue(parsed.ok, parsed.errors.toString())
        assertEquals(
            "(class B extends A implements I (private field x 1) (func f () [(return (call (super f)))]))",
            AstPrinter.print(parsed.program),
        )
        assertEquals(
            "(interface I (f (x)) (g ()))",
            AstPrinter.print(Parser.parse("interface I\n  func f(x: number): text\n  func g()\nend").program),
        )
    }

    @Test
    fun aBadMemberDoesNotHideTheRestOfTheClass() {
        val errors = Parser.parse("class A\n  1 + 1\n  func 5()\n  end\nend\nprint(1)").errors
        assertEquals(listOf(2, 3), errors.map { it.span.line })
    }
}
