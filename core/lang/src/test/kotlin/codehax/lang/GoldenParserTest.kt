package codehax.lang

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Golden tests: every `*.hax` in `src/test/resources/golden/parser` is parsed.
 *  - `name.hax` + `name.err`: the errors must equal the lines of `name.err` (`CODE line:col`).
 *  - `name.hax` + `name.ast`: must parse cleanly and print exactly the contents of `name.ast`.
 *  - `name.hax` alone: must parse cleanly.
 * Adding a case is just adding files.
 */
class GoldenParserTest {
    private val dir =
        File(javaClass.getResource("/golden/parser")?.toURI() ?: fail("golden/parser resources not found"))

    @Test
    fun goldenFiles() {
        val cases = dir.listFiles { f -> f.extension == "hax" }.orEmpty().sortedBy { it.name }
        assertTrue(cases.isNotEmpty(), "no golden cases found")
        for (hax in cases) {
            val result = Parser.parse(hax.readText())
            val expectedErrors = File(dir, hax.nameWithoutExtension + ".err")
            val expectedAst = File(dir, hax.nameWithoutExtension + ".ast")
            if (expectedErrors.exists()) {
                val actual = result.errors.map { "${it.code} ${it.span.line}:${it.span.col}" }
                assertEquals(expectedErrors.readLines().filter { it.isNotBlank() }, actual, hax.name)
            } else {
                assertTrue(result.ok, "${hax.name}: unexpected errors ${result.errors}")
                if (expectedAst.exists()) {
                    assertEquals(expectedAst.readText().trim(), AstPrinter.print(result.program), hax.name)
                }
            }
        }
    }
}
