package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompletionTest {
    /** `|` marks the cursor. */
    private fun at(code: String) = TextFieldValue(code.replace("|", ""), TextRange(code.indexOf('|')))

    private fun names(
        code: String,
        others: List<String> = emptyList(),
        words: List<String> = emptyList(),
        builtins: List<String> = emptyList(),
    ) = completion(at(code), others, words, builtins)?.suggestions?.map { it.label }.orEmpty()

    private val cell =
        """
        class Cell
          private charge: number
          label = "a"

          init(charge: number)
            self.charge = charge
          end

          func level(): number
            return self.charge
          end

          func drain(amount: number)
            self.charge -= amount
          end
        end

        """.trimIndent()

    @Test
    fun theProgramsOwnNamesComeBeforeWordsAndBuiltins() {
        val code = "func strongest(signals)\n  let strength = 0\n  return str|\nend"
        assertEquals(
            listOf("strength", "strongest()", "strip()"),
            names(code, words = listOf("if"), builtins = listOf("str", "strip", "sum")),
        )
    }

    @Test
    fun parametersAndLoopVariablesAreNames() {
        assertEquals(listOf("signals", "signal"), names("func f(signals)\n  for signal in sig|"))
    }

    @Test
    fun aWordOfTheLanguageIsOffered() {
        val found = completion(at("ret|"), words = listOf("return"))
        assertEquals(listOf(Suggestion("return", keyword = true)), found?.suggestions)
        assertEquals("ret", found?.typed)
    }

    @Test
    fun selfSeesPrivateMembersToo() {
        val code = cell.replace("return self.charge", "return self.|")
        assertEquals(listOf("charge", "label", "level()", "drain()"), names(code))
    }

    @Test
    fun anObjectShowsItsPublicMembers() {
        assertEquals(listOf("label", "level()", "drain()"), names(cell + "let c = Cell(3)\nc.|"))
        assertEquals(listOf("level()", "label"), names(cell + "cell.l|").sortedDescending())
    }

    @Test
    fun membersComeFromOtherFilesAndTheParentClass() {
        val parent = "class Store\n  func save(item)\n  end\nend"
        val child = "class Journal extends Store\n  func count()\n  end\nend"
        assertEquals(listOf("count()", "save()"), names("let j = Journal()\nj.|", listOf(parent, child)))
    }

    @Test
    fun anInterfaceListsItsMethods() {
        val shape = "interface Shape\n  func area(): number\nend\n"
        assertEquals(listOf("area()"), names(shape + "func total(shape: Shape)\n  return shape.|\nend"))
    }

    @Test
    fun genericAndPrivateDeclarationsAreRead() {
        val found = names("class Stack<T>\n  func top()\n  end\nend\nprivate func first<T>(items)\nend\nfir|")
        assertTrue(found.toString(), "first()" in found)
    }

    @Test
    fun aCaughtErrorHasAMessage() {
        assertEquals(listOf("message"), names("try\ncatch e\n  print(e.|)\nend"))
    }

    @Test
    fun expectOffersItsMatchers() {
        assertEquals(listOf("toBe()", "toBeNear()", "toContain()", "toThrow()"), names("expect(f(1)).to|"))
    }

    @Test
    fun nothingIsOfferedInTextsCommentsOrTheMiddleOfAName() {
        val variables = "let signal = 1\n"
        assertNull(completion(at(variables + "print(\"sig|")))
        assertNull(completion(at(variables + "# sig|")))
        assertNull(completion(at(variables + "sig|nal")))
        assertNull(completion(at(variables + "signal|")))
        assertNull(completion(at(variables + "|")))
        assertNull(completion(at("let x = 1.|")))
    }

    @Test
    fun aWholeNameOffersNothingLonger() {
        assertNull(completion(at("let n = 1\nlet net = 2\nreturn n|"), words = listOf("not")))
    }

    @Test
    fun theCursorGoesInsideTheBracketsOfACallThatTakesSomething() {
        val drain = at("cell.dr|").complete("dr", Suggestion("drain", call = true, takesArguments = true))
        assertEquals("cell.drain()", drain.text)
        assertEquals("cell.drain(".length, drain.selection.min)
        val level = at("cell.le|").complete("le", Suggestion("level", call = true))
        assertEquals(level.text.length, level.selection.min)
    }

    @Test
    fun bracketsThatAreThereAreNotDoubled() {
        assertEquals("cell.level()", at("cell.le|()").complete("le", Suggestion("level", call = true)).text)
    }
}
