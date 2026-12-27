package codehax.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.editor.colorCode
import codehax.i18n.Messages
import codehax.i18n.RuleMessages
import codehax.judge.CaseResult
import codehax.judge.RuleResult

/**
 * A test script with its syntax coloured.
 *
 * @param failedLine 1-based line to mark as the one that failed
 */
@Composable
internal fun ScriptBlock(
    script: String,
    failedLine: Int? = null,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(style.cardShape)
            .background(colors.editor, style.cardShape)
            .border(1.dp, colors.line, style.cardShape)
            .padding(vertical = 8.dp)
            .horizontalScroll(rememberScrollState())
            .width(IntrinsicSize.Max),
    ) {
        script.lines().forEachIndexed { i, line ->
            val failed = i + 1 == failedLine
            Text(
                colorCode(line, colors),
                fontFamily = CodeFont,
                fontSize = codeSp(13),
                lineHeight = codeSp(21),
                color = colors.text,
                softWrap = false,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(if (failed) colors.fail.copy(alpha = 0.16f) else Color.Transparent)
                        .drawBehind {
                            if (failed) drawRect(colors.fail, size = Size(3.dp.toPx(), size.height))
                        }.padding(horizontal = 12.dp),
            )
        }
    }
}

/** For example "PASS · Test 1". */
@Composable
internal fun resultTitle(case: CaseResult) =
    stringResource(if (case.passed) R.string.pass else R.string.fail) + " · " +
        stringResource(R.string.test_number, case.number)

/** The result of one script test: a failed one starts open, a passed one closed. */
@Composable
internal fun ScriptTest(case: CaseResult) {
    val colors = LocalStyle.current.colors
    val details = case.details ?: return
    var open by rememberSaveable(case.number, case.passed) { mutableStateOf(!case.passed) }
    val color = if (case.passed) colors.pass else colors.fail
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = stringResource(if (open) R.string.hide_script else R.string.show_script)) {
                    open = !open
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (case.passed) "✔" else "✘", color = color, style = MaterialTheme.typography.titleLarge)
            Text(
                resultTitle(case),
                color = color,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.script) + if (open) " ▴" else " ▾",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (open) ScriptBlock(details.args, details.scriptLine)
        details.error?.let {
            Text(
                inlineCode(Messages.format(it, LocalConfiguration.current.locales[0])),
                color = color,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Whether the code follows one design rule, and where it does not. */
@Composable
internal fun RuleRow(rule: RuleResult) {
    val colors = LocalStyle.current.colors
    val locale = LocalConfiguration.current.locales[0]
    val color = if (rule.passed) colors.pass else colors.fail
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (rule.passed) "✔" else "✘", color = color, style = MaterialTheme.typography.titleLarge)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(if (rule.passed) R.string.rule_met else R.string.rule_broken),
                color = color,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                inlineCode(RuleMessages.format(rule.message, rule.args, locale)),
                style = MaterialTheme.typography.bodyMedium,
            )
            rule.violations.forEach {
                Text(
                    inlineCode(RuleMessages.format("${rule.message}.broken", it, locale)),
                    color = color,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
