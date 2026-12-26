package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.ChallengeLoader
import codehax.content.LoadedChallenge
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.judge.Judge
import codehax.lang.SourceFile
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private fun act3(name: String) = ChallengeLoader.load(File("../../content/challenges/act3_solid/$name"))

/** The screens of tdd, contract and refactor challenges. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class CraftScreenshotTest {
    private val tdd = act3("tdd_leap_year")
    private val square = act3("lsp_square_trap")
    private val report = act3("refactor_relay_report")

    private val weak get() = tdd.starter.single().source
    private val sharp get() = tdd.referenceTests.single().source

    private fun state(
        loaded: LoadedChallenge,
        code: String,
        tab: Tab = Tab.TESTS,
    ) = ChallengeUiState(loaded.challenge, TextFieldValue(code), tab = tab)

    private fun judged(
        loaded: LoadedChallenge,
        code: String,
        submit: Boolean = true,
        stars: Boolean = false,
    ): ChallengeUiState {
        val judge = Judge.of(loaded.challenge, loaded.reference, loaded.mutants)
        val files = listOf(SourceFile("main.hax", code))
        val verdict = if (submit) judge.submit(files, seed = 1) else judge.run(files)
        return state(loaded, code).copy(
            verdict = verdict,
            submitted = submit,
            stars = judge.stars(verdict, 0).takeIf { submit && it.solved },
            starsOpen = stars,
        )
    }

    @Test fun tddProblem() = capture("tdd_problem", state(tdd, weak, Tab.PROBLEM))

    @Test fun tddProblemSpanish() = capture("tdd_problem_es", state(tdd, weak, Tab.PROBLEM), spanish = true)

    @Test fun tddCode() = capture("tdd_code", state(tdd, weak, Tab.CODE))

    @Test fun tddNotRun() = capture("tdd_not_run", state(tdd, weak))

    @Test fun tddRun() = capture("tdd_run", judged(tdd, weak, submit = false))

    @Test fun tddWrong() = capture("tdd_wrong", judged(tdd, weak.replace("toBe(true)", "toBe(false)")))

    @Test fun tddMissed() = capture("tdd_missed", judged(tdd, weak))

    @Test fun tddMissedSpanish() = capture("tdd_missed_es", judged(tdd, weak), spanish = true)

    @Test fun tddMissedLargeText() = capture("tdd_missed_large_text", judged(tdd, weak), fontScale = 2f)

    @Test fun tddCaught() = capture("tdd_caught", judged(tdd, sharp), ThemeId.RELAY)

    @Test fun tddStars() = capture("tdd_stars", judged(tdd, sharp, stars = true))

    @Test fun contractBroken() = capture("contract_broken", judged(square, square.starter.single().source))

    @Test fun contractBrokenSpanish() =
        capture("contract_broken_es", judged(square, square.starter.single().source), ThemeId.STUDIO, spanish = true)

    @Test fun contractPassed() = capture("contract_passed", judged(square, square.reference.single().source))

    @Test fun refactorProblem() =
        capture(
            "refactor_problem",
            state(report, report.starter.single().source, Tab.PROBLEM),
        )

    @Test fun refactorRules() = capture("refactor_rules", judged(report, report.starter.single().source, false))

    @Test fun refactorOverPar() =
        capture("refactor_over_par", judged(report, report.reference.single().source + "\nlet spare = [1, 2, 3, 4]"))

    @Test fun refactorStarsSpanish() =
        capture(
            "refactor_stars_es",
            judged(report, report.reference.single().source, stars = true),
            spanish = true,
        )

    @Test fun refactorCodeLargeText() =
        capture(
            "refactor_code_large_text",
            state(report, report.starter.single().source, Tab.CODE),
            fontScale = 2f,
        )

    private fun capture(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        spanish: Boolean = false,
        fontScale: Float = 1f,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        // A small tolerance absorbs anti-aliasing differences between the recording machine and CI.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = false, reducedMotion = true) {
                Surface { ChallengeWorkspaceScreen(state, onEvent = {}, theme, onThemeChange = {}, onBack = {}) }
            }
        }
    }
}
