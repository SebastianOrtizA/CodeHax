package codehax.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** How to close each [BottomPanel] now open; null where nothing needs to know. */
internal val LocalOpenPanels = compositionLocalOf<SnapshotStateList<() -> Unit>?> { null }

/**
 * A panel that slides up over the screen; a tap outside it closes it.
 *
 * @param side for wide screens: full height, coming in from the end
 */
@Composable
fun BottomPanel(
    title: String,
    onClose: () -> Unit,
    side: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalStyle.current
    val still = LocalReducedMotion.current
    val slide = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(DurationTokens.tabMs)) }
    BackHandler(onBack = onClose)
    // Tells whatever surrounds the screen, so that it gets out of the way too.
    val panels = LocalOpenPanels.current
    val close by rememberUpdatedState(onClose)
    DisposableEffect(panels) {
        val panel = { close() }
        panels?.add(panel)
        onDispose { panels?.remove(panel) }
    }

    Box(Modifier.fillMaxSize()) {
        // Takes the taps meant for what is behind.
        Box(
            Modifier
                .fillMaxSize()
                // First, or the tap stays visible to a screen reader as a button with no name.
                .clearAndSetSemantics {}
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
        val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
        Column(
            Modifier
                .then(
                    if (side) {
                        Modifier.align(Alignment.CenterEnd).width(360.dp).fillMaxHeight()
                    } else {
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 640.dp)
                    },
                ).graphicsLayer {
                    if (side) {
                        translationX = direction * slide.value * size.width
                    } else {
                        translationY = slide.value * size.height
                    }
                }.background(style.colors.surface, style.cardShape)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .semantics { paneTitle = title },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
