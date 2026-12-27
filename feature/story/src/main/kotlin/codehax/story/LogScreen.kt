package codehax.story

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import codehax.content.Transmission
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.chapterNameResource
import codehax.design.language
import codehax.design.scanlines
import codehax.design.R as DesignR

/** One transmission that has arrived. */
data class LogEntry(
    val transmission: Transmission,
    val number: Int,
    val new: Boolean,
)

/**
 * Every transmission that has arrived, and what it takes to get the next one. How many are still to
 * come is not said, as on the map.
 *
 * @param nextChapter the id of the chapter to pass; null when the story is over
 */
@Composable
fun LogScreen(
    entries: List<LogEntry>,
    nextChapter: String?,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val style = LocalStyle.current
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        Column(Modifier.safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onBack) {
                    Icon(painterResource(DesignR.drawable.ic_back), stringResource(R.string.story_back))
                }
                val title = stringResource(R.string.story_log)
                Text(
                    if (style.id == ThemeId.TERMINAL) "> $title" else title,
                    Modifier.padding(start = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            HorizontalDivider(color = style.colors.line)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries, key = { it.transmission.id }) { entry -> Entry(entry) { onOpen(entry.transmission.id) } }
                if (nextChapter != null) item(key = "next") { Next(nextChapter) }
            }
        }
    }
}

@Composable
private fun Entry(
    entry: LogEntry,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    val title = if (language() == "es") entry.transmission.title.es else entry.transmission.title.en
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 72.dp)
            .background(style.colors.surface, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            entry.number.toString().padStart(2, '0'),
            Modifier.widthIn(min = 28.dp),
            style = MaterialTheme.typography.titleSmall,
            color = style.colors.accent,
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.story_replay),
                style = MaterialTheme.typography.bodySmall,
                color = style.colors.muted,
            )
        }
        if (entry.new) {
            Text(
                stringResource(R.string.story_new).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = style.colors.hint,
            )
        }
    }
}

@Composable
private fun Next(chapter: String) {
    val style = LocalStyle.current
    val name = chapterNameResource(chapter)?.let { stringResource(it) } ?: chapter
    Column(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 72.dp)
            .border(1.dp, style.colors.line, style.cardShape)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.story_next),
            style = MaterialTheme.typography.titleSmall,
            color = style.colors.muted,
        )
        Text(
            stringResource(R.string.story_next_needs, name),
            style = MaterialTheme.typography.bodySmall,
            color = style.colors.muted,
        )
    }
}
