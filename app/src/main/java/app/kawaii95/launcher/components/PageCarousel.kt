package app.kawaii95.launcher.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import kotlinx.coroutines.delay

/**
 * False for a page that is built ahead of time but not on screen. Anything that costs while idle
 * (animations, sensors, refreshes) must wait until this is true.
 */
val LocalOnScreen = compositionLocalOf { true }

private const val SLIDE_MS = 220
private const val PREPARE_DELAY_MS = 200L

private class Slide<K>(val from: K?, val dir: Int) {
    val progress = Animatable(if (from == null) 1f else 0f)
    var done by mutableStateOf(from == null)
}

/**
 * Shows [target] and slides between pages. Once a slide ends, the [neighbours] are composed and
 * measured (but not drawn) one at a time, so going to one of them only has to move it into view.
 *
 * [direction] is +1 when the new page comes in from the right, -1 from the left. [gap] is the extra
 * distance in screen px between the two pages while sliding.
 */
@Composable
fun <K : Any> PageCarousel(
    target: K,
    neighbours: List<K>,
    direction: (from: K, to: K) -> Int,
    gap: Int,
    modifier: Modifier = Modifier,
    content: @Composable (K) -> Unit,
) {
    val last = remember { arrayOfNulls<Any>(1) }
    val slide = remember(target) {
        @Suppress("UNCHECKED_CAST")
        val from = last[0] as K?
        last[0] = target
        Slide(from, if (from == null) 1 else direction(from, target))
    }
    var ready by remember { mutableStateOf(emptyList<K>()) }

    LaunchedEffect(slide, neighbours) {
        if (!slide.done) {
            // Start moving only after the new page's first (slowest) frame, so no motion is skipped.
            withFrameNanos {}
            withFrameNanos {}
            slide.progress.animateTo(1f, tween(SLIDE_MS, easing = FastOutSlowInEasing))
            slide.done = true
        }
        ready = ready.filter { it in neighbours || it == target }
        for (n in neighbours) {
            delay(PREPARE_DELAY_MS)
            if (n !in ready) ready = ready + n
        }
    }

    val from = slide.from.takeIf { !slide.done }
    val composed = (listOfNotNull(from, target) + ready).distinct()
    Layout(
        content = {
            for (k in composed) key(k) {
                CompositionLocalProvider(LocalOnScreen provides (k == target || k == from)) {
                    Box(Modifier.layoutId(k)) { content(k) }
                }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val pages = measurables.associate { it.layoutId to it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val travel = (constraints.maxWidth + gap) * slide.dir
            // Pages that aren't placed here are not drawn and get no input.
            if (from != null) pages[from]?.placeWithLayer(0, 0) { translationX = -travel * slide.progress.value }
            pages[target]?.placeWithLayer(0, 0) { translationX = travel * (1f - slide.progress.value) }
        }
    }
}
