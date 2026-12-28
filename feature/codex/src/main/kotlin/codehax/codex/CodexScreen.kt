package codehax.codex

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import codehax.content.Codex
import codehax.design.CodeFont
import codehax.design.DurationTokens
import codehax.design.LocalReducedMotion
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.codeSp
import codehax.design.inlineCode
import codehax.design.scanlines
import codehax.editor.colorCode
import kotlinx.coroutines.delay
import codehax.design.R as DesignR

/** How long the word about a locked entry stays. */
private const val NOTICE_MS = 2200L

/**
 * The in-game reference.
 *
 * @param overCode it lies over a challenge, which closing it goes back to
 */
@Composable
fun CodexScreen(
    state: CodexUiState,
    codex: Codex,
    shelf: CodexShelf,
    onEvent: (CodexEvent) -> Unit,
    onLesson: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    overCode: Boolean = false,
) {
    val style = LocalStyle.current
    val still = LocalReducedMotion.current
    BackHandler(onBack = onClose)
    val notify by rememberUpdatedState(onEvent)
    LaunchedEffect(state.locked) {
        if (state.locked != null) {
            delay(NOTICE_MS)
            notify(CodexEvent.NoticeShown)
        }
    }
    // Over a challenge it comes in; as a screen of its own it is simply there.
    val arrival = remember { Animatable(if (overCode && !still) 1f else 0f) }
    LaunchedEffect(Unit) { arrival.animateTo(0f, tween(DurationTokens.tabMs)) }
    val moved =
        Modifier.graphicsLayer {
            translationY = arrival.value * 24.dp.toPx()
            alpha = 1f - arrival.value
        }

    Surface(modifier.fillMaxSize().then(moved).scanlines(style), color = style.colors.bg) {
        BoxWithConstraints(Modifier.safeDrawingPadding().imePadding()) {
            // With little height or large text, the search and the tabs scroll away with the rest.
            val cramped = maxHeight < 480.dp || LocalDensity.current.fontScale > 1.3f
            Column(Modifier.fillMaxSize()) {
                Header(overCode, onClose)
                if (!cramped) Controls(state, onEvent)
                val shown = if (state.query.isBlank()) state.section else null
                AnimatedContent(
                    targetState = shown,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        if (still) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            (slideInHorizontally(tween(DurationTokens.tabMs)) { it / 8 } + fadeIn()) togetherWith
                                fadeOut(snap())
                        }
                    },
                    label = "section",
                ) { section ->
                    Entries(section, state, codex, shelf, onEvent, onLesson) {
                        if (cramped) item(key = "controls") { Controls(state, onEvent) }
                    }
                }
            }
            state.locked?.let { Notice(it, Modifier.align(Alignment.BottomCenter)) }
        }
    }
}

@Composable
private fun Header(
    overCode: Boolean,
    onClose: () -> Unit,
) {
    val style = LocalStyle.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!overCode) {
            IconButton(onClose) {
                Icon(painterResource(DesignR.drawable.ic_back), stringResource(R.string.codex_back))
            }
        }
        val title = stringResource(R.string.codex_title)
        Text(
            if (style.id == ThemeId.TERMINAL) "> $title" else title,
            Modifier.weight(1f).padding(horizontal = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        if (overCode) {
            IconButton(onClose) {
                Icon(painterResource(DesignR.drawable.ic_close), stringResource(R.string.codex_close))
            }
        }
    }
}

/** The search box, and the tabs when nothing is being searched for. */
@Composable
private fun Controls(
    state: CodexUiState,
    onEvent: (CodexEvent) -> Unit,
) {
    val style = LocalStyle.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { onEvent(CodexEvent.Searched(it)) },
            placeholder = { Text(stringResource(R.string.codex_search), color = style.colors.muted) },
            singleLine = true,
            shape = style.cardShape,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = style.colors.accent,
                    unfocusedBorderColor = style.colors.line,
                    focusedContainerColor = style.colors.surface,
                    unfocusedContainerColor = style.colors.surface,
                ),
            modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 620.dp).fillMaxWidth(),
        )
        if (state.query.isBlank()) {
            // Large text does not fit four abreast, so then they scroll.
            val large = LocalDensity.current.fontScale > 1.3f
            Row(
                Modifier.padding(top = 8.dp).fillMaxWidth().then(
                    if (large) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
                ),
            ) {
                CodexSection.entries.forEach { section ->
                    val on = state.section == section
                    Column(
                        (if (large) Modifier.width(IntrinsicSize.Max).widthIn(min = 120.dp) else Modifier.weight(1f))
                            .selectable(on, role = Role.Tab) { onEvent(CodexEvent.SectionSelected(section)) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.defaultMinSize(minHeight = 45.dp).padding(horizontal = 4.dp), Alignment.Center) {
                            Text(
                                stringResource(section.title),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (on) style.colors.accent else style.colors.muted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        val line = if (on) style.colors.accent else style.colors.bg
                        Box(Modifier.fillMaxWidth().height(3.dp).background(line))
                    }
                }
            }
        }
        if (state.query.isNotBlank()) Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = style.colors.line)
    }
}

