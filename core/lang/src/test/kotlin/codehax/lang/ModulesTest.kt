package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class ModulesTest {
    private fun files(vararg sources: Pair<String, String>) =
        sources.map { SourceFile(it.first, it.second.trimIndent()) }

    private fun errors(vararg sources: Pair<String, String>) =
        Hax.compile(files(*sources)).errors.map { "${it.span.file}:${it.code}" }

    private val storage =
        "storage.hax" to
            """
            module storage
            private let items = []
            func save(item)
              push(items, clean(item))
              return len(items)
            end
            private func clean(item)
              return trim(item)
            end
            """

    @Test
    fun aFileImportsWhatItUsesFromAModule() {
        val main = "main.hax" to "import storage\nprint(save(\" a \"))"
        val result = Hax.run(files(storage, main))
        assertEquals(null, result.error)
        assertEquals("1\n", result.output)
    }

    @Test
    fun withoutTheImportTheNameIsNotThere() {
        assertEquals(listOf("main.hax:E_NOT_IMPORTED"), errors(storage, "main.hax" to "print(save(\"a\"))"))
    }

    @Test
    fun privateNamesStayInTheirModule() {
        assertEquals(
            listOf("main.hax:E_PRIVATE_NAME", "main.hax:E_PRIVATE_NAME"),
            errors(storage, "main.hax" to "import storage\nclean(\"a\")\nprint(items)"),
        )
    }

    @Test
    fun typesAreHiddenToo() {
        val shapes = "shapes.hax" to "module shapes\ninterface Shape\nend\nclass Base\nend"
        assertEquals(
            listOf("main.hax:E_NOT_IMPORTED", "main.hax:E_NOT_IMPORTED"),
            errors(shapes, "main.hax" to "class A implements Shape\nend\nclass B extends Base\nend"),
        )
        assertEquals(listOf("main.hax:E_NOT_IMPORTED"), errors(shapes, "main.hax" to "func f(s: Shape)\nend"))
        assertEquals(emptyList(), errors(shapes, "main.hax" to "import shapes\nfunc f(s: Shape)\nend"))
    }

    @Test
    fun filesWithoutAModuleLineAreSharedAsBefore() {
        val helper = "helper.hax" to "func twice(n)\n  return n * 2\nend"
        val uses = "a.hax" to "module a\nfunc four()\n  return twice(2)\nend"
        assertEquals(emptyList(), errors(helper, uses, "main.hax" to "import a\nprint(four(), twice(1))"))
    }

    @Test
    fun aLocalNameOfTheSameSpellingIsItsOwn() {
        assertEquals(emptyList(), errors(storage, "main.hax" to "func f(save)\n  return save\nend"))
    }

    @Test
    fun theModuleLineComesFirstAndPrivateNeedsIt() {
        assertEquals(listOf("a.hax:E_MODULE_NOT_FIRST"), errors("a.hax" to "let x = 1\nmodule a"))
        assertEquals(listOf("a.hax:E_PRIVATE_OUTSIDE_MODULE"), errors("a.hax" to "private func f()\nend"))
        assertEquals(listOf("a.hax:E_PRIVATE_OUTSIDE_MODULE"), errors("a.hax" to "module a\nprivate print(1)"))
    }

    @Test
    fun twoModulesCannotShareAName() {
        assertEquals(listOf("b.hax:E_ALREADY_DECLARED"), errors("a.hax" to "module m", "b.hax" to "module m"))
    }

    @Test
    fun anUnknownImportSuggestsTheModule() {
        val error = Hax.compile(files(storage, "main.hax" to "import storge")).errors.single()
        assertEquals(ErrorCode.E_UNKNOWN_TOOL, error.code)
        assertEquals("storage", error.args["suggestion"])
    }

    @Test
    fun theGamesOwnScriptsNeedNoImportButSeeNoSecrets() {
        fun check(script: String) =
            Hax
                .compile(files(storage, "<test>" to script), CompileOptions(hostFiles = setOf("<test>")))
                .errors
                .map { it.code }
        assertEquals(emptyList(), check("save(\"a\")"))
        assertEquals(listOf(ErrorCode.E_PRIVATE_NAME), check("clean(\"a\")"))
    }
}
