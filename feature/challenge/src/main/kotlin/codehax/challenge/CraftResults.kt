@file:OptIn(ExperimentalLayoutApi::class)

package codehax.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.content.Challenge
import codehax.design.LocalStyle
import codehax.design.inlineCode
import codehax.design.language
import codehax.i18n.Messages
import codehax.judge.CaseResult
import codehax.judge.TestKind

// What tdd, contract and refactor challenges show on top of the usual results.

/** How many broken copies a tdd challenge has, and how each star is earned. */
@Composable
internal fun HowToWin(challenge: Challenge) {
    val copies = challenge.mutants.size
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.how_to_win), style = MaterialTheme.typography.titleSmall)
            val par = challenge.stars.quality?.maxTokens
            listOfNotNull(
                "★ 1 " + pluralStringResource(R.plurals.win_copies, copies, copies),
                par?.let { "★ 2 " + pluralStringResource(R.plurals.win_size, it, it) },
                "★ 3 " + stringResource(R.string.star_unaided),
            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** The size par and what counts towards it, on the problem. A tdd challenge gives the par with its stars. */
@Composable
internal fun SizeGoal(challenge: Challenge) {
    val par = challenge.stars.quality?.maxTokens ?: return
    if (challenge.type != "tdd") {
        Panel {
            Column {
                Text(stringResource(R.string.size_for_star), style = MaterialTheme.typography.titleSmall)
                Text(pluralStringResource(R.plurals.size_goal, par, par), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Text(
        stringResource(R.string.piece_explained),
        style = MaterialTheme.typography.bodySmall,
        color = LocalStyle.current.colors.muted,
    )
}

/** The size of the code as it is typed, above the symbol bar. */
@Composable
internal fun SizeBar(
    size: Int,
    par: Int,
    /** Each imported tool, with the pieces it adds. */
    imports: List<Pair<String, Int>> = emptyList(),
) {
    val colors = LocalStyle.current.colors
    val within = size <= par
    FlowRow(
        Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.size_for_star), style = MaterialTheme.typography.bodySmall, color = colors.muted)
        Text(
            (if (within) "★ " else "☆ ") + pluralStringResource(R.plurals.size_of, par, size, par),
            style = MaterialTheme.typography.labelMedium,
            color = if (within) colors.pass else colors.hint,
        )
        imports.forEach { (name, price) ->
            Text(
                stringResource(R.string.size_includes, name, price),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

/** Over the par is not a failure: it only costs the second star, so it is never shown as one. */
@Composable
internal fun SizeResult(
    challenge: Challenge,
    size: Int,
) {
    val par = challenge.stars.quality?.maxTokens ?: return
    val colors = LocalStyle.current.colors
    val within = size <= par
    val color = if (within) colors.pass else colors.hint
    GroupTitle(R.string.size)
    Appearing(size, 0) {
        ResultRow(if (within) "✔" else "☆", color) {
            Text(
                stringResource(if (within) R.string.size_within else R.string.size_over),
                color = color,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(pluralStringResource(R.plurals.size_of, par, size, par), style = MaterialTheme.typography.bodyMedium)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(LocalStyle.current.cardShape)
                    .background(colors.line),
            ) {
                Box(Modifier.fillMaxWidth((size.toFloat() / par).coerceAtMost(1f)).height(6.dp).background(color))
            }
            if (!within) {
                Text(
                    stringResource(R.string.size_still_solved),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
    }
}

/** One card per class: whether it can stand in for its base type. */
@Composable
internal fun ContractResults(cases: List<CaseResult>) {
    val colors = LocalStyle.current.colors
    cases.groupBy { it.base.orEmpty() }.forEach { (base, classes) ->
        GroupTitle(inlineCode(stringResource(R.string.contract_question, base)))
        classes.forEach { case ->
            val name = case.category?.en.orEmpty()
            val color = if (case.passed) colors.pass else colors.fail
            Appearing(case, case.number - 1) {
                ResultRow(if (case.passed) "✔" else "✘", color) {
                    Text(
                        stringResource(if (case.passed) R.string.pass else R.string.fail) + " · " + name,
                        color = color,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        inlineCode(
                            stringResource(if (case.passed) R.string.contract_kept else R.string.contract_broken, base),
                        ),
                        color = if (case.passed) colors.muted else color,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (!case.passed) {
                        Text(
                            stringResource(R.string.contract_hidden),
                            color = colors.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

/** A tdd challenge: the broken copies after a submit, then the player's own tests. */
@Composable
internal fun OwnTestResults(
    cases: List<CaseResult>,
    submitted: Boolean,
) {
    val copies = cases.filter { it.kind == TestKind.MUTANT }
    val own = cases.filter { it.kind == TestKind.VISIBLE }
    if (copies.isNotEmpty()) Copies(copies)
    if (own.isEmpty()) return
    GroupTitle(R.string.your_tests)
    own.forEachIndexed { i, case -> OwnTest(case, i) }
    if (submitted && copies.isEmpty()) Note(R.string.tdd_fix_first)
}

@Composable
private fun OwnTest(
    case: CaseResult,
    index: Int,
) {
    val colors = LocalStyle.current.colors
    val details = case.details ?: return
    val color = if (case.passed) colors.pass else colors.fail
    Appearing(case, index) {
        ResultRow(if (case.passed) "✔" else "✘", color) {
            Text(
                stringResource(if (case.passed) R.string.pass else R.string.fail) + " · " + details.args,
                color = color,
                style = MaterialTheme.typography.labelMedium,
            )
            val error = details.error
            if (error == null) {
                Text(
                    stringResource(R.string.passes_on_real),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text(
                    inlineCode(Messages.format(error, LocalConfiguration.current.locales[0])),
                    color = color,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.line, error.span.line),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** How many broken copies were caught. Of a missed one the player learns only what kind of mistake it has. */
@Composable
private fun Copies(cases: List<CaseResult>) {
    val colors = LocalStyle.current.colors
    val caught = cases.count { it.passed }
    val all = caught == cases.size
    val color = if (all) colors.pass else colors.fail
    val spanish = language() == "es"
    GroupTitle(R.string.broken_copies)
    Appearing(cases, 0) {
        ResultRow(if (all) "✔" else "✘", color) {
            Text(
                stringResource(if (all) R.string.all_caught else R.string.some_escaped, caught, cases.size),
                color = color,
                style = MaterialTheme.typography.labelMedium,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { cases.forEach { CopyTile(it) } }
            Text(
                stringResource(if (all) R.string.all_copies_failed else R.string.copies_still_pass),
                style = MaterialTheme.typography.bodyMedium,
                color = if (all) colors.muted else colors.text,
            )
            cases
                .filterNot { it.passed }
                .mapNotNull { case -> case.category?.let { if (spanish) it.es else it.en } }
                .forEach { Text("• $it", color = color, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** A missed copy has a dashed edge, so it stands out by more than its colour. */
@Composable
private fun CopyTile(case: CaseResult) {
    val style = LocalStyle.current
    val color = if (case.passed) style.colors.pass else style.colors.fail
    val word = stringResource(if (case.passed) R.string.copy_caught else R.string.copy_missed)
    val spoken = stringResource(R.string.copy_spoken, case.number, word)
    Column(
        Modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
            .drawBehind {
                val dash = 5.dp.toPx()
                drawRoundRect(
                    color,
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style =
                        Stroke(
                            2.dp.toPx(),
                            pathEffect =
                                if (case.passed) null else PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                        ),
                )
            }.padding(horizontal = 3.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(if (case.passed) "✔" else "✘", color = color, style = MaterialTheme.typography.titleMedium)
        Text(word, color = color, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

/** A mark beside the lines that explain it. */
@Composable
private fun ResultRow(
    mark: String,
    color: Color,
    content: @Composable () -> Unit,
) {
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(mark, color = color, style = MaterialTheme.typography.titleLarge)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    }
}
