package codehax.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.content.Curriculum
import codehax.content.MapChapter
import codehax.content.MapNode
import codehax.content.RelayMap
import codehax.design.BottomPanel
import codehax.design.Cue
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.Playback
import codehax.design.SettingsSheet
import codehax.design.SprigDrone
import codehax.design.ThemeButton
import codehax.design.ThemeId
import codehax.design.chapterNameResource
import codehax.design.language
import codehax.design.part
import codehax.design.rememberCue
import codehax.design.scanlines
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import codehax.design.R as DesignR

/** One line of the list. */
private sealed interface Item {
    val key: String

    data object Guide : Item {
        override val key = "guide"
    }

    data class Act(
        val number: Int,
        val nodes: List<MapNode>,
        /** Every chapter has been passed, so how much there was in it is no secret any more. */
        val cleared: Boolean,
        val open: Boolean,
        /** Passed by the placement test and not yet solved. */
        val skipped: Boolean = false,
    ) : Item {
        override val key = actKey(number)
    }

    /** An act with nothing to play yet. */
    data class ShutAct(
        val number: Int,
        val nodes: List<MapNode>,
    ) : Item {
        override val key = "shut act $number"
    }

    data class Chapter(
        val chapter: MapChapter,
        val poweredIn: Boolean,
        val open: Boolean,
    ) : Item {
        override val key = chapterKey(chapter.id)
    }

    /** A chapter with nothing to play yet. */
    data class Shut(
        val chapter: MapChapter,
    ) : Item {
        override val key = "shut ${chapter.id}"
    }

    data class Node(
        val node: MapNode,
        val poweredIn: Boolean,
    ) : Item {
        override val key = node.id
    }

    /** The optional mission under the chapters of its act. */
    data class Boss(
        val boss: MapChapter,
        /** Still drawn locked. */
        val locked: Boolean,
    ) : Item {
        override val key = boss.id
    }

    /** The side missions before any of them has opened. */
    data class ShutSide(
        val nodes: List<MapNode>,
    ) : Item {
        override val key = "shut side"
    }

    data class Side(
        val tracks: List<MapChapter>,
    ) : Item {
        override val key = "side"
    }

    data class Track(
        val track: MapChapter,
        val open: Boolean,
        /** Still drawn locked: it has nothing to play, or its padlock has yet to open. */
        val shut: Boolean,
    ) : Item {
        override val key = trackKey(track.id)
    }

    /** The way into the lesson of an open track. */
    data class TrackLesson(
        val track: MapChapter,
    ) : Item {
        override val key = "lesson ${track.id}"
    }
}

private fun actKey(number: Int) = "act $number"

private fun chapterKey(id: String) = "chapter $id"

private fun trackKey(id: String) = "track $id"

private fun items(
    map: RelayMap,
    guide: Boolean,
    /** Chapters still drawn shut, until their padlock has opened. */
    opening: Set<String>,
    /** The acts and chapters the player left otherwise than they would be shown. */
    folds: Map<String, Boolean>,
): List<Item> =
    buildList {
        if (guide) add(Item.Guide)
        var powered = false
        map.chapters.groupBy { it.act }.forEach { (act, chapters) ->
            val nodes = chapters.flatMap { it.nodes }

            fun shut(chapter: MapChapter) = chapter.shut || chapter.id in opening
            if (chapters.all(::shut)) {
                add(Item.ShutAct(act, nodes))
                powered = false
                return@forEach
            }
            // An act that has been cleared is folded away until the player wants it.
            val cleared = chapters.all { it.missing == 0 }
            val actOpen = folds[actKey(act)] ?: !cleared
            val skipped = chapters.any { it.skipped } && !nodes.all { it.solved }
            add(Item.Act(act, nodes, cleared, actOpen, skipped))
            chapters.forEach { chapter ->
                if (shut(chapter)) {
                    if (actOpen) add(Item.Shut(chapter))
                    powered = false
                } else {
                    val open = folds[chapterKey(chapter.id)] ?: true
                    if (actOpen) add(Item.Chapter(chapter, powered, open))
                    chapter.nodes.forEach {
                        if (actOpen && open) add(Item.Node(it, powered))
                        powered = it.solved
                    }
                }
            }
            // Once it is open, folding the act away does not hide it.
            map.boss(act)?.let { boss ->
                val locked = shut(boss)
                if (actOpen || !locked) add(Item.Boss(boss, locked))
            }
        }
        addSide(map.side, opening, folds)
    }

