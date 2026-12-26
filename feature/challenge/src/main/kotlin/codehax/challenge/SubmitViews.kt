package codehax.challenge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.judge.CaseResult
import codehax.judge.Stars
import java.text.NumberFormat

/** What the player learns about tests they cannot see: how many passed, and the kinds of case that did not. */
@Composable
internal fun HiddenSummary(cases: List<CaseResult>) {
    val colors = LocalStyle.current.colors
    val passed = cases.count { it.passed }
    val allPassed = passed == cases.size
    val color = if (allPassed) colors.pass else colors.fail
    val random = stringResource(R.string.random_case)
    val language = language()
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (allPassed) "✔" else "✘", color = color, style = MaterialTheme.typography.titleLarge)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(if (allPassed) R.string.pass else R.string.fail) + " · " +
                    stringResource(R.string.passed_of, passed, cases.size),
                color = color,
                style = MaterialTheme.typography.labelMedium,
            )
            if (allPassed) return@Column
            cases
                .filterNot { it.passed }
                .map { case -> case.category?.let { if (language == "es") it.es else it.en } ?: random }
                .distinct()
                .forEach {
                    Text(
                        stringResource(R.string.failed_case, it),
                        color = color,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            Text(stringResource(R.string.secret), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * The stars of a solved challenge, sliding up over the workspace.
 *
 * @param stepTarget the most steps the efficiency star allows, or null when there is no limit
 */
@Composable
internal fun StarsPanel(
    stars: Stars,
    stepTarget: Long?,
    hintsUsed: Int,
    onClose: () -> Unit,
    onImprove: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val still = LocalReducedMotion.current
    val slide = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(DurationTokens.tabMs)) }
    BackHandler(onBack = onClose)
    val numbers = NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0])
    val title = stringResource(R.string.solved_title)

    Box(Modifier.fillMaxSize()) {
        // Takes the taps meant for what is behind.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
                .clearAndSetSemantics {},
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .graphicsLayer { translationY = slide.value * size.height }
                .background(colors.surface, style.cardShape)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            StarRow(stars)
            StarReason(
                stars.solved,
                stringResource(R.string.star_tests),
                stringResource(R.string.star_tests_detail),
            )
            StarReason(
                stars.efficient,
                stringResource(R.string.star_efficient),
                when {
                    stepTarget == null -> stringResource(R.string.star_no_limit)
                    stars.efficient -> stringResource(R.string.star_under, numbers.format(stepTarget))
                    else ->
                        stringResource(R.string.star_over, numbers.format(stars.steps), numbers.format(stepTarget))
                },
            )
            StarReason(
                stars.unaided,
                stringResource(R.string.star_unaided),
                if (stars.unaided) {
                    stringResource(R.string.star_unaided_detail)
                } else {
                    pluralStringResource(R.plurals.star_hints_used, hintsUsed, hintsUsed)
                },
            )
            PanelButtons(canImprove = stars.count < 3, onClose, onImprove)
        }
    }
}

/** Side by side, or one above the other once large text no longer fits. */
@Composable
private fun PanelButtons(
    canImprove: Boolean,
    onClose: () -> Unit,
    onImprove: () -> Unit,
) {
    val style = LocalStyle.current
    val close: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedButton(
            onClick = onClose,
            shape = style.buttonShape,
            border = BorderStroke(1.dp, style.colors.line),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.text),
            modifier = modifier.defaultMinSize(minHeight = 52.dp),
        ) { Text(stringResource(R.string.see_tests), textAlign = TextAlign.Center) }
    }
    val improve: @Composable (Modifier) -> Unit = { modifier ->
        Button(
            onClick = onImprove,
            shape = style.buttonShape,
            modifier = modifier.defaultMinSize(minHeight = 52.dp),
        ) { Text(stringResource(R.string.improve), textAlign = TextAlign.Center) }
    }
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canImprove) improve(Modifier.fillMaxWidth())
            close(Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            close(Modifier.weight(1f))
            if (canImprove) improve(Modifier.weight(1f))
        }
    }
}

/** Three stars; the earned ones pop in one after another. */
@Composable
private fun StarRow(stars: Stars) {
    val colors = LocalStyle.current.colors
    val still = LocalReducedMotion.current
    val description = stringResource(R.string.stars_of, stars.count)
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
    ) {
        var order = 0
        listOf(stars.solved, stars.efficient, stars.unaided).forEach { earned ->
            val delay = if (earned) order++ * DurationTokens.testStaggerMs else 0
            val scale = remember { Animatable(if (still || !earned) 1f else 0f) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(delay.toLong())
                scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
            }
            Text(
                "★",
                fontSize = 52.sp,
                color = if (earned) colors.hint else colors.line,
                modifier =
                    Modifier.graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
            )
        }
    }
}

@Composable
private fun StarReason(
    earned: Boolean,
    name: String,
    detail: String,
) {
    val colors = LocalStyle.current.colors
    HorizontalDivider(color = colors.line)
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (earned) "✔" else "✘", color = if (earned) colors.pass else colors.fail)
        Column {
            Text(name, style = MaterialTheme.typography.bodyMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}
