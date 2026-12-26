package codehax.lang

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Random token soup must never crash the host: every outcome is either a clean run or a
 * [HaxError]. The seed is fixed so a failure is reproducible.
 */
class FuzzTest {
    private val vocabulary =
        listOf(
            "let",
            "func",
            "return",
            "if",
            "then",
            "elif",
            "else",
            "end",
            "while",
            "do",
            "for",
            "in",
            "from",
            "to",
            "step",
            "repeat",
            "times",
            "break",
            "continue",
            "and",
            "or",
            "not",
            "true",
            "false",
            "nil",
            "a",
            "b",
            "c",
            "f",
            "print",
            "len",
            "push",
            "range",
            "sort",
            "1",
            "0",
            "2.5",
            "\"s\"",
            "\"\"",
            "+",
            "-",
            "*",
            "/",
            "//",
            "%",
            "**",
            "==",
            "!=",
            "<",
            ">",
            "<=",
            ">=",
            "=",
            "+=",
            "-=",
            "(",
            ")",
            "[",
            "]",
            "{",
            "}",
            ",",
            ":",
            ".",
            "\n",
            "\n",
            " ",
            "#",
            "\"",
            "@",
            "class",
            "fn",
            "->",
            "try",
            "catch",
            "finally",
            "throw",
            "Error",
            "map",
            "e",
        )

    private fun randomSource(random: Random): String =
        (0 until random.nextInt(1, 40)).joinToString(" ") { vocabulary.random(random) }

    @Test
    fun parserNeverThrows() {
        val random = Random(1234)
        repeat(5_000) {
            val source = randomSource(random)
            try {
                Hax.compile(source)
            } catch (e: Throwable) {
                throw AssertionError("compile threw on <$source>", e)
            }
        }
    }

    @Test
    fun runningNeverThrowsAndAlwaysTerminates() {
        val random = Random(99)
        val limits = RunLimits(maxSteps = 5_000, timeoutMs = 300, maxCallDepth = 64)
        var ran = 0
        repeat(1_500) {
            val source = randomSource(random)
            val compiled = Hax.compile(source)
            if (compiled.ok) {
                ran++
                try {
                    Hax.execute(compiled.program, limits = limits)
                } catch (e: Throwable) {
                    throw AssertionError("execute threw on <$source>", e)
                }
            }
        }
        // Random soup is mostly invalid; make sure the interesting path was exercised too.
        assertTrue(ran > 0, "no random program compiled, the fuzz test proves nothing")
    }

    @Test
    fun mutatedValidProgramsNeverThrow() {
        val base =
            """
            func solve(xs)
              let total = 0
              for x in xs do
                if x % 2 == 0 then total += x else total -= 1 end
              end
              return total
            end
            print(solve([1, 2, 3, 4]))
            """.trimIndent()
        val random = Random(7)
        val limits = RunLimits(maxSteps = 5_000, timeoutMs = 300)
        repeat(1_000) {
            val chars = base.toCharArray()
            repeat(random.nextInt(1, 4)) {
                chars[random.nextInt(chars.size)] = " (),+-=*\n\"1a#"[random.nextInt(13)]
            }
            val source = String(chars)
            try {
                Hax.run(source, limits)
            } catch (e: Throwable) {
                throw AssertionError("run threw on <$source>", e)
            }
        }
    }
}
