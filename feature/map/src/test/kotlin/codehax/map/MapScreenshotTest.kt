package codehax.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import codehax.content.MapChanges
import codehax.content.RelayMap
import codehax.design.CodeHaxTheme
import codehax.design.HomeShell
import codehax.design.HomeTab
import codehax.design.ThemeId
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class MapScreenshotTest {
    private val solvedSoFar = mapOf("act1_sum_to" to 3, "act1_count_vowels" to 2)
    private val fresh = RelayMap.of(CHALLENGES, emptyMap())
    private val partway = RelayMap.of(CHALLENGES, solvedSoFar)
    private val done = RelayMap.of(CHALLENGES, CHALLENGES.associate { it.id to 3 })

    private val actOne = RelayMap.of(CHALLENGES, CHALLENGES.filter { it.act == 1 }.associate { it.id to 3 })

    private val sideSolved =
        listOf("act1_sum_to", "act1_count_vowels", "functions", "side_series_pulse_pattern", "side_binary_into_bits")
    private val side = RelayMap.of(WITH_SIDE, sideSolved.associateWith { 3 })
    private val actsFolded = mapOf("act 1" to false, "act 2" to false, "act 3" to false)

    @Test fun profile() = profile("profile", side, ThemeId.TERMINAL, unread = true)

    @Test fun profileNewPlayer() = profile("profile_new_player", fresh, ThemeId.RELAY, unread = false)

    @Test fun profileLargeSpanish() =
        profile("profile_large_es", actOne, ThemeId.STUDIO, unread = true, spanish = true, fontScale = 2f)

    private fun profile(
        name: String,
        map: RelayMap,
        theme: ThemeId,
        unread: Boolean,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, theme, spanish, fontScale) {
        ProfileScreen(
            map,
            transmissions = if (map.stars == 0) 0 else 11,
            unread = unread,
            tools = 3,
            toolkitNew = unread && map.toolkitOpen,
            onStory = {},
            onToolkit = {},
            theme = theme,
            learned = if (map.stars == 0) 2 else 41,
            words = 71,
            onThemeChange = {},
        )
    }

    @Test fun bar() =
        capture("map_with_bar", ThemeId.TERMINAL, false, 1f) {
            HomeShell(HomeTab.MAP, onSelect = {}, news = true) {
                RelayMapScreen(MapUiState(partway), {}, {}, ThemeId.TERMINAL, {})
            }
        }

    @Test fun sideTracks() = screen("map_side", MapUiState(side), folds = actsFolded)

    @Test fun sideTrackOpened() =
        screen(
            "map_side_opened",
            MapUiState(side),
            lessons = mapOf("series" to true),
            folds = actsFolded + ("track series" to true),
        )

    @Test fun sideTrackLargeSpanish() =
        screen(
            "map_side_large_es",
            MapUiState(side),
            spanish = true,
            fontScale = 2f,
            folds = actsFolded + ("track binary" to true),
        )

    @Test fun sideTracksStudio() = screen("map_side_studio", MapUiState(side), ThemeId.STUDIO, folds = actsFolded)

    @Test fun sideNew() =
        screen(
            "map_side_new",
            MapUiState(side, newTracks = listOf("series", "binary")),
            folds = actsFolded,
        )

    @Test fun sideShut() = screen("map_side_shut", MapUiState(RelayMap.of(WITH_SIDE, emptyMap())), folds = actsFolded)

    @Test fun sideRowsLargeSpanish() =
        capture("map_side_rows_large_es", ThemeId.TERMINAL, true, 2f) {
            Column(Modifier.padding(16.dp)) {
                TrackRow(side.side.first(), open = false, unlock = null, after = "functions", onClick = {})
                TrackRow(side.side.last(), open = false, unlock = 0f, after = "recursion", onClick = {})
                NewTracks(listOf("series", "binary"), onShow = {})
            }
        }

    @Test fun clearedActFolded() = screen("map_act_folded", MapUiState(actOne))

    @Test fun clearedActOpened() = screen("map_act_opened", MapUiState(actOne), folds = mapOf("act 1" to true))

    @Test fun chapterFolded() =
        screen(
            "map_chapter_folded",
            MapUiState(partway),
            folds = mapOf("act 1" to true, "chapter loops" to false),
        )

    @Test fun foldedLargeSpanish() =
        screen(
            "map_act_folded_large_es",
            MapUiState(actOne),
            spanish = true,
            fontScale = 2f,
        )

    @Test fun newPlayer() = screen("map_new", MapUiState(fresh))

    @Test fun lessons() =
        screen(
            "map_lessons",
            MapUiState(partway),
            lessons = mapOf("loops" to false, "encapsulation" to true),
            folds = mapOf("act 1" to true),
        )

    @Test fun lessonsLargeSpanish() =
        screen(
            "map_lessons_large_es",
            MapUiState(partway),
            spanish = true,
            fontScale = 2f,
            lessons = mapOf("loops" to false, "encapsulation" to true),
            folds = mapOf("act 1" to true),
        )

    @Test fun partway() = screen("map_partway", MapUiState(partway))

    @Test fun partwayRelaySpanish() = screen("map_partway_es", MapUiState(partway), ThemeId.RELAY, spanish = true)

    @Test fun partwayStudio() = screen("map_partway_studio", MapUiState(partway), ThemeId.STUDIO)

    @Test fun partwayLargeText() = screen("map_partway_large_text", MapUiState(partway), fontScale = 2f)

    @Test fun allSolved() = screen("map_done", MapUiState(done), ThemeId.RELAY)

    @Test fun newPlayerLargeSpanish() = screen("map_new_large_es", MapUiState(fresh), spanish = true, fontScale = 2f)

    @Test fun padlockOpening() =
        capture("map_chapter_opening", ThemeId.TERMINAL, false, 1f) { ShutChapterRow("Strings", 0.5f, onClick = {}) }

    @Test fun wholeActCleared() =
        capture("act_unlocked_whole_act", ThemeId.TERMINAL, false, 1f) {
            val nodes = List(37) { partway.nodes.first().copy(number = it + 1, stars = 3) }
            ActUnlockedScreen(1, nodes, ACT_UNLOCK_MS.toFloat(), onSkip = {}, onEnter = {})
        }

    @Test fun loading() = screen("map_loading", MapUiState())

    @Test fun failed() = screen("map_failed", MapUiState(failed = true))

    @Test fun afterUnlocking() =
        screen(
            "map_unlocked",
            MapUiState(partway, changes = MapChanges(listOf("act1_count_vowels"), listOf("act2_battery_cell"))),
        )

    @Test fun actUnlockedCharging() = act("act_unlocked_charging", 1900f)

    @Test fun actUnlockedBursting() = act("act_unlocked_bursting", 2750f, ThemeId.RELAY)

    @Test fun actUnlocked() = act("act_unlocked", ACT_UNLOCK_MS.toFloat())

    @Test fun actUnlockedLargeSpanish() =
        act("act_unlocked_large_es", ACT_UNLOCK_MS.toFloat(), ThemeId.STUDIO, spanish = true, fontScale = 2f)

    @Test fun restoredLighting() = restored("restored_lighting", 1500f)

    @Test fun restoredBursting() = restored("restored_bursting", 3100f, ThemeId.RELAY)

    @Test fun restored() = restored("restored", RESTORED_MS.toFloat(), ThemeId.RELAY)

    @Test fun restoredSpanish() = restored("restored_es", RESTORED_MS.toFloat(), spanish = true)

    private val bossShut = RelayMap.of(WITH_BOSS, emptyMap())
    private val bossOpen =
        RelayMap.of(WITH_BOSS, CHALLENGES.filter { it.act == 1 }.associate { it.id to 3 })
    private val bossSolved =
        RelayMap.of(
            WITH_BOSS,
            CHALLENGES.filter { it.act == 1 }.associate { it.id to 3 } + ("act1_boss_night_watch" to 2),
        )

    @Test fun bossLocked() = screen("map_boss_locked", MapUiState(bossShut))

    @Test fun bossFolded() = screen("map_boss_folded", MapUiState(bossOpen))

    @Test fun bossSolvedStudio() =
        screen("map_boss_solved_large_es", MapUiState(bossSolved), ThemeId.STUDIO, spanish = true, fontScale = 2f)

    // The mission that ends Act III looks like the others, but is required.
    private val beforeFinale =
        RelayMap.of(CHALLENGES + FINALE, CHALLENGES.filter { it.act < 4 }.associate { it.id to 3 })

    @Test fun finaleOpen() = screen("map_finale_open", MapUiState(beforeFinale))

    @Test
    fun finaleLargeSpanish() =
        screen("map_finale_large_es", MapUiState(beforeFinale), ThemeId.STUDIO, spanish = true, fontScale = 2f)

    @Test fun actUnlockedWithBoss() =
        capture("act_unlocked_boss_es", ThemeId.TERMINAL, true, 1f) {
            val nodes = partway.nodes.filter { it.challenge.act == 1 }
            ActUnlockedScreen(1, nodes, ACT_UNLOCK_MS.toFloat(), onSkip = {}, onEnter = {}, onBoss = {})
        }

    @Test fun regionRestored() = region("region_restored", ThemeId.TERMINAL)

    @Test fun regionRestoredLargeSpanish() = region("region_restored_large_es", ThemeId.RELAY, true, 2f)

    private fun region(
        name: String,
        theme: ThemeId,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, theme, spanish, fontScale) {
        RegionRestoredScreen(1, 24, 2, REGION_MS.toFloat(), onSkip = {}, onDone = {})
    }

    private fun screen(
        name: String,
        state: MapUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
        lessons: Map<String, Boolean> = emptyMap(),
        folds: Map<String, Boolean> = emptyMap(),
    ) = capture(name, theme, spanish, fontScale) {
        RelayMapScreen(state, onEvent = {}, onOpen = {}, theme, onThemeChange = {}, lessons = lessons, folds = folds)
    }

    private fun act(
        name: String,
        time: Float,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) = capture(name, theme, spanish, fontScale) {
        ActUnlockedScreen(1, partway.nodes.filter { it.challenge.act == 1 }, time, onSkip = {}, onEnter = {})
    }

    private fun restored(
        name: String,
        time: Float,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
    ) = capture(name, theme, spanish, 1f) { RestoredScreen(done.nodes, time, onSkip = {}, onDone = {}) }

    private fun capture(
        name: String,
        theme: ThemeId,
        spanish: Boolean,
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        // A small tolerance absorbs anti-aliasing differences between the recording machine and CI.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) { Surface { content() } }
        }
    }
}
