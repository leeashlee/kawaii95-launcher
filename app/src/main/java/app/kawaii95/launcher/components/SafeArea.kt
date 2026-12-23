package app.kawaii95.launcher.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.util.px
import kotlin.math.ceil

/** Room kept at the bottom for rounded corners, on screens that also need top space. */
private const val CORNER_SPACE = 28

/**
 * Keeps [content] clear of what covers the screen: a camera hole at the top, rounded corners and
 * an on-screen navigation bar at the bottom. [setting] is Settings › Top space in design px; -1 asks
 * Android for the camera hole's height (some ROMs don't know about it, hence the setting).
 * The top is filled like the status strip, so the hole sits in a plain bar; around a camera pill
 * the strip itself moves up there (ScreenScale.pillBar). Both spaces are 0 on the AT-M140.
 */
@Composable
fun SafeArea(setting: Int, content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    val cutout = WindowInsets.displayCutout.getTop(density)
    SideEffect { ScreenScale.setTop(setting, ceil(cutout / ScreenScale.ui).toInt()) }
    val top = ScreenScale.topSpace
    val nav = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val bottom = if (top > 0) maxOf(nav, CORNER_SPACE.px) else nav
    Column(Modifier.fillMaxSize().padding(bottom = bottom)) {
        if (top > 0) Box(Modifier.fillMaxWidth().height(top.px).background(LocalK95.current.ground))
        Box(Modifier.weight(1f).fillMaxWidth(), content = content)
    }
}