/** The side missions, under the acts: tracks start folded so that they do not bury the map. */
private fun MutableList<Item>.addSide(
    tracks: List<MapChapter>,
    opening: Set<String>,
    folds: Map<String, Boolean>,
) {
    if (tracks.isEmpty()) return

    fun shut(track: MapChapter) = track.shut || track.id in opening
    if (tracks.all(::shut)) {
        add(Item.ShutSide(tracks.flatMap { it.nodes }))
        return
    }
    add(Item.Side(tracks))
    tracks.forEach { track ->
        val open = !shut(track) && folds[trackKey(track.id)] == true
        add(Item.Track(track, open, shut(track)))
        if (!open) return@forEach
        add(Item.TrackLesson(track))
        var powered = false
        track.nodes.forEach {
            add(Item.Node(it, powered))
            powered = it.solved
        }
    }
}

@Composable
fun RelayMapScreen(
    state: MapUiState,
    onEvent: (MapEvent) -> Unit,
    onOpen: (String) -> Unit,
    theme: ThemeId,
    onThemeChange: (ThemeId) -> Unit,
    /** The chapters that have a lesson, and whether it has yet to be read. */
    lessons: Map<String, Boolean> = emptyMap(),
    onLesson: (String) -> Unit = {},
    /** Whether an act or chapter is open, where the player chose otherwise than the map would. */
    folds: Map<String, Boolean> = emptyMap(),
    /** Remembers that choice, or forgets it when it is null. */
    onFold: (String, Boolean?) -> Unit = { _, _ -> },
    /** Opens the log of the story; no button when null. */
    onLog: (() -> Unit)? = null,
    /** Something in the log has not been seen. */
    unread: Boolean = false,
    /** The challenge the player has just come from, if any. */
    from: String? = null,
    /** Opens the player's tools; no button when null. */
    onToolkit: (() -> Unit)? = null,
    /** Tools can be made now and the player has not looked yet. */
    toolkitNew: Boolean = false,
) {
    val style = LocalStyle.current
    var picking by rememberSaveable { mutableStateOf(false) }
    var lockedOpen by rememberSaveable { mutableStateOf(false) }
    val map = state.map
    val still = LocalReducedMotion.current
    val changes = state.changes
    val fresh = changes.solved.isNotEmpty() || changes.unlocked.isNotEmpty()

    // One clock for the map: first the solved node blooms, then the new ones unlock.
    val bloomEnd = DurationTokens.nodeBloomMs.toFloat()
    val end = bloomEnd + DurationTokens.lockOpenMs
    val clock = remember(changes) { Animatable(if (fresh && !still) 0f else end) }
    val moment = state.moment
    // The full-screen moment waits for the bloom, and the padlock waits for the moment.
    val momentShown = moment != null && clock.value >= bloomEnd
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // A new act has already been shown opening, full screen.
    val opening =
        map?.takeIf { changes.clearedAct == null && clock.value < end }?.opening(changes.unlocked).orEmpty()
    val items = map?.let { items(it, style.id == ThemeId.RELAY, opening, folds) }.orEmpty()
    // A challenge to scroll to once what hides it has been opened.
    var goTo by remember { mutableStateOf<String?>(null) }
    // The locked side track the player asked about.
    var lockedTrack by rememberSaveable { mutableStateOf<String?>(null) }
    // The new side track being shown, whose padlock opens as the player watches.
    var revealing by remember { mutableStateOf<String?>(null) }
    val reveal = remember { Animatable(1f) }

    /** Where the node is, or the row that stands for it while it is locked or folded away. */
    fun indexOf(id: String) =
        // An act comes before its chapters and a chapter before its nodes, so the last one is the closest.
        items.indexOfLast { item ->
            when (item) {
                Item.Guide -> false
                is Item.Act -> item.nodes.any { it.id == id }
                is Item.Chapter -> item.chapter.nodes.any { it.id == id }
                is Item.Node -> item.node.id == id
                is Item.Boss -> item.boss.nodes.any { it.id == id }
                is Item.Shut -> item.chapter.nodes.any { it.id == id }
                is Item.ShutAct -> item.nodes.any { it.id == id }
                is Item.ShutSide -> item.nodes.any { it.id == id }
                is Item.Track -> item.track.nodes.any { it.id == id }
                is Item.Side, is Item.TrackLesson -> false
            }
        }

    LaunchedEffect(map != null) {
        // A new player starts at the top, where the story is.
        // Side missions are far below the main path, so the map goes back down to the one just left.
        val side = from?.takeIf { id -> map?.let { it.sideNodes + it.bossNodes }?.any { it.id == id } == true }
        val target =
            changes.solved.firstOrNull() ?: side ?: map?.takeIf { it.stars > 0 }?.next?.id
                ?: return@LaunchedEffect
        // Where the middle is can only be told once the list has been measured.
        snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
        list.show(indexOf(target), animate = false)
    }
    val cue = rememberCue()
    LaunchedEffect(clock, moment) {
        if (!fresh && moment == null) return@LaunchedEffect
        if (clock.value < bloomEnd) {
            clock.animateTo(bloomEnd, tween((bloomEnd - clock.value).toInt(), 0, LinearEasing))
        }
        if (moment != null) return@LaunchedEffect
        changes.unlocked.firstOrNull()?.let { list.show(indexOf(it), animate = !still) }
        if (changes.unlocked.isNotEmpty()) cue(Cue.UNLOCK)
        if (still) {
            clock.snapTo(end)
        } else {
            delay(DurationTokens.tabMs.toLong())
            clock.animateTo(end, tween((end - clock.value).toInt(), 0, LinearEasing))
        }
        if (fresh) onEvent(MapEvent.Animated)
    }
    LaunchedEffect(goTo, folds) {
        val id = goTo ?: return@LaunchedEffect
        list.show(indexOf(id), animate = !still)
        goTo = null
    }
    LaunchedEffect(revealing) {
        val id = revealing ?: return@LaunchedEffect
        list.show(items.indexOfFirst { it.key == trackKey(id) }, animate = !still)
        cue(Cue.UNLOCK)
        if (!still) reveal.animateTo(1f, tween(DurationTokens.lockOpenMs, 0, LinearEasing))
        onFold(trackKey(id), true)
        revealing = null
    }

    Surface(Modifier.fillMaxSize().scanlines(style), color = style.colors.bg) {
        // While something covers the map, a screen reader must not reach it.
        val covered =
            if (momentShown || lockedOpen || lockedTrack != null) Modifier.clearAndSetSemantics {} else Modifier
        Column(Modifier.safeDrawingPadding().then(covered)) {
            Header(map, onLog, unread, onToolkit, toolkitNew) { picking = true }
            HorizontalDivider(color = style.colors.line)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.failed -> Failed()
                    map == null -> Loading()
                    else ->
                        MapList(
                            map,
                            items,
                            list,
                            changes.solved,
                            changes.unlocked,
                            clock.value,
                            lessons,
                            onLesson,
                            { lockedOpen = true },
                            onFold,
                            revealing?.let { it to reveal.value },
                            { lockedTrack = it },
                        ) { node ->
                            if (node.open) {
                                onOpen(node.id)
                            } else {
                                lockedOpen = true
                            }
                        }
                }
            }
            HorizontalDivider(color = style.colors.line)
            if (map != null && state.newTracks.isNotEmpty() && clock.value >= end) {
                NewTracks(state.newTracks) {
                    val first = state.newTracks.first()
                    onEvent(MapEvent.TracksSeen)
                    scope.launch {
                        reveal.snapTo(if (still) 1f else 0f)
                        revealing = first
                    }
                }
            }
            Footer(map, state.failed, onOpen) { onEvent(MapEvent.Shown) }
        }
        if (lockedOpen && map != null) {
            WhyLocked(map, onClose = { lockedOpen = false }) { id ->
                lockedOpen = false
                val chapter = map.chapters.first { chapter -> chapter.nodes.any { it.id == id } }
                val act = map.chapters.filter { it.act == chapter.act }
                // Back to how the map shows it, unless that is folded away.
                onFold(actKey(chapter.act), true.takeIf { act.all { it.missing == 0 } })
                onFold(chapterKey(chapter.id), null)
                goTo = id
            }
        }
        val asked = map?.side?.find { it.id == lockedTrack }
        if (asked != null) {
            WhyTrackLocked(map, asked, onClose = { lockedTrack = null }) { id ->
                lockedTrack = null
                val chapter = map.chapterOf(id) ?: return@WhyTrackLocked
                val act = map.chapters.filter { it.act == chapter.act }
                onFold(actKey(chapter.act), true.takeIf { act.all { it.missing == 0 } })
                onFold(chapterKey(chapter.id), null)
                goTo = id
            }
        }
        if (momentShown && map != null) MomentOverlay(moment!!, map, onOpen) { onEvent(MapEvent.MomentClosed) }
    }
    if (picking) SettingsSheet(theme, onThemeChange) { picking = false }
}

