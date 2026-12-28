package codehax.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** The places the player moves between from the bar. */
enum class HomeTab(
    val label: Int,
    val icon: Int,
) {
    MAP(R.string.nav_map, R.drawable.ic_map),
    SANDBOX(R.string.nav_sandbox, R.drawable.ic_sandbox),
    PROFILE(R.string.nav_profile, R.drawable.ic_profile),
}

/**
 * The bar under the screen of the chosen tab, or beside it where there is width to spare.
 *
 * @param news something on the profile has not been seen
 * @param bar false while the screen needs all the room
 */
@Composable
fun HomeShell(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    news: Boolean,
    bar: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = LocalStyle.current.colors
    val panels = remember { mutableStateListOf<() -> Unit>() }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.bg)) {
        val rail = maxWidth >= 600.dp
        // A bar above the keyboard would take the height the typing needs.
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        // On a phone an open panel takes the bar's place; the rail stays, dimmed.
        val shown = bar && (rail || (!typing && panels.isEmpty()))
        // The screen always sits at the same place in the tree, or hiding the bar would reset it.
        Row(Modifier.fillMaxSize()) {
            if (shown && rail) {
                Box(Modifier.width(84.dp)) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(colors.surface)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
                            ).selectableGroup(),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        HomeTab.entries.forEach {
                            Item(it, it == selected, news && it == HomeTab.PROFILE, Modifier.fillMaxWidth(), onSelect)
                        }
                    }
                    panels.lastOrNull()?.let { close ->
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clearAndSetSemantics {}
                                .background(Color.Black.copy(alpha = 0.4f))
                                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = close),
                        )
                    }
                }
                VerticalDivider(color = colors.line)
            }
            Column(Modifier.weight(1f)) {
                // What the bar covers is no longer an edge of the screen for what is beside it.
                val taken =
                    when {
                        !shown -> null
                        rail -> WindowInsetsSides.Start
                        else -> WindowInsetsSides.Bottom
                    }
                Box(
                    Modifier
                        .weight(1f)
                        .then(
                            if (taken == null) {
                                Modifier
                            } else {
                                Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(taken))
                            },
                        ),
                ) { CompositionLocalProvider(LocalOpenPanels provides panels) { content() } }
                if (shown && !rail) {
                    HorizontalDivider(color = colors.line)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                                ),
                            ).selectableGroup(),
                    ) {
                        HomeTab.entries.forEach {
                            Item(it, it == selected, news && it == HomeTab.PROFILE, Modifier.weight(1f), onSelect)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Item(
    tab: HomeTab,
    selected: Boolean,
    news: Boolean,
    modifier: Modifier,
    onSelect: (HomeTab) -> Unit,
) {
    val style = LocalStyle.current
    val colors = style.colors
    val name = stringResource(tab.label)
    val spoken = if (news) stringResource(R.string.nav_news, name) else name
    val color = if (selected) colors.accent else colors.muted
    Column(
        modifier
            .selectable(selected, role = Role.Tab) { onSelect(tab) }
            .defaultMinSize(minHeight = 64.dp)
            .padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier
                .width(56.dp)
                .height(28.dp)
                .background(if (selected) colors.accent.copy(alpha = 0.18f) else colors.surface, style.buttonShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(tab.icon), null, Modifier.size(22.dp), tint = color)
            if (news) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 12.dp)
                        .size(8.dp)
                        .background(colors.hint, CircleShape),
                )
            }
        }
        Text(name, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
