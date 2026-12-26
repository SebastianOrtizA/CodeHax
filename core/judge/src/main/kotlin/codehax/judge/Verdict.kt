package codehax.judge

import codehax.lang.ErrorCode
import codehax.lang.HaxError

enum class TestKind { VISIBLE, HIDDEN, GENERATED }

/** What the player may see about a visible test. Hidden and generated tests never have one. */
data class Details(
    val args: String,
    val expected: String,
    val actual: String?,
    val output: String,
    val error: HaxError?,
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
    val category: String? = null,
    val errorCode: ErrorCode? = null,
    val details: Details? = null,
)

/** @property compileErrors why nothing was run */
data class Verdict(
    val cases: List<CaseResult>,
    val compileErrors: List<HaxError> = emptyList(),
) {
    val passed: Boolean get() = compileErrors.isEmpty() && cases.isNotEmpty() && cases.all { it.passed }
}

/** ★1 solved, ★2 within the efficiency target, ★3 without hints. Nothing without ★1. */
data class Stars(
    val solved: Boolean,
    val efficient: Boolean,
    val unaided: Boolean,
) {
    val count: Int get() = listOf(solved, efficient, unaided).count { it }
}
