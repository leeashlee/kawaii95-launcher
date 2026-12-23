package app.kawaii95.launcher.photos

import app.kawaii95.launcher.util.Keypad
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.kawaii95.launcher.components.MenuRow
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.dottedRing
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px

/** `#` on a photo frame: the frame's menu, drawn over the page. */
@Composable
fun BoxScope.FrameMenuWindow(menu: FrameMenu) {
    val t = LocalK95.current
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null) { menu.cancel() },
    )
    val full = menu.mode == FrameMenu.Mode.Pick
    Win95Window(
        when (menu.mode) {
            FrameMenu.Mode.Menu -> "✿ frame"
            FrameMenu.Mode.Pick -> "✿ pick a photo"
            FrameMenu.Mode.Move -> "✿ move frame to…"
        },
        t.bar2,
        showButtons = true,
        modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = K95Size.SCREEN_PADDING.px, vertical = if (full) 56.px else 0.px)
            .then(if (full) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.padding(14.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
            when (menu.mode) {
                FrameMenu.Mode.Menu -> {
                    FrameMenu.Row.entries.forEachIndexed { i, r ->
                        MenuRow("${i + 1}  ${menu.label(r)}", focused = menu.row == i, onClick = { menu.activate(r) })
                    }
                    Hint(Keypad.hint("Back closes", "Tap outside to close"))
                }
                FrameMenu.Mode.Pick -> {
                    PhotoGrid(menu.photos, menu.pickFocus, onPick = menu::pick)
                    Hint(Keypad.hint("OK shows it in this frame · Back", "Tap to show it in this frame"))
                }
                FrameMenu.Mode.Move -> {
                    if (menu.targets.isEmpty()) {
                        Hint("No free spot: remove a frame somewhere first.")
                    }
                    menu.targets.forEachIndexed { i, s ->
                        MenuRow("${i + 1}  ${menu.targetLabel(s)}", focused = menu.moveFocus == i, onClick = { menu.moveTo(s) })
                    }
                    Hint(Keypad.hint("Back", "Tap outside to go back"))
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    val t = LocalK95.current
    BasicText(text, style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
}

/** Thumbnails of [photos], [PHOTO_COLUMNS] across; the focused one stays on screen. */
@Composable
fun ColumnScope.PhotoGrid(photos: List<PhotoRef>, focus: Int, onPick: (Int) -> Unit) {
    val t = LocalK95.current
    val grid = rememberLazyGridState()
    LaunchedEffect(focus) {
        val info = grid.layoutInfo
        val visible = info.visibleItemsInfo.filter { it.offset.y >= 0 && it.offset.y + it.size.height <= info.viewportEndOffset }
        val rowStart = focus - focus % PHOTO_COLUMNS
        if (visible.isEmpty()) { grid.scrollToItem(rowStart); return@LaunchedEffect }
        val first = visible.first().index
        val last = visible.last().index
        if (focus < first) grid.scrollToItem(rowStart)
        else if (focus > last) {
            val rows = ((last - first) / PHOTO_COLUMNS).coerceAtLeast(0)
            grid.scrollToItem((rowStart - rows * PHOTO_COLUMNS).coerceAtLeast(0))
        }
    }
    if (photos.isEmpty()) {
        Hint("No photos yet: + add photo on the Photos page, or Settings › Photos.")
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(PHOTO_COLUMNS),
        state = grid,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.px),
        verticalArrangement = Arrangement.spacedBy(8.px),
    ) {
        itemsIndexed(photos, key = { _, p -> p.key }) { i, p ->
            val focused = i == focus
            Box(
                Modifier
                    .aspectRatio(1f)
                    .padding(4.px)
                    .dottedRing(focused, t.ring)
                    .win95Box(t.sky, t.ink, t.bevel, bevel = 0)
                    .padding(K95Size.BORDER.px)
                    .clickable { onPick(i) },
            ) {
                PhotoView(p, Modifier.fillMaxSize())
            }
        }
    }
}
