package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class MultiFileTest {
    private fun files(vararg sources: Pair<String, String>) = sources.map { SourceFile(it.first, it.second) }

    private val shape = "Shape.hax" to "interface Shape\n  func area(): number\nend"
    private val square =
        "Square.hax" to
            "class Square implements Shape\n  side = 2\n  func area(): number return self.side ** 2 end\nend"

    private fun where(vararg sources: Pair<String, String>): List<String> =
        Hax.compile(files(*sources)).errors.map { "${it.code} ${it.span.file}:${it.span.line}" }

    @Test
    fun filesFormOneProgram() {
        val main = "main.hax" to "func show(s: Shape) print(s.area()) end\nshow(Square())"
        val result = Hax.run(files(shape, square, main))
        assertEquals(null, result.error)
        assertEquals("4\n", result.output)
    }

    @Test
    fun declarationsWorkInAnyOrderButVariablesDoNot() {
        assertEquals("4\n", Hax.run(files("main.hax" to "print(Square().area())", square, shape)).output)
        assertEquals("1\n", Hax.run(files("a.hax" to "let x = 1", "b.hax" to "print(x)")).output)
        assertEquals(
            listOf("E_UNDEFINED_VAR a.hax:1"),
            where("a.hax" to "print(x)", "b.hax" to "let x = 1"),
        )
    }

    @Test
    fun errorsNameTheirFileAndComeInFileOrder() {
        assertEquals(
            listOf("E_UNDEFINED_VAR a.hax:3", "E_UNDEFINED_VAR b.hax:1"),
            where("a.hax" to "\n\nprint(one)", "b.hax" to "print(two)"),
        )
        assertEquals(
            listOf("E_WRONG_TYPE b.hax:1"),
            where("a.hax" to "let x: number = 1", "b.hax" to "x = \"a\""),
        )
        assertEquals(listOf("E_ALREADY_DECLARED b.hax:1"), where("a.hax" to "class A end", "b.hax" to "class A end"))
        assertEquals(
            listOf("E_UNTERMINATED_STRING b.hax:2"),
            where("a.hax" to "print(1)", "b.hax" to "\nprint(\"x)").take(1),
        )
    }

    @Test
    fun aBlockCannotBeLeftOpenForTheNextFile() {
        assertEquals(listOf("E_MISSING_END a.hax:1"), where("a.hax" to "if true then", "b.hax" to "end").take(1))
    }

    @Test
    fun runtimeErrorsNameTheirFile() {
        val error = Hax.run(files("lib.hax" to "func f() return 1 / 0 end", "main.hax" to "f()")).error!!
        assertEquals("lib.hax", error.span.file)
    }

    @Test
    fun testsCanLiveInTheirOwnFile() {
        val tests = "tests.hax" to "test \"area\"\n  expect(Square().area()).toBe(4)\nend"
        assertEquals(true, Hax.test(files(shape, square, tests)).passed)
    }
}
