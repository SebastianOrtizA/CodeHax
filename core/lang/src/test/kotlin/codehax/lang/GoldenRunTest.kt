package codehax.lang

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Golden tests: every `*.hax` in `src/test/resources/golden/run` is run.
 *  - `name.out`: the exact output the program prints.
 *  - `name.err`: the first error, as `CODE line:col`. Without `name.out` no output is checked.
 */
class GoldenRunTest {
    private val dir = File(javaClass.getResource("/golden/run")?.toURI() ?: fail("golden/run resources not found"))

    @Test
    fun goldenFiles() {
        val cases = dir.listFiles { f -> f.extension == "hax" }.orEmpty().sortedBy { it.name }
        assertTrue(cases.size >= 5, "expected several golden cases, found ${cases.size}")
        for (hax in cases) {
            val result = Hax.run(hax.readText())
            val expectedOut = File(dir, hax.nameWithoutExtension + ".out")
            val expectedErr = File(dir, hax.nameWithoutExtension + ".err")
            if (expectedErr.exists()) {
                val actual = result.error?.let { "${it.code} ${it.span.line}:${it.span.col}" }
                assertEquals(expectedErr.readText().trim(), actual, "${hax.name}: error")
            } else {
                assertEquals(null, result.error, "${hax.name}: unexpected error")
            }
            if (expectedOut.exists()) {
                assertEquals(expectedOut.readText(), result.output, "${hax.name}: output")
            }
        }
    }
}