private suspend fun LazyListState.show(
    index: Int,
    animate: Boolean,
) {
    if (index < 0) return
    // About the middle of the screen.
    val offset = -layoutInfo.viewportSize.height / 3
    if (animate) animateScrollToItem(index, offset) else scrollToItem(index, offset)
}

@Composable
private fun MomentOverlay(
    moment: Moment,
    map: RelayMap,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
) {
    when (moment) {
        is Moment.ActUnlocked ->
            Playback(ACT_UNLOCK_MS) { time, skip ->
                val nodes = map.nodes.filter { it.challenge.act == moment.cleared }
                val boss =
                    map
                        .boss(moment.cleared)
                        ?.nodes
                        ?.single()
                        ?.takeIf { it.open && !it.solved }
                val tryBoss =
                    boss?.let {
                        {
                            onClose()
                            onOpen(it.id)
                        }
                    }
                ActUnlockedScreen(moment.cleared, nodes, time, skip, onClose, tryBoss)
            }
        Moment.Restored -> Playback(RESTORED_MS) { time, skip -> RestoredScreen(map.nodes, time, skip, onClose) }
        is Moment.RegionRestored ->
            Playback(REGION_MS) { time, skip ->
                val nodes = map.nodes.filter { it.challenge.act == moment.act }
                val stars =
                    map
                        .boss(moment.act)
                        ?.nodes
                        ?.single()
                        ?.stars ?: 0
                RegionRestoredScreen(moment.act, nodes.size, stars, time, skip, onClose)
            }
    }
}

