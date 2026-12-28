package codehax.challenge

import codehax.content.ChallengeLoader
import codehax.content.Curriculum
import codehax.design.WORDS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WordsTest {
    private val all =
        File("../../content/challenges")
            .walk()
            .filter { it.name == "challenge.json" }
            .map { ChallengeLoader.load(requireNotNull(it.parentFile)) }
            .toList()

    private val names = WORDS.map { it.text }.toSet()

    // `record` and `enum` are words only where they declare a type.
    private val notDeclaring = Regex("""(?m)(?<!^)\b(record|enum)\b|^(record|enum)\b(?!\s+[A-Za-z_])""")

    private fun wordsIn(code: String) =
        Regex("""[A-Za-z_]+""")
            .findAll(code.replace(Regex(""""[^"]*"|#.*"""), "").replace(notDeclaring, ""))
            .map { it.value }
            .filter { it in names }
            .toSet()

    @Test
    fun everyChallengeCanBeSolvedWithWordsAlreadyOffered() {
        assertTrue(all.isNotEmpty())
        all.forEach { loaded ->
            val offered = learned(loaded.challenge).map { it.text }.toSet()
            // What the starter already shows needs no key.
            val shown = loaded.starter.flatMap { wordsIn(it.source) }.toSet()
            val needed = (loaded.reference + loaded.referenceTests).flatMap { wordsIn(it.source) }.toSet()
            assertEquals(loaded.challenge.id, emptySet<String>(), needed - offered - shown)
        }
    }

    @Test
    fun everyWordBelongsToAChapterOfTheMap() {
        assertEquals(emptyList<String>(), WORDS.map { it.chapter }.filterNot { it in Curriculum.chapters })
    }

    @Test
    fun wordsNotTaughtYetStayOffTheBar() {
        val loops = all.first { it.challenge.chapter == "loops" }.challenge
        val words = barWords(loops)
        assertEquals(listOf("for", "while", "if", "let", "return"), words.take(5))
        assertFalse("class" in words)
        assertFalse("test" in words)
    }
}
