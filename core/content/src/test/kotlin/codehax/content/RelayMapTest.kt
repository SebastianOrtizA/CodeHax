package codehax.content

import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test

class RelayMapTest {
    private val all =
        File("../../content/challenges")
            .walkTopDown()
            .filter { it.name == ChallengeLoader.FILE_NAME }
            .map { ChallengeLoader.parse(it.readText()) }
            .toList()

    // The unlock rules are checked on a fixed set, so that new content does not move them.
    private fun map(vararg solved: String) = RelayMap.of(all.filter { it.id in inOrder }, solved.associateWith { 3 })

    private val inOrder =
        listOf(
            "act1_sum_to",
            "act1_count_vowels",
            "act2_battery_cell",
            "act3_refactor_relay_report",
            "act3_tdd_leap_year",
            "act3_ocp_shape_relay",
            "act3_review_shape_smell",
            "act3_lsp_square_trap",
        )

    private fun first(count: Int) = map(*inOrder.take(count).toTypedArray())

    @Test
    fun `challenges are on the map in curriculum order`() {
        map().nodes.map { it.id } shouldContainExactly inOrder
        all.all { it.chapter in Curriculum.chapters }.shouldBeTrue()
    }

    @Test
    fun `the game starts with output, variables and conditionals`() {
        val chapters = RelayMap.of(all, emptyMap()).chapters
        val opening = listOf("output", "variables", "conditionals", "loops")
        chapters
            .take(opening.size)
            .map { it.id } shouldContainExactly opening
        val first = chapters.first().nodes
        first[0].id shouldBe "act1_hello_relay"
    }

    @Test
    fun `a lesson comes first only until it is opened or something in its chapter is solved`() {
        val id = inOrder.first()
        val chapter = map().chapters.first().id
        map().lessonBefore(id, setOf(chapter)) shouldBe chapter
        map().lessonBefore(id, emptySet()) shouldBe null
        map(id).lessonBefore(id, setOf(chapter)) shouldBe null
    }

    @Test
    fun `a new player can only play the first chapter`() {
        map().nodes.filter { it.open }.map { it.id } shouldContainExactly listOf("act1_sum_to")
        map().blocker()?.second?.id shouldBe "strings"
    }

    @Test
    fun `a chapter of two needs both solved to open the next`() {
        // 70% of 2 rounds up to 2.
        first(5).blocker()?.first?.id shouldBe "open_closed"
        first(6).blocker()?.first?.missing shouldBe 1
        first(7).blocker() shouldBe null
    }

    @Test
    fun `a chapter with nothing to play is shut until a challenge before it opens it`() {
        map().chapters.map { it.shut }.take(2) shouldContainExactly listOf(false, true)
        val unlocked = first(1).changesSince(map()).unlocked
        first(1).opening(unlocked) shouldBe setOf("strings")
        first(1).opening(emptyList()) shouldBe emptySet()
    }

    @Test
    fun `a chapter already playable is not opening`() {
        map("act3_lsp_square_trap").opening(listOf("act1_count_vowels")) shouldBe emptySet()
    }

    @Test
    fun `a challenge solved out of order stays playable`() {
        val node = map("act3_lsp_square_trap").node("act3_lsp_square_trap")
        node?.open shouldBe true
    }

    @Test
    fun `finishing an act is reported once the next one opens`() {
        first(2).changesSince(first(1)) shouldBe
            MapChanges(solved = listOf("act1_count_vowels"), unlocked = listOf("act2_battery_cell"), clearedAct = 1)
        first(4).changesSince(first(3)).clearedAct shouldBe null
        first(3).changesSince(first(3)) shouldBe MapChanges()
    }

    @Test
    fun `solving the last challenge restores the relay`() {
        val changes = first(8).changesSince(first(7))
        changes.restored shouldBe true
        changes.clearedAct shouldBe null
        first(8).next shouldBe null
    }
}
