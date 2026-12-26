package codehax.judge

import codehax.content.ChallengeLoader
import codehax.content.LoadedChallenge
import codehax.lang.ErrorCode
import codehax.lang.SourceFile
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun sample(name: String): LoadedChallenge =
    ChallengeLoader.load(File("../../content/challenges/act3_solid/$name"))

private fun main(code: String) = listOf(SourceFile("main.hax", code.trimIndent()))

class TddJudgeTest {
    private val loaded = sample("tdd_leap_year")
    private val judge = Judge.of(loaded.challenge, loaded.reference, loaded.mutants)

    @Test
    fun `good tests catch every mutant`() {
        val verdict = judge.submit(loaded.referenceTests)
        assertTrue(verdict.passed)
        assertEquals(5, verdict.cases.count { it.kind == TestKind.MUTANT && it.passed })
        assertTrue(judge.stars(verdict, hintsUsed = 0).solved)
    }

    @Test
    fun `weak tests let mutants through, and are told which kind`() {
        val verdict = judge.submit(loaded.starter)
        val missed = verdict.cases.filter { it.kind == TestKind.MUTANT && !it.passed }
        assertTrue(missed.isNotEmpty())
        assertTrue(missed.all { it.category != null && it.details == null })
        assertFalse(judge.stars(verdict, hintsUsed = 0).solved)
    }

    @Test
    fun `a wrong expectation stops the submit before the mutants`() {
        val verdict = judge.submit(main("test \"wrong\"\n  expect(isLeapYear(1900)).toBe(true)\nend"))
        assertEquals(listOf(TestKind.VISIBLE), verdict.cases.map { it.kind })
        assertEquals(ErrorCode.E_EXPECT_FAILED, verdict.cases.single().errorCode)
    }

    @Test
    fun `code with no tests is not run`() {
        assertEquals(
            ErrorCode.E_NO_TESTS,
            judge
                .run(main("let x = 1"))
                .compileErrors
                .single()
                .code,
        )
    }

    @Test
    fun `a player cannot replace expect`() {
        val verdict = judge.run(main("func expect(x)\nend\ntest \"t\"\n  expect(1)\nend"))
        assertFalse(verdict.compileErrors.isEmpty())
    }
}

class ContractTest {
    private val loaded = sample("lsp_square_trap")
    private val judge = Judge.of(loaded.challenge, loaded.reference)

    @Test
    fun `a subclass that breaks the base promise fails the contract, by name`() {
        val verdict = judge.submit(loaded.starter)
        val cases = verdict.cases.filter { it.kind == TestKind.CONTRACT }
        assertEquals(listOf("Rect" to true, "Square" to false), cases.map { it.category!!.en to it.passed })
        assertTrue(verdict.cases.filter { it.kind != TestKind.CONTRACT }.all { it.passed })
    }

    @Test
    fun `contracts are only checked on submit`() {
        assertTrue(judge.run(loaded.starter).cases.none { it.kind == TestKind.CONTRACT })
        assertTrue(judge.submit(loaded.reference).passed)
    }
}

class RefactorTest {
    private val loaded = sample("refactor_relay_report")
    private val judge = Judge.of(loaded.challenge)

    @Test
    fun `working but tangled code breaks the rules`() {
        val verdict = judge.submit(loaded.starter)
        assertTrue(verdict.cases.all { it.passed })
        assertEquals(listOf(false, false), verdict.rules.map { it.passed })
        assertEquals("6", verdict.rules.first().args["max"])
    }

    @Test
    fun `the size par decides the second star`() {
        val tidy = judge.submit(loaded.reference)
        assertTrue(judge.stars(tidy, hintsUsed = 0).efficient)
        val padded = loaded.reference.single().source + "\nlet a = 1 + 2 + 3 + 4 + 5 + 6 + 7 + 8 + 9 + 10"
        val verdict = judge.submit(listOf(SourceFile("main.hax", padded)))
        val stars = judge.stars(verdict, hintsUsed = 0)
        assertTrue(stars.solved)
        assertFalse(stars.efficient)
    }
}
