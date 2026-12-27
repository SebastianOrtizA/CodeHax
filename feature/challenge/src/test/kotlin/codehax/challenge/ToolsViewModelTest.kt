package codehax.challenge

import androidx.compose.ui.text.input.TextFieldValue
import codehax.data.InMemoryProgressStore
import codehax.data.Progress
import codehax.data.SavedChallenge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val DOUBLE = "func double_it(n)\n  return n * 2\nend"

@OptIn(ExperimentalCoroutinesApi::class)
class ToolsViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val store = InMemoryProgressStore()

    private fun model(openedAt: Long) =
        ChallengeViewModel(
            sumTo.challenge,
            sumTo.starter.single().source,
            store,
            SavedChallenge(Progress(openedAt = openedAt)),
            dispatcher = Dispatchers.Unconfined,
            reference = sumTo.reference,
        ).apply { onEvent(ChallengeEvent.Shown) }

    @Test
    fun aToolOlderThanTheChallengeCostsTheFlatPrice() {
        store.saveTool("double_it", DOUBLE)
        val offer =
            model(openedAt = Long.MAX_VALUE)
                .state.value.tools
                .single()
        assertEquals(FLAT_PRICE, offer.price)
    }

    @Test
    fun aToolNewerThanTheChallengeCountsInFull() {
        store.saveTool("double_it", DOUBLE)
        val offer =
            model(openedAt = 1)
                .state.value.tools
                .single()
        assertTrue(offer.full)
        assertEquals(offer.report.pieces, offer.price)
    }

    @Test
    fun theFirstVisitIsRemembered() {
        ChallengeViewModel(sumTo.challenge, "", store, now = { 42 })
        assertEquals(42, store.saved(sumTo.challenge.id).progress.openedAt)
    }

    @Test
    fun anImportedToolRuns() {
        store.saveTool("double_it", DOUBLE)
        val model = model(openedAt = Long.MAX_VALUE)
        model.onEvent(ChallengeEvent.CodeChanged(TextFieldValue("func solve(n)\n  return double_it(n)\nend")))
        model.onEvent(ChallengeEvent.ImportPressed("double_it"))
        assertTrue(
            model.state.value.code.text
                .startsWith("import double_it\n\n"),
        )
        model.onEvent(ChallengeEvent.Run)
        assertEquals(
            emptyList<Any>(),
            model.state.value.verdict
                ?.compileErrors,
        )
    }

    @Test
    fun theFunctionToSaveIsNotTheOneTheChallengeAsksFor() {
        val code = "func solve(n)\n  return half(n)\nend\n\nfunc half(n)\n  if n > 0 then\n    return n / 2\n  end\nend"
        assertEquals(code.substringAfter("end\n\n"), toolSource(code, "solve"))
    }
}
