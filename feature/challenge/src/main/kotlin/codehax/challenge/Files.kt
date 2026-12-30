package codehax.challenge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import codehax.design.BottomPanel
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.codeSp
import codehax.design.R as DesignR

/** The button that opens the design on a phone, marked when a rule is broken. */
internal data class DesignButton(
    val broken: Boolean,
    val onClick: () -> Unit,
)

/**
 * The names of the challenge's files, above the code, with the button for the list of them and
 * the one for the design. A challenge of one file has only its name and the latter.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FileStrip(
    state: ChallengeUiState,
    onSelect: (String) -> Unit,
    onList: () -> Unit,
    design: DesignButton? = null,
    /** Adds a file, where the player can; the list of files is then always there. */
    onAdd: (() -> Unit)? = null,
) {
    val colors = LocalStyle.current.colors
    val adding = stringResource(R.string.sandbox_new_file)
    Column(Modifier.background(colors.surface)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.manyFiles || onAdd != null) {
                IconButton(onList) {
                    Icon(painterResource(DesignR.drawable.ic_files), stringResource(R.string.challenge_files))
                }
            }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup()) {
                state.allFiles.forEach { file ->
                    val open = file.name == state.file
                    val requester = remember { BringIntoViewRequester() }
                    // The open file can be one that is off the edge, after an error takes the player there.
                    LaunchedEffect(open) { if (open) requester.bringIntoView() }
                    val spoken = spokenName(file, file.name in state.badFiles)
                    Row(
                        Modifier
                            .bringIntoViewRequester(requester)
                            .background(if (open) colors.editor else Color.Transparent)
                            .drawBehind {
                                if (!open) return@drawBehind
                                val width = 3.dp.toPx()
                                val y = size.height - width / 2
                                drawLine(colors.accent, Offset(0f, y), Offset(size.width, y), width)
                            }.selectable(open, role = Role.Tab) { onSelect(file.name) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 14.dp)
                            .semantics { contentDescription = spoken },
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (file.locked) Lock(colors.muted)
                        if (file.name in state.badFiles) Text("✘", color = colors.fail)
                        Text(
                            file.name,
                            fontFamily = CodeFont,
                            fontSize = codeSp(13),
                            color = if (open) colors.text else colors.muted,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (onAdd != null) {
                IconButton(onAdd) { Text("+", Modifier.semantics { contentDescription = adding }, color = colors.text) }
            }
            if (design != null) DesignAction(design)
        }
        HorizontalDivider(color = colors.line)
    }
}

@Composable
private fun DesignAction(design: DesignButton) {
    val colors = LocalStyle.current.colors
    val name = stringResource(R.string.tab_design)
    val spoken = if (design.broken) "$name, " + stringResource(R.string.challenge_design_broken) else name
    // Large text beside the file names would leave them no room, so the symbol goes alone.
    val large = LocalDensity.current.fontScale > 1.3f
    val mark = if (design.broken) "✘" else "⧉"
    TextButton(design.onClick, Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
        Text(
            if (large) mark else "$mark $name",
            color = if (design.broken) colors.fail else colors.accent,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

@Composable
private fun spokenName(
    file: CodeFile,
    bad: Boolean,
): String =
    listOfNotNull(
        file.name,
        stringResource(R.string.challenge_file_locked).takeIf { file.locked },
        stringResource(R.string.challenge_file_error).takeIf { bad },
    ).joinToString()

@Composable
internal fun Lock(color: Color) =
    Icon(painterResource(DesignR.drawable.ic_lock), null, Modifier.size(14.dp), tint = color)

/** Says why a locked file does not take typing. */
@Composable
internal fun LockedNote() {
    val colors = LocalStyle.current.colors
    Column(Modifier.background(colors.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Lock(colors.hint)
            Text(
                stringResource(R.string.challenge_file_read_only),
                color = colors.hint,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        HorizontalDivider(color = colors.line)
    }
}

/** Every file of the challenge, with what can be done with each. */
@Composable
internal fun FileList(
    state: ChallengeUiState,
    side: Boolean,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    BottomPanel(stringResource(R.string.challenge_files), onClose, side) {
        Text(
            stringResource(R.string.challenge_files_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
        state.allFiles.forEach { file ->
            val open = file.name == state.file
            val bad = file.name in state.badFiles
            val lines =
                file.code.text
                    .trimEnd('\n')
                    .count { it == '\n' } + 1
            val border = BorderStroke(if (open) 2.dp else 1.dp, if (open) colors.accent else colors.line)
            Row(
                Modifier
                    .fillMaxWidth()
                    .border(border, style.cardShape)
                    .selectable(open, role = Role.Button) { onPick(file.name) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(file.name, fontFamily = CodeFont, fontSize = codeSp(14))
                    Text(
                        when {
                            bad -> "✘ " + stringResource(R.string.challenge_file_error)
                            file.locked -> stringResource(R.string.challenge_file_locked)
                            else -> stringResource(R.string.challenge_file_yours)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (bad) colors.fail else colors.muted,
                    )
                }
                Box { if (file.locked) Lock(colors.muted) }
                Text(
                    pluralStringResource(R.plurals.challenge_file_lines, lines, lines),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
    }
}
