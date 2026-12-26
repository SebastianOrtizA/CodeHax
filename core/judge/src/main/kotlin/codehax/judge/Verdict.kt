package codehax.judge

import codehax.content.Localized
import codehax.lang.ErrorCode
import codehax.lang.HaxError

/**
 * MUTANT is a buggy version of the code under test: it passes when the player's tests catch it.
 * CONTRACT is one class checked against what its base type promises.
 */
enum class TestKind { VISIBLE, HIDDEN, EXTENSION, GENERATED, CONTRACT, MUTANT }

/** What the player may see about a visible test. Hidden and generated tests never have one. */
data class Details(
    val args: String,
    val expected: String,
    val actual: String?,
    val output: String,
    val error: HaxError?,
    /** api tests only: the 1-based line of the script that failed, if the failure was in the script. */
    val scriptLine: Int? = null,
)

/**
 * @property number 1-based position among the tests of its [kind]
 * @property errorCode why the program failed, if it did. It is the only thing reported about a hidden
 * test's error, because error messages can carry the test data.
 */
data class CaseResult(
    val kind: TestKind,
    val number: Int,
    val passed: Boolean,
    val steps: Long,
    val category: Localized? = null,
    val errorCode: ErrorCode? = null,
    val details: Details? = null,
    /** Contract cases only: the base type whose promise the class named by [category] was checked against. */
    val base: String? = null,
)

/**
 * How the program did on one design rule. Rules are requirements, so violations are shown openly.
 *
 * @property message the key of the rule's text in core/i18n
 * @property violations the arguments of each place that breaks it
 * @property args fill the placeholders of the rule's own text
 */
data class RuleResult(
    val message: String,
    val violations: List<Map<String, String>>,
    val args: Map<String, String> = emptyMap(),
) {
    val passed: Boolean get() = violations.isEmpty()
}

/**
 * @property compileErrors why nothing was run
 * @property tokens the size of the player's code, see Metrics.tokens
 */
data class Verdict(
    val cases: List<CaseResult>,
    val compileErrors: List<HaxError> = emptyList(),
    val rules: List<RuleResult> = emptyList(),
    val tokens: Int = 0,
) {
    val passed: Boolean
        get() = compileErrors.isEmpty() && cases.isNotEmpty() && cases.all { it.passed } && rules.all { it.passed }
}

/** ★1 solved, ★2 within the efficiency and size targets, ★3 without hints. Nothing without ★1. */
data class Stars(
    val solved: Boolean,
    val efficient: Boolean,
    val unaided: Boolean,
    /** The most steps a test took, leaving out generated ones: what the efficiency target limits. */
    val steps: Long = 0,
    /** The size of the code: what the size target limits. */
    val tokens: Int = 0,
) {
    val count: Int get() = listOf(solved, efficient, unaided).count { it }
}
