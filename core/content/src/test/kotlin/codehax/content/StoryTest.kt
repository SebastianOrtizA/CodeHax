package codehax.content

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test

class StoryTest {
    private val story = Story.parse(File("../../content/story.json").readText())
    private val challenges =
        File("../../content/challenges")
            .walkTopDown()
            .filter { it.name == ChallengeLoader.FILE_NAME }
            .map { ChallengeLoader.parse(it.readText()) }
            .toList()

    private fun map(vararg chapters: String) =
        RelayMap.of(challenges, challenges.filter { it.chapter in chapters }.associate { it.id to 3 })

    @Test
    fun `there is a transmission for the start and for every chapter, in order`() {
        story.transmissions.map { it.id } shouldContainExactly listOf(PROLOGUE) + Curriculum.chapters
    }

    @Test
    fun `a new player gets the prologue, once`() {
        story.pending(map(), emptySet())?.id shouldBe PROLOGUE
        story.pending(map(), setOf(PROLOGUE)).shouldBeNull()
    }

    @Test
    fun `passing a chapter brings its transmission`() {
        story.pending(map("output"), setOf(PROLOGUE))?.id shouldBe "output"
        story.pending(map("output"), setOf(PROLOGUE, "output")).shouldBeNull()
    }

    @Test
    fun `a chapter one short of passing brings nothing`() {
        val output = challenges.filter { it.chapter == "output" }.sortedBy { it.order }
        val enough = (output.size * 70 + 99) / 100
        val short = RelayMap.of(challenges, output.take(enough - 1).associate { it.id to 1 })
        story.pending(short, setOf(PROLOGUE)).shouldBeNull()
    }

    @Test
    fun `somebody far ahead gets only the latest one`() {
        val far = map("output", "variables", "conditionals")
        story.pending(far, emptySet())?.id shouldBe "conditionals"
        story.pending(far, setOf("conditionals")).shouldBeNull()
        story.unlocked(far).map { it.id } shouldContainExactly
            listOf(PROLOGUE, "output", "variables", "conditionals")
    }

    @Test
    fun `the next transmission waits on the first chapter not passed`() {
        story.next(map("output"))?.id shouldBe "variables"
        story.next(map(*Curriculum.chapters.toTypedArray())).shouldBeNull()
    }

    @Test
    fun `solving the last challenge brings the ending`() {
        story.pending(map(*Curriculum.chapters.toTypedArray()), emptySet())?.id shouldBe "code_review"
    }
}
