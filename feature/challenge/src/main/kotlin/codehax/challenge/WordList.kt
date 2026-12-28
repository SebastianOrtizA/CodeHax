package codehax.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import codehax.content.Challenge
import codehax.design.BottomPanel
import codehax.design.CodeFont
import codehax.design.LocalStyle
import codehax.design.Word
import codehax.design.WordGroup

/** Every word learned so far, each with what it does and an example. */
@Composable
internal fun WordList(
    challenge: Challenge,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    BottomPanel(stringResource(R.string.words_title), onClose) {
        Text(
            stringResource(R.string.words_more),
            style = MaterialTheme.typography.bodySmall,
            color = style.colors.muted,
        )
        val known = learned(challenge)
        WordGroup.entries.forEach { group ->
            val words = known.filter { it.group == group }
            if (words.isEmpty()) return@forEach
            Text(
                stringResource(group.title),
                Modifier.padding(top = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                color = style.colors.muted,
            )
            words.forEach { word -> WordRow(word, word.chapter == challenge.chapter) { onPick(word.text) } }
        }
    }
}

@Composable
private fun WordRow(
    word: Word,
    new: Boolean,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    Column(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .background(style.colors.bg, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
    ) {
        Row {
            Text(
                word.text,
                Modifier.weight(1f).widthIn(min = 64.dp),
                color = style.colors.keyword,
                fontFamily = CodeFont,
                style = MaterialTheme.typography.titleSmall,
            )
            if (new) {
                Text(
                    stringResource(R.string.words_new),
                    color = style.colors.hint,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Text(stringResource(word.explanation), style = MaterialTheme.typography.bodyMedium)
        Text(
            word.example,
            Modifier.padding(top = 4.dp),
            color = style.colors.muted,
            fontFamily = CodeFont,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
