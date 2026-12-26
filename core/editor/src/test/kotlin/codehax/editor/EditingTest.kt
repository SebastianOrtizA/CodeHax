package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class EditingTest {
    private fun spans(code: String) = highlight(code).map { code.substring(it.start, it.end) to it.kind }

    @Test
    fun coloursKeywordsNumbersAndComments() {
        assertEquals(
            listOf("let" to SpanKind.KEYWORD, "10" to SpanKind.NUMBER, "# for later" to SpanKind.COMMENT),
            spans("let total2 = 10 # for later"),
        )
    }

    @Test
    fun keepsWordsInsideAnOpenTextTogether() {
        assertEquals(listOf("\"if 1 #" to SpanKind.TEXT), spans("\"if 1 #"))
    }

    @Test
    fun insertReplacesTheSelection() {
        val result = TextFieldValue("a b c", TextRange(3, 2)).insert("end")
        assertEquals("a end c", result.text)
        assertEquals(TextRange(5), result.selection)
    }

    @Test
    fun undoAndRedo() {
        val history = EditorHistory()
        val one = TextFieldValue("a")
        val two = TextFieldValue("ab")
        history.record(one, two)
        assertEquals(one, history.undo(two))
        assertEquals(two, history.redo(one))
        assertFalse(history.canRedo)
    }

    @Test
    fun cursorMovesAreNotRemembered() {
        val history = EditorHistory()
        history.record(TextFieldValue("a"), TextFieldValue("a", TextRange(1)))
        assertFalse(history.canUndo)
    }
}