@Composable
private fun Header(
    map: RelayMap?,
    onLog: (() -> Unit)?,
    unread: Boolean,
    onToolkit: (() -> Unit)?,
    toolkitNew: Boolean,
    onTheme: () -> Unit,
) {
    val style = LocalStyle.current
    val large = LocalDensity.current.fontScale > 1.3f
    val title = stringResource(R.string.relay_map)

    @Composable
    fun name(modifier: Modifier) =
        Text(
            if (style.id == ThemeId.TERMINAL) "> $title" else title,
            modifier,
            style = MaterialTheme.typography.titleLarge,
        )

    @Composable
    fun actions() {
        if (map != null) {
            // Only what has been won: a total would tell how many challenges there are.
            Stars(map.nodes + map.sideNodes + map.bossNodes, MaterialTheme.typography.titleSmall, total = false)
        }
        if (onToolkit != null) {
            val label = if (toolkitNew) R.string.map_toolkit_new else R.string.map_toolkit
            DotButton(DesignR.drawable.ic_toolkit, stringResource(label), toolkitNew, onToolkit)
        }
        if (onLog != null) LogButton(unread, onLog)
        ThemeButton(onTheme)
    }
    val padding = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    val spacing = Arrangement.spacedBy(8.dp)
    if (large) {
        // Large text beside the buttons would break the name in the middle of a word.
        Column(padding) {
            name(Modifier)
            Row(
                Modifier.align(Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = spacing,
            ) { actions() }
        }
    } else {
        Row(padding, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) {
            name(Modifier.weight(1f))
            actions()
        }
    }
}

/** Opens the story so far, with a dot while there is something in it still to see. */
@Composable
private fun LogButton(
    unread: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(if (unread) R.string.map_story_new else R.string.map_story)
    DotButton(DesignR.drawable.ic_log, label, unread, onClick)
}

@Composable
private fun DotButton(
    icon: Int,
    label: String,
    dot: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    IconButton(onClick) {
        Box {
            Icon(painterResource(icon), label)
            if (dot) Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(colors.hint, CircleShape))
        }
    }
}

