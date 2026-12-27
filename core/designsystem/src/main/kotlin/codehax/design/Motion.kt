package codehax.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/** How far [value] is from [from] to [to], between 0 and 1. */
fun part(
    value: Float,
    from: Float,
    to: Float,
): Float = ((value - from) / (to - from)).coerceIn(0f, 1f)

/**
 * Plays a moment from start to end; [content] draws it at a time in milliseconds. Calling `skip` goes
 * to the end, and with reduced motion it starts there.
 */
@Composable
fun Playback(
    duration: Int,
    content: @Composable (time: Float, skip: () -> Unit) -> Unit,
) {
    val still = LocalReducedMotion.current
    val clock = remember { Animatable(if (still) duration.toFloat() else 0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { clock.animateTo(duration.toFloat(), tween(duration - clock.value.toInt(), 0, LinearEasing)) }
    content(clock.value) { scope.launch { clock.snapTo(duration.toFloat()) } }
}
