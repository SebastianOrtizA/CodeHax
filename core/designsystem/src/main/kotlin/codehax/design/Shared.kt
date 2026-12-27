package codehax.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/** [text] with what is between backticks set as code. */
fun inlineCode(text: String): AnnotatedString =
    buildAnnotatedString {
        text.split('`').forEachIndexed { i, part ->
            if (i % 2 == 1) withStyle(SpanStyle(fontFamily = CodeFont)) { append(part) } else append(part)
        }
    }

/** One soft shake when an attempt fails. [onShown] is called once it is over. */
@Composable
fun rememberShake(
    failed: Boolean,
    onShown: () -> Unit,
): Animatable<Float, *> {
    val offset = remember { Animatable(0f) }
    val still = LocalReducedMotion.current
    LaunchedEffect(failed) {
        if (!failed) return@LaunchedEffect
        if (!still) {
            offset.animateTo(
                0f,
                keyframes {
                    durationMillis = DurationTokens.shakeMs
                    -9f at 60
                    8f at 120
                    -5f at 180
                    3f at 240
                },
            )
        }
        onShown()
    }
    return offset
}