/** @param section null shows what the search finds in all four */
@Composable
private fun Entries(
    section: CodexSection?,
    state: CodexUiState,
    codex: Codex,
    shelf: CodexShelf,
    onEvent: (CodexEvent) -> Unit,
    onLesson: (String) -> Unit,
    top: LazyListScope.() -> Unit,
) {
    val items =
        if (section != null) {
            items(section, "", codex, shelf)
        } else {
            CodexSection.entries.flatMap { each ->
                val found = items(each, state.query, codex, shelf)
                val name = stringResource(each.title)
                if (found.isEmpty()) found else listOf(Item.Heading(each.name, name, section = true)) + found
            }
        }
    val list = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        top()
        items(items, key = { it.id }) { item ->
            val width = Modifier.padding(horizontal = 16.dp).widthIn(max = 620.dp).fillMaxWidth()
            when (item) {
                is Item.Heading -> Heading(item, width)
                is Item.Row -> Entry(item, state.open == item.id, onEvent, onLesson, width.padding(top = 8.dp))
            }
        }
        if (items.isEmpty()) item(key = "none") { Nothing() }
    }
}

@Composable
private fun Heading(
    item: Item.Heading,
    modifier: Modifier,
) {
    val colors = LocalStyle.current.colors
    Text(
        item.text.uppercase(),
        modifier.padding(top = 16.dp).semantics { heading() },
        style = if (item.section) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
        color = if (item.section) colors.accent else colors.muted,
    )
}

@Composable
private fun Entry(
    row: Item.Row,
    open: Boolean,
    onEvent: (CodexEvent) -> Unit,
    onLesson: (String) -> Unit,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val locked = row.locked
    val about = if (locked == null) row.about else stringResource(R.string.codex_unlocks, chapterName(locked))
    val expanded = stringResource(if (open) R.string.codex_expanded else R.string.codex_collapsed)
    Column(
        modifier
            .background(colors.surface, style.cardShape)
            .border(1.dp, if (open) colors.accent else colors.line, style.cardShape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    when {
                        locked != null -> onEvent(CodexEvent.LockedTapped(locked))
                        row.details != null -> onEvent(CodexEvent.Toggled(row.id))
                        else -> row.lesson?.let(onLesson)
                    }
                }.defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .semantics(mergeDescendants = true) {
                    if (locked == null && row.details != null) stateDescription = expanded
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (locked != null) {
                Icon(painterResource(DesignR.drawable.ic_lock), null, Modifier.size(16.dp), tint = colors.muted)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = if (row.code) CodeFont else MaterialTheme.typography.titleSmall.fontFamily,
                    color =
                        when {
                            locked != null -> colors.muted
                            row.code -> colors.keyword
                            else -> colors.text
                        },
                )
                if (about != null) Text(about, style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            if (locked == null) {
                val mark =
                    when {
                        row.details == null -> "›"
                        open -> "▴"
                        else -> "▾"
                    }
                Text(mark, Modifier.clearAndSetSemantics {}, color = colors.muted)
            }
        }
        if (open && locked == null) row.details?.let { Details(it, onLesson) }
    }
}

@Composable
private fun Details(
    details: Details,
    onLesson: (String) -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val still = LocalReducedMotion.current
    val shown = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(DurationTokens.tabMs)) }
    Column(
        Modifier.fillMaxWidth().graphicsLayer { alpha = shown.value }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        details.text?.let { Text(inlineCode(it), style = MaterialTheme.typography.bodyMedium) }
        details.code?.let { Code(it) }
        details.wrong?.let {
            Text(
                "✘ " + stringResource(R.string.codex_wrong),
                style = MaterialTheme.typography.labelMedium,
                color = colors.fail,
            )
            Code(it)
        }
        details.right?.let {
            Text(
                "✔ " + stringResource(R.string.codex_right),
                style = MaterialTheme.typography.labelMedium,
                color = colors.pass,
            )
            Code(it)
        }
        details.lesson?.let { chapter ->
            OutlinedButton(
                onClick = { onLesson(chapter) },
                shape = style.buttonShape,
                border = BorderStroke(1.dp, colors.accent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    stringResource(R.string.codex_open_lesson, chapterName(chapter)),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Lines are not wrapped: they scroll sideways. */
@Composable
private fun Code(code: String) {
    val style = LocalStyle.current
    Text(
        colorCode(code, style.colors),
        Modifier
            .fillMaxWidth()
            .background(style.colors.editor, style.cardShape)
            .border(1.dp, style.colors.line, style.cardShape)
            .horizontalScroll(rememberScrollState())
            .padding(10.dp),
        style =
            TextStyle(
                fontFamily = CodeFont,
                fontSize = codeSp(13),
                lineHeight = codeSp(21),
                color = style.colors.text,
            ),
        softWrap = false,
    )
}

@Composable
private fun Nothing() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.codex_none), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.codex_none_text),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalStyle.current.colors.muted,
        )
    }
}

@Composable
private fun Notice(
    chapter: String,
    modifier: Modifier,
) {
    val style = LocalStyle.current
    Text(
        stringResource(R.string.codex_unlocks, chapterName(chapter)),
        modifier
            .padding(16.dp)
            .fillMaxWidth()
            .background(style.colors.surface, style.cardShape)
            .border(1.dp, style.colors.hint, style.cardShape)
            .padding(14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
    )
}
