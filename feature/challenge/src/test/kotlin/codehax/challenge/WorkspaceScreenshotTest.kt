package codehax.challenge

import androidx.compose.material3.Surface
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import codehax.content.MapNode
import codehax.content.Onward
import codehax.design.CodeHaxTheme
import codehax.design.ThemeId
import codehax.judge.IoJudge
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

/** Golden images in src/test/screenshots. Re-record on purpose with `recordRoborazziDebug`, check with `verifyRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class WorkspaceScreenshotTest {
    private val solution = sumTo.reference.single().source
    private val starter = sumTo.starter.single().source

    private fun state(
        code: String,
        tab: Tab = Tab.CODE,
        run: Boolean = false,
    ) = ChallengeUiState(
        challenge = sumTo.challenge,
        code = TextFieldValue(code),
        tab = tab,
        verdict = if (run) IoJudge(sumTo.challenge).run(listOf(SourceFile("main.hax", code))) else null,
    )

    private val passed get() = state(solution, Tab.TESTS, run = true)
    private val failed get() = state(starter, Tab.TESTS, run = true)
    private val error get() = state("func sum_to(n)\n  return 0\n", run = true)

    private val good = battery.reference.single().source

    private fun classState(
        code: String,
        tab: Tab = Tab.TESTS,
    ) = ChallengeUiState(
        challenge = battery.challenge,
        code = TextFieldValue(code),
        tab = tab,
        verdict = Judge.of(battery.challenge).run(listOf(SourceFile("main.hax", code))),
    )

    private val wrong get() = classState(good.replace("self.charge_level = 0", "self.charge_level = capacity"))
    private val publicField get() = classState(good.replace("private capacity", "capacity"))

    private val missed: ChallengeUiState
        get() = submitted(starter).copy(misses = 3)

    private val typing: ChallengeUiState
        get() {
            val code = "func sum_to(n)\n  let total = 0\n  let top = n\n  return to"
            return state(code).copy(code = TextFieldValue(code, TextRange(code.length)))
        }

    private fun submitted(
        code: String = solution,
        hints: Int = 0,
        open: Boolean = false,
    ): ChallengeUiState {
        val judge = Judge.of(sumTo.challenge, sumTo.reference)
        val verdict = judge.submit(listOf(SourceFile("main.hax", code)), seed = 1)
        return state(code, Tab.TESTS).copy(
            verdict = verdict,
            submitted = true,
            hintsShown = hints,
            stars = judge.stars(verdict, hints).takeIf { it.solved },
            starsOpen = open,
        )
    }

    /** Passes the examples, but only counts the shapes it knows by name. */
    private val closedToNewShapes: ChallengeUiState
        get() {
            val code =
                relay.reference.single().source.replace(
                    "total += shape.area()",
                    "if type(shape) == \"Circle\" or type(shape) == \"Rect\" then\n" +
                        "      total += shape.area()\n    end",
                )
            return ChallengeUiState(
                challenge = relay.challenge,
                code = TextFieldValue(code),
                tab = Tab.TESTS,
                verdict = Judge.of(relay.challenge).submit(listOf(SourceFile("main.hax", code)), seed = 1),
                submitted = true,
            )
        }

    private val hardcoded = "func sum_to(n)\n  if n == 3 then\n    return 6\n  end\n  return 55\nend"
    private val slow =
        "func sum_to(n)\n  let total = 0\n  for i from 1 to n do\n    total += i\n" +
            "    total += 0\n".repeat(8) +
            "  end\n  return total\nend"

    private fun onward(newChapter: Boolean) = Onward.Play(MapNode(sumTo.challenge, 2, 0, true), newChapter)

    @Test fun starsOnward() = capture("stars_onward", submitted(hints = 1, open = true), onward = onward(false))

    @Test fun starsNewChapterSpanish() =
        capture("stars_new_chapter_es", submitted(open = true), spanish = true, onward = onward(true))

    @Test fun starsOnwardLargeText() =
        capture("stars_onward_large_text", submitted(hints = 1, open = true), fontScale = 2f, onward = onward(false))

    @Test fun starsActCleared() = capture("stars_act_cleared", submitted(open = true), onward = Onward.Celebrate)

    @Test fun solvedOnward() = capture("solved_onward", submitted(), onward = onward(false))

    @Test fun solvedOnwardStudioSpanish() =
        capture("solved_onward_studio_es", submitted(), ThemeId.STUDIO, spanish = true, onward = onward(false))

    @Test fun submitPassed() = capture("submit_passed", submitted())

    @Test fun submitHiddenFailed() = capture("submit_hidden_failed", submitted(hardcoded))

    @Test fun submitRunning() =
        capture(
            "submit_running",
            state(solution, Tab.TESTS).copy(running = true, submitting = true),
        )

    @Test fun starsThree() = capture("stars_three", submitted(open = true))

    @Test fun starsHint() = capture("stars_hint", submitted(hints = 1, open = true), ThemeId.STUDIO)

    @Test fun starsSlowSpanish() = capture("stars_slow_es", submitted(slow, open = true), ThemeId.RELAY, spanish = true)

    @Test fun starsLargeText() = capture("stars_large_text", submitted(hints = 1, open = true), fontScale = 2f)

    @Test fun extensionFailed() = capture("extension_failed", closedToNewShapes)

    @Test fun apiProblem() = capture("api_problem", classState(good, Tab.PROBLEM).copy(verdict = null))

    @Test fun apiPassed() = capture("api_passed", classState(good))

    @Test fun apiFailed() = capture("api_failed", wrong)

    @Test fun apiRuleBroken() = capture("api_rule_broken", publicField)

    @Test fun apiCodeKeys() = capture("api_code", classState(good, Tab.CODE))

    @Test fun apiRuleBrokenSpanish() = capture("api_rule_broken_es", publicField, spanish = true)

    @Test fun apiFailedLargeText() = capture("api_large_text", wrong, fontScale = 2f)

    @Test fun apiFailedStudio() = capture("api_studio_failed", wrong, ThemeId.STUDIO)

    @Test fun apiProblemRelay() =
        capture("api_relay_problem", classState(good, Tab.PROBLEM).copy(verdict = null), ThemeId.RELAY)

    @Test fun terminalIdle() = capture("terminal_idle", state(starter))

    @Test fun terminalRunning() = capture("terminal_running", state(starter).copy(running = true))

    @Test fun terminalPassed() = capture("terminal_passed", passed)

    @Test fun terminalFailed() = capture("terminal_failed", failed)

    @Test fun terminalError() = capture("terminal_error", error)

    @Test fun terminalProblemSpanish() = capture("terminal_problem_es", state(starter, Tab.PROBLEM), spanish = true)

    @Test fun terminalErrorSpanish() = capture("terminal_error_es", error, spanish = true)

    @Test fun terminalLargeText() = capture("terminal_large_text", failed, fontScale = 2f)

    @Test fun terminalLargeTextSpanish() =
        capture(
            "terminal_large_text_es",
            state(starter),
            spanish = true,
            fontScale = 2f,
        )

    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    @Test
    fun terminalLandscapeError() = capture("terminal_landscape_error", error)

    @Test fun relayProblem() = capture("relay_problem", state(starter, Tab.PROBLEM), ThemeId.RELAY)

    @Test fun relayPassed() = capture("relay_passed", passed, ThemeId.RELAY)

    @Test fun studioCode() = capture("studio_code", state(solution), ThemeId.STUDIO)

    @Test fun studioDarkFailed() = capture("studio_dark_failed", failed, ThemeId.STUDIO, dark = true)

    private val secondTask = TestTask(1, 3) {}

    @Test fun suggestions() = capture("help_suggestions", typing)

    @Test fun suggestionsLargeText() = capture("help_suggestions_large_text", typing, ThemeId.RELAY, fontScale = 2f)

    @Config(qualifiers = "w891dp-h200dp-land-xhdpi")
    @Test
    fun suggestionsLandscapeKeyboard() = capture("help_suggestions_landscape", typing)

    @Test fun explanation() = capture("help_explanation", error.copy(explaining = true))

    @Test fun explanationSpanishLargeText() =
        capture(
            "help_explanation_large_es",
            error.copy(explaining = true),
            ThemeId.STUDIO,
            spanish = true,
            fontScale = 2f,
        )

    @Test fun nudge() = capture("help_nudge", missed)

    @Test fun nudgeSpanishLargeText() =
        capture(
            "help_nudge_large_es",
            missed,
            ThemeId.RELAY,
            spanish = true,
            fontScale = 2f,
        )

    @Test fun freeHint() =
        capture("help_free_hint", state(starter).copy(misses = 3, freeHint = true, hintsShown = 1, hintOpen = true))

    @Test fun placementTask() = capture("test_task", state(starter), test = secondTask)

    @Test fun placementTaskLargeSpanish() =
        capture("test_task_large_es", failed, spanish = true, fontScale = 2f, test = secondTask)

    // Solved: there are no stars to show and nowhere to go from here.
    @Test fun placementTaskSolved() = capture("test_task_solved", submitted(open = true), test = secondTask)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun placementTaskLandscape() = capture("test_task_landscape", state(starter), test = secondTask)

    private fun capture(
        name: String,
        state: ChallengeUiState,
        theme: ThemeId = ThemeId.TERMINAL,
        dark: Boolean = false,
        spanish: Boolean = false,
        fontScale: Float = 1f,
        onward: Onward? = null,
        test: TestTask? = null,
    ) {
        if (spanish) RuntimeEnvironment.setQualifiers("+es")
        RuntimeEnvironment.setFontScale(fontScale)
        // A small tolerance absorbs anti-aliasing differences between the recording machine and CI.
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))
        captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options) {
            CodeHaxTheme(theme, systemDark = dark, reducedMotion = true) {
                Surface {
                    ChallengeWorkspaceScreen(
                        state,
                        onEvent = {},
                        theme,
                        onThemeChange = {},
                        onBack = {},
                        onward,
                        test = test,
                    )
                }
            }
        }
    }
}
