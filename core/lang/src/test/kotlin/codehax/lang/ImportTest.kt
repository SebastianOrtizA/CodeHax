package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class ImportTest {
    private val tools =
        mapOf(
            "twice" to "func twice(n)\n  return n * 2\nend",
            "biggest" to "func biggest(xs)\n  return sort(xs)[len(xs) - 1]\nend",
        )

    private fun run(
        source: String,
        banned: Set<String> = emptySet(),
    ) = Hax.run(source, options = CompileOptions(banned, tools))

    private fun error(
        source: String,
        banned: Set<String> = emptySet(),
    ) = run(source, banned).error!!

    @Test
    fun anImportedToolCanBeCalled() {
        assertEquals("6\n", run("import twice\nprint(twice(3))").output)
    }

    @Test
    fun importingTwiceBringsItInOnce() {
        assertEquals("6\n", run("import twice\nimport twice\nprint(twice(3))").output)
    }

    @Test
    fun aMissingToolIsReportedWithTheNearestName() {
        val error = error("import twise\nprint(1)")
        assertEquals(ErrorCode.E_UNKNOWN_TOOL, error.code)
        assertEquals("twice", error.args["suggestion"])
        assertEquals(1, error.span.line)
    }

    @Test
    fun withoutAnImportTheToolIsNotThere() {
        assertEquals(ErrorCode.E_UNDEFINED_VAR, error("print(twice(3))").code)
    }

    @Test
    fun aToolUsingABannedBuiltinIsRefusedAtTheImport() {
        val error = error("import biggest\nprint(1)", banned = setOf("sort"))
        assertEquals(ErrorCode.E_TOOL_BANNED, error.code)
        assertEquals(mapOf("name" to "biggest", "builtin" to "sort"), error.args)
        assertEquals("", error.span.file)
    }

    @Test
    fun aNameTheProgramAlsoUsesIsReportedInTheProgram() {
        val error = error("import twice\nfunc twice(n)\n  return n\nend")
        assertEquals(ErrorCode.E_ALREADY_DECLARED, error.code)
        assertEquals("", error.span.file)
    }

    @Test
    fun importInsideABlockIsRefused() {
        assertEquals(ErrorCode.E_IMPORT_NOT_TOP_LEVEL, error("if true then\n  import twice\nend").code)
    }
}
