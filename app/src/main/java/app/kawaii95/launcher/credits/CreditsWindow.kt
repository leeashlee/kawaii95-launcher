package app.kawaii95.launcher.credits

import app.kawaii95.launcher.util.dpx
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import app.kawaii95.launcher.LauncherState
import app.kawaii95.launcher.components.BevelButton
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px

/** Start › Credits: a window over the current page. D-pad up/down scrolls, Back/OK closes. */
@Composable
fun BoxScope.CreditsWindow(state: LauncherState) {
    val t = LocalK95.current
    // Tap outside to close.
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null) { state.closeCredits() },
    )
    Win95Window(
        "♥ credits.txt",
        t.bar2,
        showButtons = true,
        modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = K95Size.SCREEN_PADDING.px, vertical = 70.px)
            .fillMaxSize(),
    ) {
        Column(Modifier.padding(14.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(state.creditsScroll),
                verticalArrangement = Arrangement.spacedBy(14.px),
            ) {
                BasicText(
                    "Kawaii 95 is made with these lovely assets. Thank you!",
                    style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink),
                )
                val context = LocalContext.current
                val shown = remember { Credits.filter { c -> c.asset == null || hasAsset(context, c.asset) } }
                shown.forEach { c -> CreditEntry(c) }
            }
            BevelButton(
                "OK",
                focused = true,
                onClick = { state.closeCredits() },
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

@Composable
private fun CreditEntry(c: Credit) {
    val t = LocalK95.current
    Column(
        Modifier
            .fillMaxWidth()
            // dotted line above each entry, like a text file divider
            .drawBehind {
                var x = 0f
                while (x < size.width) { drawRect(t.bevel, Offset(x, 0f), Size(2.dpx, 2.dpx)); x += 6.dpx }
            }
            .padding(top = 10.px),
        verticalArrangement = Arrangement.spacedBy(2.px),
    ) {
        BasicText(c.what, style = k95Text(K95Fonts.title, 22, t.ink))
        BasicText(c.name, style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
        c.by?.let { BasicText("by $it", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink)) }
        BasicText("✿ ${c.terms}", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
    }
}

/** True if the APK has this asset file or a non-empty folder of that name. */
private fun hasAsset(context: Context, path: String): Boolean = runCatching {
    val parent = path.substringBeforeLast('/', "")
    val name = path.substringAfterLast('/')
    name in context.assets.list(parent).orEmpty()
}.getOrDefault(false)
