package codehax.content

import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test

/** What passing the placement test changes. */
class SkippedActTest {
    private val all =
        File("../../content/challenges")
            .walkTopDown()
            .filter { it.name == ChallengeLoader.FILE_NAME }
            .map { ChallengeLoader.parse(it.readText()) }
            .toList()
    private val story = Story.parse(File("../../content/story.json").readText())

    private val skipped = RelayMap.of(all, emptyMap(), setOf(1))
    private val firstOfActTwo = skipped.chapters.first { it.act == 2 }

    @Test
    fun `act one and the first chapter of act two are open, and nothing further`() {
        skipped.chapters
            .filter { it.act == 1 }
            .all { it.open }
            .shouldBeTrue()
        firstOfActTwo.open.shouldBeTrue()
        skipped.chapters
            .filter { it.act == 2 }
            .drop(1)
            .any { it.open }
            .shouldBeFalse()
    }

    @Test
    fun `no stars come with it`() {
        skipped.stars shouldBe 0
    }

    @Test
    fun `the way on is in act two`() {
        skipped.next shouldBe firstOfActTwo.nodes.first()
    }

    @Test
    fun `what opens after a chapter of act one is open too`() {
        skipped.toolkitOpen.shouldBeTrue()
        skipped.side
            .first { it.id == "series" }
            .open
            .shouldBeTrue()
        skipped.side
            .first { it.id == "linked" }
            .open
            .shouldBeFalse()
    }

    @Test
    fun `the story starts from the prologue and keeps the skipped chapters for the log`() {
        story.pending(skipped, emptySet())?.id shouldBe PROLOGUE
        story.pending(skipped, setOf(PROLOGUE)) shouldBe null
        story.unlocked(skipped).any { it.id == "output" }.shouldBeTrue()
    }

    @Test
    fun `a skipped challenge still leads to the one after it`() {
        val first = skipped.nodes.first()
        val solved = RelayMap.of(all, mapOf(first.id to 3), setOf(1))
        (solved.onward(first.id, skipped) as Onward.Play).node.id shouldBe skipped.nodes[1].id
    }
}
