package codehax.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.content.RelayMap
import codehax.design.LocalStyle
import codehax.design.SettingsSheet
import codehax.design.ThemeButton
import codehax.design.ThemeId
import codehax.design.scanlines

/**
 * What the player has won and gathered. As on the map, how much is still to come is not said: only
 * a cleared act shows its total.
 *
 * @param map null until the saved progress has been read
 * @param transmissions how many of the story have arrived
 * @param unread one of them has not been seen
 * @param tools how many tools the player has made
 * @param toolkitNew tools can be made now and the player has not looked yet
 */
@Composable
fun ProfileScreen(
    map: RelayMap?,
    transmissions: Int,
    unread: Boolean,
    tools: Int,
    toolkitNew: Boolean,
    onStory: () -> Unit,
    onToolkit: () -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    onCodex: () -> Unit = {},
    /** How many of the Codex's words are unlocked, out of how many. */
    learned: Int = 0,
    words: Int = 0,
) {
    val style = LocalStyle.current
    var picking by rememberSaveable { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val title = stringResource(R.string.profile_title)
                Text(
                    if (style.id == ThemeId.TERMINAL) "> $title" else title,
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                ThemeButton { picking = true }
            }
            if (map == null) return@Column
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Tiles(map)
                Heading(R.string.profile_collection)
                Entry(
                    title = stringResource(R.string.profile_codex),
                    about = stringResource(R.string.profile_codex_about, learned, words),
                    onClick = onCodex,
                )
                Entry(
                    title = stringResource(R.string.profile_story),
                    about =
                        if (transmissions == 0) {
                            stringResource(R.string.profile_story_none)
                        } else {
                            pluralStringResource(R.plurals.profile_story_count, transmissions, transmissions)
                        },
                    badge = stringResource(R.string.profile_new).takeIf { unread },
                    onClick = onStory,
                )
                Entry(
                    title = stringResource(R.string.profile_toolkit),
                    about =
                        when {
                            !map.toolkitOpen -> stringResource(R.string.profile_toolkit_locked)
                            tools == 0 -> stringResource(R.string.profile_toolkit_none)
                            else -> pluralStringResource(R.plurals.profile_toolkit_count, tools, tools)
                        },
                    badge = stringResource(R.string.profile_new).takeIf { toolkitNew },
                    // It can be opened while locked, and says what it is for.
                    onClick = onToolkit,
                    dim = !map.toolkitOpen,
                )
                Heading(R.string.profile_acts)
                Acts(map)
                val side = map.sideNodes.count { it.solved }
                if (map.side.any { track -> !track.shut }) {
                    Entry(
                        title = stringResource(R.string.map_side_missions),
                        about = pluralStringResource(R.plurals.profile_side_solved, side, side),
                    )
                }
            }
        }
    }
    if (picking) SettingsSheet(theme, onThemeChange) { picking = false }
}

@Composable
private fun Tiles(map: RelayMap) {
    val all = map.nodes + map.sideNodes + map.bossNodes
    val won = map.stars
    val solved = all.count { it.solved }
    val three = all.count { it.stars == 3 }
    val tiles =
        listOf(
            "★ $won" to pluralStringResource(R.plurals.profile_stars, won, won),
            "$solved" to pluralStringResource(R.plurals.profile_solved, solved, solved),
            "$three" to pluralStringResource(R.plurals.profile_three, three, three),
        )
    // Large text does not fit three abreast.
    if (LocalDensity.current.fontScale > 1.3f) {
        tiles.forEachIndexed { i, (number, label) -> Tile(number, label, i == 0, Modifier.fillMaxWidth()) }
    } else {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.forEachIndexed { i, (number, label) ->
                Tile(number, label, i == 0, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun Tile(
    number: String,
    label: String,
    gold: Boolean,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    Column(
        modifier
            .background(style.colors.surface, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape)
            .padding(horizontal = 8.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            number,
            style = MaterialTheme.typography.headlineMedium,
            color = if (gold) style.colors.hint else style.colors.accent,
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = style.colors.muted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Heading(text: Int) =
    Text(
        stringResource(text),
        Modifier.padding(top = 10.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = LocalStyle.current.colors.muted,
    )

@Composable
private fun Acts(map: RelayMap) {
    val names = stringArrayResource(R.array.act_names)
    map.chapters.groupBy { it.act }.forEach { (act, chapters) ->
        val nodes = chapters.flatMap { it.nodes }
        val done = nodes.count { it.solved }
        val cleared = chapters.all { it.missing == 0 }
        val skipped = chapters.any { it.skipped } && done < nodes.size
        val locked = chapters.all { it.shut }
        Entry(
            title = stringResource(R.string.act_header, ACT_NUMBERS[act - 1], names[act - 1]),
            about =
                when {
                    locked -> stringResource(R.string.locked)
                    skipped -> stringResource(R.string.act_skipped, done, nodes.size)
                    cleared -> stringResource(R.string.powered, done, nodes.size)
                    else -> stringResource(R.string.powered_so_far, done)
                },
            filled = (done.toFloat() / nodes.size).takeUnless { locked },
            dim = locked,
        )
    }
}

/**
 * @param filled how much of the bar under it is lit; null for no bar
 * @param onClick null when it leads nowhere
 */
@Composable
private fun Entry(
    title: String,
    about: String,
    badge: String? = null,
    filled: Float? = null,
    dim: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val style = LocalStyle.current
    val colors = style.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, style.cardShape)
            .border(1.dp, colors.line, style.cardShape)
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .defaultMinSize(minHeight = 64.dp)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (dim) colors.muted else colors.text)
            Text(about, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            if (filled != null) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(colors.line, style.cardShape),
                ) {
                    Box(Modifier.fillMaxWidth(filled).height(6.dp).background(colors.accent, style.cardShape))
                }
            }
        }
        if (badge != null) {
            Text(
                badge,
                Modifier.border(1.dp, colors.hint, style.buttonShape).padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.hint,
            )
        }
        if (onClick != null) Text("›", Modifier.clearAndSetSemantics {}, color = colors.muted)
    }
}
