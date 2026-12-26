package codehax.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import codehax.challenge.ChallengeViewModel
import codehax.challenge.ChallengeWorkspaceScreen
import codehax.challenge.ReviewScreen
import codehax.challenge.ReviewViewModel
import codehax.content.Challenge
import codehax.content.ChallengeLoader
import codehax.data.ProgressStore
import codehax.data.RoomProgressStore
import codehax.data.SavedChallenge
import codehax.design.CodeHaxTheme
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.lang.SourceFile
import codehax.map.MapEvent
import codehax.map.MapViewModel
import codehax.map.RelayMapScreen

private const val THEME_KEY = "theme"
private const val CONTENT = "challenges"

/** A challenge and the folder of the assets it came from. */
private class Bundled(
    val challenge: Challenge,
    val folder: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("settings", MODE_PRIVATE)
        val bundled =
            read("index.txt")
                .lines()
                .filter { it.isNotBlank() }
                .map { Bundled(ChallengeLoader.parse(read("$it/challenge.json")), it) }
                .associateBy { it.challenge.id }
        val store = RoomProgressStore.get(this)

        setContent {
            var theme by remember {
                mutableStateOf(
                    ThemeId.entries.find { it.name == preferences.getString(THEME_KEY, null) } ?: ThemeId.TERMINAL,
                )
            }
            CodeHaxTheme(theme) {
                val dark = LocalStyle.current.dark
                SideEffect {
                    val bars =
                        if (dark) {
                            SystemBarStyle.dark(
                                Color.TRANSPARENT,
                            )
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        }
                    enableEdgeToEdge(bars, bars)
                }
                val changeTheme = { picked: ThemeId ->
                    theme = picked
                    preferences.edit().putString(THEME_KEY, picked.name).apply()
                }
                // The challenge being played; the map when there is none.
                var playing by rememberSaveable { mutableStateOf<String?>(null) }
                val mapModel =
                    viewModel<MapViewModel>(
                        factory =
                            viewModelFactory {
                                initializer { MapViewModel(bundled.values.map { it.challenge }, store) }
                            },
                    )
                val current = playing?.let { bundled[it] }
                if (current == null) {
                    val state by mapModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { mapModel.onEvent(MapEvent.Shown) }
                    RelayMapScreen(state, mapModel::onEvent, { playing = it }, theme, changeTheme)
                } else {
                    val leave = { playing = null }
                    BackHandler(onBack = leave)
                    Play(current, store, theme, changeTheme, leave)
                }
            }
        }
    }

    private fun read(path: String) = assets.open("$CONTENT/$path").bufferedReader().use { it.readText() }

    @Composable
    private fun Play(
        bundled: Bundled,
        store: ProgressStore,
        theme: ThemeId,
        changeTheme: (ThemeId) -> Unit,
        onBack: () -> Unit,
    ) {
        val challenge = bundled.challenge

        fun asset(name: String) = read("${bundled.folder}/$name")

        fun factory(saved: SavedChallenge) =
            viewModelFactory {
                initializer {
                    // Only there, and only needed, when the challenge generates tests or is about them.
                    val reference =
                        if (challenge.generator == null && challenge.mutants.isEmpty()) {
                            emptyList()
                        } else {
                            listOf(SourceFile("solution.hax", asset("solution.hax")))
                        }
                    ChallengeViewModel(
                        challenge,
                        asset("starter.hax"),
                        store,
                        saved,
                        reference = reference,
                        mutants = challenge.mutants.map { SourceFile(it.file, asset(it.file)) },
                    )
                }
                initializer { ReviewViewModel(challenge, store, saved) }
            }
        // A view model starts from what was saved, so it waits for that to be read.
        val saved by produceState<SavedChallenge?>(null, challenge.id) { value = store.load(challenge.id) }
        val factory = factory(saved ?: return)
        if (challenge.review != null) {
            val model = viewModel<ReviewViewModel>(key = challenge.id, factory = factory)
            val state by model.state.collectAsStateWithLifecycle()
            ReviewScreen(state, model::onEvent, theme, changeTheme, onBack)
        } else {
            val model = viewModel<ChallengeViewModel>(key = challenge.id, factory = factory)
            val state by model.state.collectAsStateWithLifecycle()
            ChallengeWorkspaceScreen(state, model::onEvent, theme, changeTheme, onBack)
        }
    }
}
