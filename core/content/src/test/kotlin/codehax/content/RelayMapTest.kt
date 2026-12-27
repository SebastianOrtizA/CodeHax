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
        all.all { Curriculum.position(it.chapter) >= 0 }.shouldBeTrue()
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

    @Test
    fun `a solved challenge leads to the next one, in a chapter not started yet`() {
        val next = first(4).onward(inOrder[3], first(3)) as Onward.Play
        next.node.id shouldBe inOrder[4]
        next.newChapter shouldBe true
        // Within a chapter with something solved already, the chapter is not new.
        (first(6).onward(inOrder[5], first(5)) as Onward.Play).newChapter shouldBe false
    }

    @Test
    fun `with nothing after it, a challenge leads back to one skipped before`() {
        val solved = map(inOrder[0], inOrder[1], inOrder[2], "act3_lsp_square_trap")
        (solved.onward("act3_lsp_square_trap", solved) as Onward.Play).node.id shouldBe inOrder[3]
    }

    // A side track that opens once "strings" is passed, played on a map that stands "strings" in for its chapter.
    private val track = all.filter { it.chapter == "series" }.sortedBy { it.order }
    private val functions = all.first { it.id == "act1_sum_to" }.copy(id = "functions", chapter = "functions")
    private val later = functions.copy(id = "grids", chapter = "grids")

    private fun withTrack(vararg solved: String) =
        RelayMap.of(listOf(functions, later) + track, solved.associateWith { 3 })

    @Test
    fun `a side track opens once its chapter is passed`() {
        withTrack().side.single().shut shouldBe true
        withTrack("functions")
            .side
            .single()
            .nodes
            .all { it.open } shouldBe true
    }

    @Test
    fun `side missions add stars and leave the main path alone`() {
        val before = withTrack("functions")
        val after = withTrack("functions", track[0].id)
        after.next?.id shouldBe later.id
        after.stars shouldBe before.stars + 3
        after.nodes.map { it.id } shouldContainExactly listOf("functions", later.id)
        withTrack("functions", later.id).complete shouldBe true
        after.changesSince(before) shouldBe MapChanges(solved = listOf(track[0].id))
    }

    @Test
    fun `a side mission leads on within its track, then to the map`() {
        val one = withTrack("functions", track[0].id)
        (one.onward(track[0].id, withTrack("functions")) as Onward.Play).node.id shouldBe track[1].id
        val all = withTrack("functions", *track.map { it.id }.toTypedArray())
        all.onward(track.last().id, all) shouldBe Onward.Map
    }

    @Test
    fun `a lesson comes before the first challenge of a side track`() {
        withTrack("functions").lessonBefore(track[0].id, setOf("series")) shouldBe "series"
    }

    @Test
    fun `finishing an act or the whole map leads to the map`() {
        first(2).onward(inOrder[1], first(1)) shouldBe Onward.Celebrate
        first(8).onward(inOrder[7], first(7)) shouldBe Onward.Celebrate
        // Replaying once everything is solved has nothing to lead to.
        first(8).onward(inOrder[7], first(8)) shouldBe Onward.Map
    }
}
