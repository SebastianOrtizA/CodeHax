package codehax.editor

import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlocksTest {
    private val program =
        """
        # Add the cells
        func charge(n, limit)
          let total = 0
          for i from 1 to n do
            if i % 4 == 0 then
              continue
            end
            total += i
          end
          return total
        end
        """.trimIndent()

    private val blocks = blocksOf(program, "charge")!!

    private fun at(line: Int) = TextFieldValue(program).onLine(line)

    private fun gaps(code: String) = blocksOf(code)!!.first().gaps.map { it.text }

    @Test
    fun eachLineIsABlockAtItsDepth() {
        assertEquals(listOf(0, 0, 1, 1, 2, 3, 2, 2, 1, 1, 0), blocks.map { it.depth })
        assertEquals(BlockKind.NOTE, blocks[0].kind)
        assertEquals(BlockKind.HEAD, blocks[1].kind)
        assertEquals(10, blocks[1].last)
        assertEquals(BlockKind.END, blocks[6].kind)
        assertEquals(4, blocks[6].owner)
    }

    @Test
    fun theFunctionTheTestsCallStays() {
        assertTrue(blocks[1].fixed)
        assertTrue(blocks.last().fixed)
        assertTrue(blocks[1].gaps.isEmpty())
        assertFalse(blocks[2].fixed)
    }

    @Test
    fun gapsAreWhatCanChange() {
        assertEquals(listOf("total", "0"), gaps("let total = 0"))
        assertEquals(listOf("i", "1", "n", "2"), blocksOf("for i from 1 to n step 2 do\nend")!![0].gaps.map { it.text })
        assertEquals(listOf("x", "cells"), blocksOf("for x in cells do\nend")!![0].gaps.map { it.text })
        assertEquals(listOf("a == \"then\""), blocksOf("if a == \"then\" then\nend")!![0].gaps.map { it.text })
        assertEquals(listOf("\"a = b\", n"), gaps("print(\"a = b\", n)"))
        assertEquals(listOf("push(rows, row)"), gaps("push(rows, row)"))
        assertEquals(listOf("m[\"a\"]", "1"), gaps("m[\"a\"] += 1"))
        assertEquals(listOf("", ""), gaps("let ▢ = ▢"))
        assertEquals(emptyList<String>(), gaps("return"))
    }

    @Test
    fun aCommentAfterCodeIsKeptOutOfItsGaps() {
        val block = blocksOf("return 0 # none yet")!![0]
        assertEquals(listOf("0"), block.gaps.map { it.text })
        assertEquals("return # none yet", block.words)
    }

    @Test
    fun endsThatDoNotMatchGiveNoBlocks() {
        assertNull(blocksOf("if a then"))
        assertNull(blocksOf("end"))
        assertNull(blocksOf("else"))
    }

    @Test
    fun aHalfTypedGapKeepsTheBlocksButCannotBeRead() {
        val code = "if total + then\nend"
        assertEquals(2, blocksOf(code)!!.size)
        assertFalse(readable(code))
        assertTrue(readable("if ▢ then\nend\nlet ▢ = ▢"))
    }

    @Test
    fun quotesAndBracketsStillBeingTypedStayInTheirGap() {
        assertEquals(listOf("\"hi"), gaps("print(\"hi)"))
        assertEquals(listOf("len("), gaps("print(len()"))
        assertEquals(listOf("x == \"a"), gaps("if x == \"a then\nend"))
        assertEquals(listOf("len("), gaps("while len( do\nend"))
        assertEquals(listOf("("), gaps("repeat ( times\nend"))
        assertEquals(listOf("c", "\"ab"), gaps("for c in \"ab do\nend"))
        assertEquals(listOf("i", "(1", "n"), gaps("for i from (1 to n do\nend"))
    }

    @Test
    fun aBlockGoesUnderTheCursorOrInsideAnOpening() {
        assertEquals("    break", at(3).addBlock("break").text.split('\n')[4])
        assertEquals("  break", at(2).addBlock("break").text.split('\n')[3])
        // After an `end`, outside what it closed.
        assertEquals("    break", at(6).addBlock("break").text.split('\n')[7])
        val added = at(9).addBlock("if")
        assertEquals(
            "  if ▢ then\n  end",
            added.text
                .split('\n')
                .subList(10, 12)
                .joinToString("\n"),
        )
        // The next one goes inside it.
        assertEquals("    break", added.addBlock("break").text.split('\n')[11])
    }

    @Test
    fun movingSwapsWholeBlocksAndStopsAtTheEdges() {
        val moved = at(7).moveBlock(7, down = false).text.split('\n')
        assertEquals("    total += i", moved[4])
        assertEquals("    if i % 4 == 0 then", moved[5])
        assertEquals(4, at(7).moveBlock(7, down = false).cursorLine)
        assertEquals(5, at(4).moveBlock(4, down = true).cursorLine)
        assertEquals(program, at(5).moveBlock(5, down = false).text)
        assertEquals(program, at(7).moveBlock(7, down = true).text)
        assertEquals(program, at(1).moveBlock(1, down = false, fixed = "charge").text)
    }

    @Test
    fun deletingTakesWhatIsInside() {
        val left = at(3).deleteBlock(3)
        assertEquals(
            "# Add the cells\nfunc charge(n, limit)\n  let total = 0\n  return total\nend",
            left.text,
        )
        assertEquals(2, left.cursorLine)
    }

    @Test
    fun branchesGoInOrderAndAreTakenOutWithWhatIsUnderThem() {
        val code = "if a then\n  print(1)\nend"
        val both =
            TextFieldValue(code)
                .addBlockBranch(0, Branch.ELSE)
                .addBlock("break")
                .addBlockBranch(0, Branch.ELIF)
        assertEquals("if a then\n  print(1)\nelif ▢ then\nelse\n  break\nend", both.text)
        assertEquals("if a then\n  print(1)\nelif ▢ then\nend", both.deleteBlock(3).text)
    }

    @Test
    fun emptyingAGapLeavesABlank() {
        val value = TextFieldValue("let total = 0")
        val gap = blocksOf(value.text)!![0].gaps[1]
        assertEquals("let total = ▢", value.fill(gap, " ").text)
        assertEquals("let total = n + 1", value.fill(gap, "n + 1").text)
    }
}
