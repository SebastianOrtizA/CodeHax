package codehax.challenge

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import codehax.analysis.DesignBreak
import codehax.analysis.breaks
import codehax.content.Challenge
import codehax.design.BottomPanel
import codehax.design.inlineCode
import codehax.editor.DesignMemory
import codehax.editor.DesignProblem
import codehax.editor.DesignView
import codehax.editor.ReadDesign
import codehax.i18n.RuleMessages
import codehax.lang.Hax
import codehax.lang.Span

private val DECLARES_A_TYPE = Regex("(?m)^\\s*((class|interface)\\s|(record|enum)\\s+[\\p{L}_])")

/** There is something, or will be, for a diagram to show. */
internal val ChallengeUiState.hasDesign: Boolean
    get() = sources.any { DECLARES_A_TYPE.containsMatchIn(it.source) }

/** The design of the code as it stands, with the challenge's rules it breaks. */
internal data class ChallengeDesign(
    val read: ReadDesign,
    val breaks: List<Pair<String, DesignBreak>>,
)

private fun ReadDesign.against(challenge: Challenge): ChallengeDesign =
    ChallengeDesign(
        this,
        challenge.rules.flatMap { rule ->
            design.breaks(program, rule.rule, rule.params).map { rule.message to it }
        },
    )

@Composable
internal fun rememberDesign(
    state: ChallengeUiState,
    memory: DesignMemory,
): ChallengeDesign {
    val sources = state.sources
    return remember(sources, state.challenge) {
        val compiled = Hax.compile(sources)
        memory.read(compiled.program, compiled.errors).against(state.challenge)
    }
}

/** The tab beside the code on a wide screen, and the inside of the panel on a phone. */
@Composable
internal fun ChallengeDesignView(
    design: ChallengeDesign,
    onShow: (Span) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val problems =
        design.breaks.map { (key, broken) ->
            DesignProblem(inlineCode(RuleMessages.format("$key.broken", broken.args, locale)), broken.span)
        }
    DesignView(design.read, design.breaks.map { it.second }, problems, onShow, modifier)
}

@Composable
internal fun DesignPane(
    design: ChallengeDesign,
    onShow: (Span) -> Unit,
) = ChallengeDesignView(design, onShow, Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp))

@Composable
internal fun DesignPanel(
    design: ChallengeDesign,
    onShow: (Span) -> Unit,
    onClose: () -> Unit,
) = BottomPanel(stringResource(R.string.tab_design), onClose) { ChallengeDesignView(design, onShow) }
