package codehax.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import codehax.challenge.ChallengeViewModel
import codehax.challenge.ChallengeWorkspaceScreen
import codehax.challenge.TestTask
import codehax.content.Challenge
import codehax.design.ThemeId
import codehax.design.language
import codehax.lang.SourceFile
import codehax.onboarding.ExperienceScreen
import codehax.onboarding.LanguageScreen
import codehax.onboarding.StopTestPanel
import codehax.onboarding.TUTORIAL_DONE
import codehax.onboarding.TestIntroScreen
import codehax.onboarding.TestPassedScreen
import codehax.onboarding.TestStoppedScreen
import codehax.onboarding.TutorialScreen

private enum class Step { LANGUAGE, EXPERIENCE, TUTORIAL, TEST_INTRO, TEST, PASSED, STOPPED }

/** A task of the placement test and the code it starts from. */
class PlacementTask(
    val challenge: Challenge,
    val starter: String,
)

/**
 * The first launch: the language, then either the tutorial or the placement test.
 *
 * @param onPassed every task of the test has been solved
 * @param onDone on to the map
 */
@Composable
fun Onboarding(
    tasks: List<PlacementTask>,
    theme: ThemeId,
    onLanguage: (String) -> Unit,
    onPassed: () -> Unit,
    onDone: () -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(Step.LANGUAGE) }
    var move by rememberSaveable { mutableIntStateOf(0) }
    val tutorial = {
        move = 0
        step = Step.TUTORIAL
    }
    when (step) {
        Step.LANGUAGE -> LanguageScreen(language(), onLanguage) { step = Step.EXPERIENCE }
        Step.EXPERIENCE -> {
            BackHandler { step = Step.LANGUAGE }
            ExperienceScreen(onNew = tutorial, onKnows = { step = Step.TEST_INTRO })
        }
        Step.TUTORIAL -> {
            BackHandler { step = Step.EXPERIENCE }
            TutorialScreen(
                move,
                onAdvance = { move = minOf(move + 1, TUTORIAL_DONE) },
                onSkip = onDone,
                onDone = onDone,
            )
        }
        Step.TEST_INTRO -> {
            BackHandler { step = Step.EXPERIENCE }
            TestIntroScreen(onStart = { step = Step.TEST }, onNotNow = { step = Step.STOPPED })
        }
        Step.TEST ->
            PlacementTest(
                tasks,
                theme,
                onPassed = {
                    onPassed()
                    step = Step.PASSED
                },
                onStop = { step = Step.STOPPED },
            )
        Step.PASSED -> TestPassedScreen(onDone)
        Step.STOPPED -> TestStoppedScreen(onTutorial = tutorial, onDone = onDone)
    }
}

/** The tasks one after another, each in the challenge workspace. Nothing of them is saved. */
@Composable
private fun PlacementTest(
    tasks: List<PlacementTask>,
    theme: ThemeId,
    onPassed: () -> Unit,
    onStop: () -> Unit,
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var stopping by rememberSaveable { mutableStateOf(false) }
    val task = tasks[index]
    val model =
        viewModel<ChallengeViewModel>(
            key = task.challenge.id,
            factory =
                viewModelFactory {
                    initializer { ChallengeViewModel(task.challenge, listOf(SourceFile("main.hax", task.starter))) }
                },
        )
    val state by model.state.collectAsStateWithLifecycle()
    // Once the celebration is over, on to the next one.
    val solved = state.submitted && state.verdict?.passed == true && state.effect == null
    LaunchedEffect(solved) {
        if (!solved) return@LaunchedEffect
        if (index == tasks.lastIndex) onPassed() else index++
    }
    BackHandler { stopping = !stopping }
    // While the panel is up, a screen reader must not reach what it covers.
    Box(if (stopping) Modifier.clearAndSetSemantics {} else Modifier) {
        ChallengeWorkspaceScreen(
            state,
            model::onEvent,
            theme,
            onThemeChange = {},
            onBack = { stopping = true },
            test = TestTask(index, tasks.size) { stopping = true },
        )
    }
    if (stopping) StopTestPanel(onKeep = { stopping = false }, onStop = onStop)
}