@Composable
private fun MapList(
    map: RelayMap,
    items: List<Item>,
    list: LazyListState,
    solved: List<String>,
    unlocked: List<String>,
    time: Float,
    lessons: Map<String, Boolean>,
    onLesson: (String) -> Unit,
    onShut: () -> Unit,
    onFold: (String, Boolean?) -> Unit,
    /** The side track being shown to the player, and how far its padlock has opened. */
    revealing: Pair<String, Float>?,
    onShutTrack: (String) -> Unit,
    onNode: (MapNode) -> Unit,
) {
    val colors = LocalStyle.current.colors
    val bloom = part(time, 0f, DurationTokens.nodeBloomMs.toFloat())
    val unlock =
        part(
            time,
            DurationTokens.nodeBloomMs.toFloat(),
            (DurationTokens.nodeBloomMs + DurationTokens.lockOpenMs).toFloat(),
        )
    val still = LocalReducedMotion.current
    val nextInTracks = map.side.mapNotNull { track -> track.nodes.firstOrNull { it.open && !it.solved }?.id }.toSet()
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
    ) {
        items(items, key = { it.key }) { item ->
            // What a padlock opens fades in, and the rows below make room for it.
            val moving =
                Modifier.animateItem(
                    fadeInSpec = if (still) null else tween(DurationTokens.tabMs),
                    placementSpec = if (still) null else tween(DurationTokens.tabMs),
                    fadeOutSpec = null,
                )
            Box(moving) {
                when (item) {
                    Item.Guide -> Guide(map)
                    is Item.Act ->
                        ActHeader(item, solved, bloom) {
                            // Only a choice that differs from what the map does by itself is kept.
                            val open = !item.open
                            onFold(item.key, open.takeIf { it == item.cleared })
                        }
                    is Item.ShutAct -> ShutActRow(item.number, onShut)
                    is Item.Shut ->
                        ShutChapterRow(
                            chapterName(item.chapter.id),
                            unlock = if (item.chapter.shut) 0f else unlock,
                            onShut,
                        )
                    is Item.Chapter -> {
                        val new = lessons[item.chapter.id].takeIf { item.chapter.open }
                        ChapterRow(
                            item.chapter,
                            item.open,
                            item.poweredIn,
                            new,
                            onToggle = { onFold(item.key, false.takeIf { item.open }) },
                        ) { onLesson(item.chapter.id) }
                    }
                    is Item.Node ->
                        NodeRow(
                            item.node,
                            NodeMotion(
                                bloom = if (item.node.id in solved) bloom else 1f,
                                unlock = if (item.node.id in unlocked) unlock else 1f,
                            ),
                            next = item.node.id == map.next?.id || item.node.id in nextInTracks,
                            poweredIn = item.poweredIn,
                        ) { onNode(item.node) }
                    is Item.Boss ->
                        BossCard(
                            item.boss,
                            item.locked,
                            unlock = if (item.boss.nodes.any { it.id in unlocked }) unlock else 0f,
                        ) { onNode(item.boss.nodes.single()) }
                    is Item.ShutSide -> ShutSideRow { onShutTrack(map.side.first().id) }
                    is Item.Side -> SideHeader(item.tracks)
                    is Item.Track -> {
                        val shown = revealing?.takeIf { it.first == item.track.id }?.second
                        val padlock =
                            when {
                                shown != null && shown < 1f -> shown
                                item.shut -> if (item.track.shut) 0f else unlock
                                else -> null
                            }
                        TrackRow(item.track, item.open, padlock, Curriculum.sideTrack(item.track.id)?.after) {
                            if (item.shut) {
                                onShutTrack(item.track.id)
                            } else {
                                onFold(item.key, true.takeIf { !item.open })
                            }
                        }
                    }
                    is Item.TrackLesson -> {
                        val new = lessons[item.track.id]
                        if (new != null) {
                            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.CenterEnd) {
                                LessonButton(new) { onLesson(item.track.id) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun chapterName(id: String): String = chapterNameResource(id)?.let { stringResource(it) } ?: id

/**
 * The name of a chapter over its stars, with the way into its lesson always to their right.
 *
 * @param new whether the lesson has yet to be read; null when there is none to open
 */
@Composable
private fun ChapterRow(
    chapter: MapChapter,
    open: Boolean,
    powered: Boolean,
    new: Boolean?,
    onToggle: () -> Unit,
    onLesson: () -> Unit,
) {
    val colors = LocalStyle.current.colors
    Row(
        Modifier
            .fillMaxWidth()
            .cable(colors.line, colors.accent, powered, powered, 0.dp)
            .padding(start = DOT + 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .folding(open, onToggle)
                .defaultMinSize(minHeight = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chevron(open)
            Column {
                Text(
                    chapterName(chapter.id).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                )
                Stars(chapter.nodes, MaterialTheme.typography.labelMedium, total = true)
            }
        }
        if (new != null) LessonButton(new, onLesson)
    }
}

/** With very large text only the book fits beside the name, and a dot marks a lesson yet to be read. */
@Composable
private fun LessonButton(
    new: Boolean,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val large = LocalDensity.current.fontScale > 1.3f
    val spoken = stringResource(if (new) R.string.lesson_new else R.string.lesson)
    OutlinedButton(
        onClick = onClick,
        shape = style.buttonShape,
        border = BorderStroke(1.dp, if (new) colors.hint else colors.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (new) colors.hint else colors.text),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier =
            Modifier
                .defaultMinSize(minWidth = if (large) 56.dp else 96.dp, minHeight = 48.dp)
                .semantics { contentDescription = spoken },
    ) {
        // The description above says it all, without the book and the dot.
        Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(if (large) R.string.lesson_icon else R.string.lesson_button))
            if (new) {
                Text(
                    if (large) "●" else stringResource(R.string.lesson_mark_new),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun Guide(map: RelayMap) {
    val style = LocalStyle.current
    val text =
        when {
            map.stars == 0 -> R.string.sprig_new
            map.complete -> R.string.sprig_done
            else -> R.string.sprig_going
        }
    Row(
        Modifier.padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SprigDrone()
        Text(
            stringResource(text),
            Modifier.background(style.colors.surface, style.cardShape).padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActHeader(
    act: Item.Act,
    fresh: List<String>,
    bloom: Float,
    onToggle: () -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val done = act.nodes.count { it.solved }
    // The bar grows by the newly solved nodes while they bloom.
    val before = act.nodes.count { it.solved && it.id !in fresh }
    val filled = (before + (done - before) * bloom) / act.nodes.size
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().folding(act.open, onToggle).defaultMinSize(minHeight = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chevron(act.open)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        R.string.act_header,
                        ACT_NUMBERS[act.number - 1],
                        stringArrayResource(R.array.act_names)[act.number - 1],
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stars(act.nodes, MaterialTheme.typography.titleSmall, total = act.cleared)
                    Text(
                        if (act.skipped) {
                            stringResource(R.string.act_skipped, done, act.nodes.size)
                        } else if (act.cleared) {
                            stringResource(R.string.powered, done, act.nodes.size)
                        } else {
                            stringResource(R.string.powered_so_far, done)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
        }
        Box(
            Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(6.dp)
                .background(colors.line, style.cardShape),
        ) {
            Box(Modifier.fillMaxWidth(filled).height(6.dp).background(colors.accent, style.cardShape))
        }
    }
}

/** Makes a row open and close what is under it, and say which of the two it is. */
@Composable
private fun Modifier.folding(
    open: Boolean,
    onToggle: () -> Unit,
): Modifier {
    val state = stringResource(if (open) R.string.map_expanded else R.string.map_collapsed)
    return clickable(role = Role.Button, onClick = onToggle).semantics { stateDescription = state }
}

/** Points right while closed and down while open. */
@Composable
private fun Chevron(open: Boolean) {
    val turn by animateFloatAsState(
        if (open) 90f else 0f,
        tween(if (LocalReducedMotion.current) 0 else DurationTokens.tabMs),
        label = "chevron",
    )
    Text(
        "▸",
        Modifier.graphicsLayer { rotationZ = turn }.clearAndSetSemantics {},
        style = MaterialTheme.typography.titleMedium,
        color = LocalStyle.current.colors.accent,
    )
}

/** The stars won among [nodes], and with [total] how many there are to win. */
@Composable
internal fun Stars(
    nodes: List<MapNode>,
    textStyle: TextStyle,
    total: Boolean,
) {
    val won = nodes.sumOf { it.stars }
    val max = nodes.size * 3
    val spoken =
        if (total) {
            stringResource(R.string.total_stars, won, max)
        } else {
            pluralStringResource(R.plurals.stars_won, won, won)
        }
    Text(
        if (total) "★ $won/$max" else "★ $won",
        Modifier.semantics { contentDescription = spoken },
        style = textStyle,
        color = LocalStyle.current.colors.hint,
    )
}

@Composable
private fun Loading() {
    val style = LocalStyle.current
    val spoken = stringResource(R.string.loading)
    Column(
        Modifier.padding(start = DOT + 32.dp, end = 16.dp).semantics { contentDescription = spoken },
    ) {
        repeat(6) {
            Box(
                Modifier
                    .padding(
                        top = 20.dp,
                    ).fillMaxWidth()
                    .height(56.dp)
                    .background(style.colors.surface, style.cardShape),
            )
        }
    }
}

@Composable
private fun Failed() {
    val colors = LocalStyle.current.colors
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text("✘", style = MaterialTheme.typography.headlineLarge, color = colors.fail)
        Text(
            stringResource(R.string.load_failed),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.load_failed_text),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
    }
}

/** The button to carry on from where the player is. */
@Composable
private fun Footer(
    map: RelayMap?,
    failed: Boolean,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val style = LocalStyle.current
    val next = map?.next
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        when {
            failed -> MainButton(stringResource(R.string.retry), null, onClick = onRetry)
            map == null -> Box(Modifier.height(52.dp))
            next == null ->
                MainButton(
                    "✔ " + stringResource(R.string.all_powered),
                    stringResource(R.string.replay),
                    enabled = false,
                ) {}
            else -> {
                val title = if (language() == "es") next.challenge.title.es else next.challenge.title.en
                val label = if (map.stars == 0) R.string.start else R.string.resume
                MainButton(stringResource(label), title) { onOpen(next.id) }
            }
        }
    }
}

@Composable
internal fun MainButton(
    text: String,
    detail: String?,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val style = LocalStyle.current
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = style.buttonShape,
        colors =
            ButtonDefaults.buttonColors(
                disabledContainerColor = style.colors.surface,
                disabledContentColor = style.colors.muted,
            ),
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WhyLocked(
    map: RelayMap,
    onClose: () -> Unit,
    onGo: (String) -> Unit,
) {
    val (blocker, target) = map.blocker() ?: return
    val first = blocker.nodes.firstOrNull { !it.solved } ?: return
    val spanish = language() == "es"

    @Composable
    fun name(id: String) = chapterNameResource(id)?.let { stringResource(it) } ?: id
    BottomPanel(stringResource(R.string.still_locked), onClose) {
        Text(
            if (blocker.nodes.size == 1) {
                val title = if (spanish) first.challenge.title.es else first.challenge.title.en
                stringResource(R.string.solve_one, title, name(target.id))
            } else {
                stringResource(R.string.solve_more, blocker.missing, name(blocker.id), name(target.id))
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        MainButton(stringResource(R.string.go_there), null) { onGo(first.id) }
        OutlinedButton(
            onClick = onClose,
            shape = LocalStyle.current.buttonShape,
            border = BorderStroke(1.dp, LocalStyle.current.colors.line),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) { Text(stringResource(R.string.close)) }
    }
}
