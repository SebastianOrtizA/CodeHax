package codehax.challenge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import codehax.analysis.ToolCheck
import codehax.analysis.ToolKind
import codehax.analysis.ToolReport
import codehax.content.Challenge
import codehax.data.SavedTool
import codehax.design.BottomPanel
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.inlineCode
import codehax.lang.ClassDecl
import codehax.lang.CompileOptions
import codehax.lang.ErrorCode
import codehax.lang.FuncDecl
import codehax.lang.Hax
import codehax.lang.SourceFile

/** What importing a tool costs when it was built before the challenge was first opened. */
internal const val FLAT_PRICE = 5

/** One of the player's tools, as this challenge offers it. */
data class ToolOffer(
    val name: String,
    val source: String,
    val report: ToolReport,
    /** Pieces that importing it adds to the size of the code. */
    val price: Int,
    /** It was made or changed after the challenge was opened, so all of it counts. */
    val full: Boolean,
    /** A built-in it uses that the challenge forbids. */
    val banned: String? = null,
    /** By how many challenges it is imported. */
    val uses: Int = 0,
)

internal fun offer(
    tool: SavedTool,
    challenge: Challenge,
    openedAt: Long,
): ToolOffer {
    val report = ToolCheck.check(tool.source)
    val full = tool.changedAt >= openedAt
    val banned =
        Hax
            .compile(tool.source, CompileOptions(challenge.bannedBuiltins.toSet()))
            .errors
            .firstOrNull { it.code == ErrorCode.E_BUILTIN_BANNED }
            ?.args
            ?.get("name")
    return ToolOffer(tool.name, tool.source, report, if (full) report.pieces else FLAT_PRICE, full, banned)
}

/**
 * The function or class in [code] that would make a tool: one other than the function the challenge
 * asks for, if there is one. Null when there is none.
 */
internal fun toolSource(
    code: String,
    entry: String?,
): String? {
    val declarations =
        Hax.compile(code).program.body.mapNotNull {
            when (it) {
                is FuncDecl -> it.name to it.span
                is ClassDecl -> it.name to it.span
                else -> null
            }
        }
    val span = (declarations.firstOrNull { it.first != entry } ?: declarations.firstOrNull())?.second ?: return null
    val lines = code.split('\n').drop(span.line - 1)
    val first = lines.firstOrNull() ?: return null
    if (first.trimEnd().endsWith(" end")) return first
    val closing = first.takeWhile { it == ' ' || it == '\t' } + "end"
    val last = lines.indexOfFirst { it.trimEnd() == closing }
    return if (last < 0) null else lines.take(last + 1).joinToString("\n")
}

@Composable
internal fun ToolSheet(
    offers: List<ToolOffer>,
    canSave: Boolean,
    onPick: (String) -> Unit,
    onSave: () -> Unit,
    /** False where code has no size to keep small, so a tool costs nothing. */
    priced: Boolean = true,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    BottomPanel(stringResource(R.string.tools_title), onClose) {
        Text(
            stringResource(if (offers.isEmpty()) R.string.tools_none else R.string.tools_pick),
            style = MaterialTheme.typography.bodySmall,
            color = style.colors.muted,
        )
        offers.forEach { ToolRow(it, priced) { onPick(it.name) } }
        OutlinedButton(
            onSave,
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
            enabled = canSave,
            shape = style.buttonShape,
            border = BorderStroke(1.dp, style.colors.line),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.text),
        ) { Text(stringResource(R.string.tools_save_from)) }
    }
}

@Composable
private fun ToolRow(
    offer: ToolOffer,
    priced: Boolean,
    onPick: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.bg, style.cardShape)
            .border(1.dp, colors.line, style.cardShape)
            .clickable(enabled = offer.banned == null, role = Role.Button, onClick = onPick)
            .padding(12.dp),
    ) {
        Text(
            offer.report.signature.ifEmpty { offer.name },
            style = MaterialTheme.typography.titleSmall.merge(TextStyle(fontFamily = CodeFont)),
        )
        val kind = if (offer.report.kind == ToolKind.CLASS) R.string.tools_class else R.string.tools_function
        val lines = pluralStringResource(R.plurals.tools_lines, offer.report.lines, offer.report.lines)
        val pieces = pluralStringResource(R.plurals.tools_pieces, offer.report.pieces, offer.report.pieces)
        val used =
            if (offer.uses == 0) {
                stringResource(R.string.tools_unused)
            } else {
                pluralStringResource(R.plurals.tools_used, offer.uses, offer.uses)
            }
        Text(
            "${stringResource(kind)} · $lines · $pieces\n$used",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
        if (!priced) return@Column
        val price =
            when {
                offer.banned != null -> "✘ " + stringResource(R.string.tools_banned)
                offer.full -> pluralStringResource(R.plurals.tools_costs, offer.price, offer.price)
                else -> "✔ " + pluralStringResource(R.plurals.tools_costs, offer.price, offer.price)
            }
        Text(
            price,
            style = MaterialTheme.typography.labelMedium,
            color =
                when {
                    offer.banned != null -> colors.fail
                    offer.full -> colors.hint
                    else -> colors.pass
                },
        )
        val why =
            when {
                offer.banned != null -> stringResource(R.string.tools_banned_why, offer.banned)
                offer.full -> stringResource(R.string.tools_full_why)
                else -> stringResource(R.string.tools_flat_why)
            }
        Text(inlineCode(why), style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

/** The tool as a file of its own, under the name its errors and steps are reported in. */
internal fun ToolOffer.asFile() = SourceFile(Hax.TOOL_FILE + name, source)
