package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordsAndEnumsTest {
    private val types = "enum Signal\n  RED, GREEN\n  AMBER\nend\nrecord Lamp\n  watts: number\nend\n"

    private fun names(typed: String): List<String> {
        val code = TextFieldValue(types + typed, TextRange(types.length + typed.length))
        return completion(code)?.suggestions?.map { it.label }.orEmpty()
    }

    @Test
    fun anEnumOffersItsValuesAndIsNotCalled() {
        assertEquals(listOf("values", "RED", "GREEN", "AMBER"), names("print(Signal."))
        assertEquals(listOf("Signal"), names("Sig"))
    }

    @Test
    fun aRecordIsCreatedLikeAClassAndShowsItsFields() {
        assertEquals(listOf("Lamp()"), names("Lam"))
        assertEquals(listOf("watts"), names("let lamp = Lamp(3)\nlamp."))
    }

    @Test
    fun declarationsOpenABlockButTheWordsAloneDoNot() {
        assertTrue(opensBlock("record Lamp"))
        assertTrue(opensBlock("  enum Signal"))
        assertFalse(opensBlock("record(line)"))
        assertFalse(opensBlock("enum = 2"))
    }

    @Test
    fun theWordsAreColouredOnlyWhenTheyDeclare() {
        val keywords = { code: String ->
            highlight(code).filter { it.kind == SpanKind.KEYWORD }.map { code.substring(it.start, it.end) }
        }
        assertEquals(listOf("record", "end"), keywords("record Lamp\nend"))
        assertEquals(listOf("let"), keywords("let record = enum"))
    }
}
