package codehax.content

import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test

/** The optional mission that closes an act. */
class BossTest {
    private val all =
        File("../../content/challenges")
            .walkTopDown()
            .filter { it.name == ChallengeLoader.FILE_NAME }
            .map { ChallengeLoader.parse(it.readText()) }
            .toList()
    private val fresh = RelayMap.of(all, emptyMap())
    private val actOne = fresh.nodes.filter { it.challenge.act == 1 }.associate { it.id to 3 }
    private val passed = RelayMap.of(all, actOne)
    private val boss = passed.boss(1)!!.nodes.single()

    @Test
    fun `it stays off the main path`() {
        fresh.nodes.any { Curriculum.boss(it.challenge.chapter) != null }.shouldBeFalse()
        fresh.bosses.map { it.id } shouldBe Curriculum.bosses.map { it.id }
    }

    @Test
    fun `it opens together with the next act`() {
        fresh.boss(1)!!.open.shouldBeFalse()
        boss.open.shouldBeTrue()
        passed.boss(2)!!.open.shouldBeFalse()
        passed
            .changesSince(fresh)
            .unlocked
            .contains(boss.id)
            .shouldBeTrue()
    }

    @Test
    fun `it holds nothing back and is never the way on`() {
        passed.chapters
            .first { it.act == 2 }
            .open
            .shouldBeTrue()
        passed.next!!.challenge.act shouldBe 2
    }

    @Test
    fun `solving it restores its region and adds stars`() {
        val solved = RelayMap.of(all, actOne + (boss.id to 2))
        solved.stars shouldBe passed.stars + 2
        solved.changesSince(passed).restoredRegion shouldBe 1
        solved.changesSince(passed).clearedAct shouldBe null
        solved.onward(boss.id, passed) shouldBe Onward.Region
    }

    @Test
    fun `passing the placement test opens the first one`() {
        RelayMap
            .of(all, emptyMap(), setOf(1))
            .boss(1)!!
            .open
            .shouldBeTrue()
    }

    @Test
    fun `tools and keys treat it as the end of its act`() {
        Curriculum.position("boss_basics") shouldBe Curriculum.position("recursion")
    }
}
