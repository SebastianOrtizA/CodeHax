package codehax.content

import codehax.lang.Hax
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test

class CodexTest {
    private val codex = Codex.parse(File("../../content/codex.json").readText())
    private val entries = codex.builtins + codex.principles + codex.patterns

    @Test
    fun `every built-in function is described`() {
        // The first two are listed with the words, Error is a class, and `pause` is described once
        // Act V has a chapter to unlock it.
        val elsewhere = setOf("print", "expect", "Error", "pause")
        codex.builtins.map { it.name } shouldContainExactlyInAnyOrder (Hax.builtinNames - elsewhere).toList()
    }

    @Test
    fun `every entry is unlocked by a chapter of the main path`() {
        entries.map { it.chapter }.filterNot { it in Curriculum.chapters } shouldBe emptyList()
    }

    @Test
    fun `every example runs`() {
        val failed =
            entries.mapNotNull { entry ->
                val compiled = Hax.compile(entry.example)
                val error = compiled.errors.firstOrNull() ?: Hax.execute(compiled.program).error
                error?.let { "${entry.name}: ${it.code} on line ${it.span.line}" }
            }
        failed shouldBe emptyList()
    }
}
