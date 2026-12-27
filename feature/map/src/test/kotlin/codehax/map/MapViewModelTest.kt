package codehax.map

import codehax.content.ChallengeLoader
import codehax.content.MapChanges
import codehax.data.InMemoryProgressStore
import codehax.data.Progress
import codehax.data.ProgressStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

// A fixed set of the real challenges, so that new content does not move the map under these tests.
private val FIXTURES =
    setOf(
        "act1_sum_to",
        "act1_count_vowels",
        "act2_battery_cell",
        "act3_refactor_relay_report",
        "act3_tdd_leap_year",
        "act3_ocp_shape_relay",
        "act3_review_shape_smell",
        "act3_lsp_square_trap",
    )

internal val CHALLENGES =
    File("../../content/challenges")
        .walkTopDown()
        .filter { it.name == ChallengeLoader.FILE_NAME }
        .map { ChallengeLoader.parse(it.readText()) }
        .filter { it.id in FIXTURES }
        .toList()

@OptIn(ExperimentalCoroutinesApi::class)
class MapViewModelTest {
    private val store = InMemoryProgressStore()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private fun solve(id: String) = store.update(id) { Progress(bestStars = 3) }

    private fun shown(model: MapViewModel): MapUiState {
        model.onEvent(MapEvent.Shown)
        return model.state.value
    }

    @Test
    fun aSideTrackThatOpensIsNewsUntilItIsSeen() {
        solve("act1_sum_to")
        solve("act1_count_vowels")
        val model = MapViewModel(WITH_SIDE, store)
        assertTrue(shown(model).newTracks.isEmpty())
        solve("functions")
        assertEquals(listOf("series", "binary"), shown(model).newTracks)
        // Still news on the next visit, until the player has been shown.
        assertEquals(listOf("series", "binary"), shown(model).newTracks)
        model.onEvent(MapEvent.TracksSeen)
        assertTrue(
            model.state.value.newTracks
                .isEmpty(),
        )
    }

    @Test
    fun solvingABossMissionRestoresItsRegion() {
        solve("act1_sum_to")
        solve("act1_count_vowels")
        val model = MapViewModel(WITH_BOSS, store)
        shown(model)
        solve("act1_boss_night_watch")
        assertEquals(Moment.RegionRestored(1), shown(model).moment)
    }

    @Test
    fun theFirstLookAnimatesNothing() {
        solve("act1_sum_to")
        val state = shown(MapViewModel(CHALLENGES, store))
        assertEquals(3, state.map?.stars)
        assertEquals(MapChanges(), state.changes)
        assertNull(state.moment)
    }

    @Test
    fun comingBackAfterFinishingAnActCelebratesIt() {
        solve("act1_sum_to")
        val model = MapViewModel(CHALLENGES, store)
        shown(model)
        solve("act1_count_vowels")
        val state = shown(model)
        assertEquals(listOf("act2_battery_cell"), state.changes.unlocked)
        assertEquals(Moment.ActUnlocked(1), state.moment)

        model.onEvent(MapEvent.MomentClosed)
        model.onEvent(MapEvent.Animated)
        assertEquals(MapChanges(), shown(model).changes)
        assertNull(model.state.value.moment)
    }

    @Test
    fun theLastChallengeRestoresTheRelay() {
        val last = "act3_lsp_square_trap"
        CHALLENGES.filter { it.id != last }.forEach { solve(it.id) }
        val model = MapViewModel(CHALLENGES, store)
        shown(model)
        solve(last)
        assertEquals(Moment.Restored, shown(model).moment)
    }

    @Test
    fun progressThatCannotBeReadCanBeTriedAgain() {
        var broken = true
        val flaky =
            object : ProgressStore by store {
                override suspend fun loadProgress(): Map<String, Progress> {
                    check(!broken) { "no database" }
                    return store.loadProgress()
                }
            }
        val model = MapViewModel(CHALLENGES, flaky)
        assertTrue(shown(model).failed)
        broken = false
        val state = shown(model)
        assertTrue(!state.failed && state.map != null)
    }
}
