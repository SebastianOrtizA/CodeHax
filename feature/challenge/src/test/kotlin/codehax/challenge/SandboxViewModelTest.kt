package codehax.challenge

import androidx.compose.ui.text.input.TextFieldValue
import codehax.data.InMemoryProgressStore
import codehax.data.InMemorySandboxStore
import codehax.data.PROGRAM_MAIN
import codehax.data.ProgramFile
import codehax.lang.Hax
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SandboxViewModelTest {
    private val store = InMemorySandboxStore()
    private val tools = InMemoryProgressStore()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun model() = SandboxViewModel(store, tools, Dispatchers.Unconfined)

    private fun SandboxViewModel.open(vararg files: ProgramFile) =
        apply { onEvent(SandboxEvent.Create("test", files.toList())) }

    private fun SandboxViewModel.program(code: String) = open(ProgramFile(PROGRAM_MAIN, code))

    private fun SandboxViewModel.edit(event: ChallengeEvent) = onEvent(SandboxEvent.Editor(event))

    private fun SandboxViewModel.type(code: String) = edit(ChallengeEvent.CodeChanged(TextFieldValue(code)))

    private val SandboxViewModel.editor get() = state.value.editor!!

    @Test
    fun everyExampleRunsInBothLanguages() {
        for (example in SandboxExample.entries) {
            for (spanish in listOf(false, true)) {
                val model = model().open(*example.files(spanish).toTypedArray())
                val compiled = Hax.compile(model.editor.sources)
                assertEquals("$example", emptyList<Any>(), compiled.errors)
                assertNull("$example", Hax.execute(compiled.program).error)
            }
        }
    }

    @Test
    fun runningShowsWhatTheProgramPrints() {
        val model = model().program("print(\"hi\")")
        model.edit(ChallengeEvent.Run)
        assertEquals(
            "hi\n",
            model.state.value.run!!
                .output,
        )
        assertEquals(
            false,
            model.state.value.run!!
                .failed,
        )
        assertTrue(model.state.value.outputShown)
    }

    @Test
    fun changingTheCodeClearsTheResultAndIsSaved() =
        runTest {
            val model = model().program("print(1)")
            model.edit(ChallengeEvent.Run)
            model.type("print(2)")
            assertNull(model.state.value.run)
            assertEquals(
                "print(2)",
                store
                    .loadProgram(model.state.value.id!!)!!
                    .files
                    .single()
                    .content,
            )
        }

    @Test
    fun aProgramThatCannotStartShowsItsErrorInTheCode() {
        val model = model().program("print(nothing)")
        model.edit(ChallengeEvent.Run)
        assertNull(model.state.value.run)
        assertEquals(false, model.state.value.outputShown)
        assertEquals(
            1,
            model.editor.errorHere!!
                .span.line,
        )
    }

    @Test
    fun anEndlessLoopIsStoppedAndKeepsWhatItPrinted() {
        val model = model().program("print(1)\nwhile true do\nend")
        model.edit(ChallengeEvent.Run)
        val run = model.state.value.run!!
        assertTrue(run.failed)
        assertEquals("1\n", run.output)
    }

    @Test
    fun anErrorInAnotherFileOpensIt() {
        val model =
            model().open(ProgramFile("A.hax", "func f()\n  return missing\nend"), ProgramFile(PROGRAM_MAIN, "f()"))
        model.edit(ChallengeEvent.Run)
        assertEquals("A.hax", model.editor.file)
    }

    @Test
    fun aNewFileRunsBeforeTheMainOne() {
        val model = model().program("print(x)")
        model.onEvent(SandboxEvent.AddFile("Values"))
        model.type("let x = 7")
        assertEquals(listOf("Values.hax", PROGRAM_MAIN), model.editor.files.map { it.name })
        model.edit(ChallengeEvent.Run)
        assertEquals(
            "7\n",
            model.state.value.run!!
                .output,
        )
    }

    @Test
    fun theMainFileStaysAndNamesCannotBeTaken() {
        val model = model().program("")
        model.onEvent(SandboxEvent.AddFile("Cell"))
        model.onEvent(SandboxEvent.AddFile("cell.hax"))
        model.onEvent(SandboxEvent.AddFile("a b"))
        model.onEvent(SandboxEvent.DeleteFile(PROGRAM_MAIN))
        model.onEvent(SandboxEvent.RenameFile(PROGRAM_MAIN, "other"))
        assertEquals(listOf("Cell.hax", PROGRAM_MAIN), model.editor.files.map { it.name })
        model.onEvent(SandboxEvent.RenameFile("Cell.hax", "Node"))
        assertEquals("Node.hax", model.editor.file)
        model.onEvent(SandboxEvent.DeleteFile("Node.hax"))
        assertEquals(PROGRAM_MAIN, model.editor.file)
        assertEquals(1, model.editor.files.size)
    }

    @Test
    fun aSavedToolCanBeImported() {
        tools.saveTool("twice", "func twice(n)\n  return n * 2\nend")
        val model = model().program("import twice\nprint(twice(4))")
        model.edit(ChallengeEvent.Run)
        assertEquals(
            "8\n",
            model.state.value.run!!
                .output,
        )
    }

    @Test
    fun programsAreListedCopiedAndDeleted() {
        val model = model().program("print(1)")
        val id = model.state.value.id!!
        model.onEvent(SandboxEvent.Close)
        model.onEvent(SandboxEvent.Copy(id, "twin"))
        assertEquals(
            listOf("twin", "test"),
            model.state.value.programs!!
                .map { it.name },
        )
        model.onEvent(SandboxEvent.Delete(id))
        assertEquals(
            listOf("twin"),
            model.state.value.programs!!
                .map { it.name },
        )
    }
}
