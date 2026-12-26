package codehax.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import codehax.challenge.ChallengeViewModel
import codehax.challenge.ChallengeWorkspaceScreen
import codehax.challenge.ReviewScreen
import codehax.challenge.ReviewViewModel
import codehax.content.ChallengeLoader
import codehax.data.RoomProgressStore
import codehax.data.SavedChallenge
import codehax.design.CodeHaxTheme
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.lang.SourceFile

private const val THEME_KEY = "theme"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("settings", MODE_PRIVATE)

        fun asset(name: String) = assets.open("challenge/$name").bufferedReader().use { it.readText() }
        val challenge = ChallengeLoader.parse(asset("challenge.json"))
        val store = RoomProgressStore.get(this)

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
                // A view model starts from what was saved, so it waits for that to be read.
                val saved by produceState<SavedChallenge?>(null) { value = store.load(challenge.id) }
                val factory = factory(saved ?: return@CodeHaxTheme)
                if (challenge.review != null) {
                    val model = viewModel<ReviewViewModel>(factory = factory)
                    val state by model.state.collectAsStateWithLifecycle()
                    ReviewScreen(state, model::onEvent, theme, changeTheme, onBack = ::finish)
                } else {
                    val model = viewModel<ChallengeViewModel>(factory = factory)
                    val state by model.state.collectAsStateWithLifecycle()
                    ChallengeWorkspaceScreen(state, model::onEvent, theme, changeTheme, onBack = ::finish)
                }
            }
        }
    }
}
