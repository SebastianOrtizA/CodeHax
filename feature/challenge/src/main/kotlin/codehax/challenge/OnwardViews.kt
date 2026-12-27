package codehax.challenge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.content.Onward
import codehax.design.LocalStyle
import codehax.design.chapterNameResource

/** The filled button: the next challenge, what has just opened, or back to the map. */
@Composable
private fun OnwardButton(
    onward: Onward,
    onNext: () -> Unit,
    onMap: () -> Unit,
    modifier: Modifier,
    detail: String? = null,
) {
    val label =
        stringResource(
            when (onward) {
                is Onward.Play -> R.string.challenge_next
                Onward.Celebrate -> R.string.challenge_see_opened
                Onward.Region -> R.string.challenge_see_region
                Onward.Map -> R.string.challenge_to_map
            },
        )
    Button(
        // What has opened is shown by the map.
        onClick = if (onward is Onward.Play) onNext else onMap,
        shape = LocalStyle.current.buttonShape,
        modifier = modifier.defaultMinSize(minHeight = 52.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, textAlign = TextAlign.Center)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun MapButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    OutlinedButton(
        onClick = onClick,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, style.colors.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = style.colors.text),
        modifier = modifier.defaultMinSize(minWidth = 88.dp, minHeight = 52.dp),
    ) { Text(label, textAlign = TextAlign.Center) }
}

/** The choices under the stars: where to go from a solved challenge. */
@Composable
internal fun OnwardChoices(
    onward: Onward,
    onNext: () -> Unit,
    onMap: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val detail =
            (onward as? Onward.Play)?.let { play ->
                val chapter = play.node.challenge.chapter
                if (play.newChapter) {
                    val name = chapterNameResource(chapter)?.let { stringResource(it) } ?: chapter
                    stringResource(R.string.challenge_new_chapter, name)
                } else {
                    play.node.challenge.title
                        .text()
                }
            }
        OnwardButton(onward, onNext, onMap, Modifier.fillMaxWidth(), detail)
        if (onward is Onward.Play) {
            MapButton(stringResource(R.string.challenge_to_map), onMap, Modifier.fillMaxWidth())
        }
    }
}

/** The same choices kept above the bottom bar, once the stars are closed. */
@Composable
internal fun OnwardBar(
    onward: Onward,
    onNext: () -> Unit,
    onMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val map = stringResource(R.string.challenge_map)
    when {
        onward !is Onward.Play -> OnwardButton(onward, onNext, onMap, modifier.fillMaxWidth())
        LocalDensity.current.fontScale > 1.3f ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OnwardButton(onward, onNext, onMap, Modifier.fillMaxWidth())
                MapButton(map, onMap, Modifier.fillMaxWidth())
            }
        else ->
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MapButton(map, onMap, Modifier)
                OnwardButton(onward, onNext, onMap, Modifier.weight(1f))
            }
    }
}
