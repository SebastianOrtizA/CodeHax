package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TemplatesTest {
    /** `|` marks the cursor. */
    private fun at(code: String) = TextFieldValue(code.replace("|", ""), TextRange(code.indexOf('|')))

    private fun TextFieldValue.selected() = text.substring(selection.min, selection.max)

    @Test
    fun aBlockKeepsTheIndentAndSelectsTheFirstBlank() {
        val result = at("func f()\n  |\nend").addWord("if", template = true)
        assertEquals("func f()\n  if ▢ then\n    ▢\n  end\nend", result.text)
        assertEquals("▢", result.selected())
        assertEquals(result.text.indexOf('▢'), result.selection.min)
    }

    @Test
    fun aBlockAfterAnOpeningLineGoesInsideIt() {
        val result = at("func f()|\nend").addWord("while", template = true)
        assertEquals("func f()\n  while ▢ do\n    ▢\n  end\nend", result.text)
    }

    @Test
    fun aBlockDoesNotRunIntoTheLineAfterIt() {
        val result = at("  |return 1").addWord("if", template = true)
        assertEquals("  if ▢ then\n    ▢\n  end\n  return 1", result.text)
    }

    @Test
    fun withoutTemplatesOnlyTheWordGoesIn() {
        assertEquals("if ", at("|").addWord("if", template = false).text)
        assertEquals("self.", at("|").addWord("self", template = true).text)
    }

    @Test
    fun nextGoesRound() {
        val first = at("|").addWord("let", template = true)
        val second = first.nextBlank()
        assertEquals(8, second.selection.min)
        assertEquals(first.selection, second.nextBlank().selection)
    }

    @Test
    fun aTapBesideABlankSelectsIt() {
        val before = at("|let ▢ = 1")
        assertEquals("▢", at("let ▢| = 1").snapToBlank(before).selected())
        val selected = before.copy(selection = TextRange(4, 5))
        assertEquals("", at("let ▢| = 1").snapToBlank(selected).selected())
    }

    @Test
    fun blanksInCommentsDoNotStopARun() {
        assertNull(blankLine("# fill ▢\nlet a = 1"))
        assertEquals(2, blankLine("let a = 1\ntest \"▢\""))
    }

    @Test
    fun elifGoesBeforeElse() {
        val one = at("if a then\n  x()|\nend").addBranch(Branch.ELSE, template = true)
        assertEquals("if a then\n  x()\nelse\n  ▢\nend", one.text)
        val two = one.addBranch(Branch.ELIF, template = true)
        assertEquals("if a then\n  x()\nelif ▢ then\n  ▢\nelse\n  ▢\nend", two.text)
        assertEquals(two.text.indexOf('▢'), two.selection.min)
        // A block has one `else` at most.
        assertEquals(two.text, two.addBranch(Branch.ELSE, template = true).text)
    }

    @Test
    fun branchesBelongToTheIfAroundTheCursor() {
        assertNull(ifAround(at("if a then\nend\n|")))
        assertNull(ifAround(at("for i in x do\n  |\nend")))
        assertNotNull(ifAround(at("if a then\n  for i in x do\n    |\n  end\nend")))
        assertNotNull(ifAround(at("interface S\n  func area(): number\nend\nif a then\n  |\nend")))
        assertNull(ifAround(at("# if a then\n|\nend")))
    }

    @Test
    fun branchesWithoutTemplatesLeaveTheCursorReady() {
        val elif = at("if a then\n  |\nend").addBranch(Branch.ELIF, template = false)
        assertEquals("if a then\n  \nelif  then\n  \nend", elif.text)
        assertEquals(elif.text.indexOf(" then", 12), elif.selection.min)
    }
}
