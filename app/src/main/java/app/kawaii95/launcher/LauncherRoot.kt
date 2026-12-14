package app.kawaii95.launcher

import app.kawaii95.launcher.util.dpx
import app.kawaii95.launcher.util.ScreenScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import app.kawaii95.launcher.components.CoverAssetImage
import app.kawaii95.launcher.components.MenuRow
import app.kawaii95.launcher.components.PageCarousel
import app.kawaii95.launcher.components.Taskbar
import app.kawaii95.launcher.credits.CreditsWindow
import app.kawaii95.launcher.dial.DIAL_PAGES
import app.kawaii95.launcher.dial.DialContent
import app.kawaii95.launcher.dial.DialMenuWindow
import app.kawaii95.launcher.dial.HoldChip
import app.kawaii95.launcher.programs.AppEditorWindow
import app.kawaii95.launcher.components.cached
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.home.HomeContent
import app.kawaii95.launcher.home.TaskbarDeco
import app.kawaii95.launcher.programs.ProgramsContent
import app.kawaii95.launcher.photos.FrameMenuWindow
import app.kawaii95.launcher.photos.PhotosContent
import app.kawaii95.launcher.settings.SettingsWindow
import app.kawaii95.launcher.status.StatusStrip
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px
import app.kawaii95.launcher.widgets.ToolsContent
import app.kawaii95.launcher.widgets.WidgetsContent

/** The launcher's pages plus the Start menu, which works on every page. */
@Composable
fun LauncherRoot(state: LauncherState) {
    Box(Modifier.fillMaxSize()) {
        Background(if (state.wallpaperOn) state.wallpaperPath else null, Modifier.fillMaxSize().cached())
        // Phones with an on-screen navigation bar (many flip phones have soft keys): the wallpaper
        // runs behind it, but the pages and windows stop above it so it never covers the taskbar.
        // On phones without one (the AT-M140) the inset is 0.
        Box(Modifier.fillMaxSize().navigationBarsPadding()) {
            PageFrame(state)
            if (state.startOpen) StartMenu(state)
            if (state.creditsOpen) CreditsWindow(state)
            state.editor?.let { AppEditorWindow(it) }
            state.settingsPanel?.let { SettingsWindow(it) }
            state.frameMenu?.let { FrameMenuWindow(it) }
            state.dialMenu?.let { DialMenuWindow(it) }
            state.holdDial.pending.takeIf { it.isNotEmpty() }?.let { HoldChip(it) }
        }
    }
}

private const val SWIPE_PX = 80f

/** What the content area shows: a launcher page, and for Programs / Dial which of its sub-pages. */
private data class PageKey(val page: Page, val appPage: Int) {
    /** Left-to-right position among the [shown] pages, so a slide knows its direction. */
    fun pos(shown: List<Page>) = shown.indexOf(page) * 1000 + appPage
}

/**
 * What every page shares: our status strip on top, the taskbar pinned to the bottom, and the
 * page's windows in between. Those stay put; only the windows slide when the page changes
 * (including Programs' app pages), like flipping through a carousel.
 * A horizontal swipe on the content flips pages.
 */
@Composable
private fun PageFrame(state: LauncherState) {
    Column(Modifier.fillMaxSize()) {
        StatusStrip(label = state.page.label, showTime = state.page.showTime, modifier = Modifier.cached())
        Column(
            Modifier
                .fillMaxSize()
                .padding(K95Size.SCREEN_PADDING.px),
            verticalArrangement = Arrangement.spacedBy(K95Size.WINDOW_GAP.px),
        ) {
            // Every page in ring order, Programs' and Dial's sub-pages included.
            val ring = state.visiblePages().flatMap { page ->
                when (page) {
                    Page.Programs -> List(state.appPageCount) { PageKey(page, it) }
                    Page.Dial -> List(DIAL_PAGES) { PageKey(page, it) }
                    else -> listOf(PageKey(page, 0))
                }
            }
            val target = PageKey(
                state.page,
                when (state.page) {
                    Page.Programs -> state.appPage
                    Page.Dial -> state.dialPage
                    else -> 0
                },
            )
            val at = ring.indexOf(target)
            PageCarousel(
                target = target,
                // Next first: it is the likelier move.
                neighbours = if (at < 0) emptyList() else {
                    listOf(ring[(at + 1) % ring.size], ring[(at - 1 + ring.size) % ring.size]).distinct() - target
                },
                direction = { old, new ->
                    // The shown pages form a ring: the first (Home) sits to the right of the last (Programs).
                    val shown = state.visiblePages()
                    when {
                        old.page == shown.last() && new.page == shown.first() -> 1
                        old.page == shown.first() && new.page == shown.last() -> -1
                        new.pos(shown) > old.pos(shown) -> 1
                        else -> -1
                    }
                },
                // Travel one content width plus the screen margin, so a page leaves exactly at the edge.
                gap = K95Size.SCREEN_PADDING.dpx.toInt(),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(state) {
                        var dx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dx = 0f },
                            onDragEnd = {
                                if (dx < -SWIPE_PX.dpx) state.swipe(forward = true)
                                else if (dx > SWIPE_PX.dpx) state.swipe(forward = false)
                            },
                        ) { _, amount -> dx += amount }
                    },
            ) { key ->
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(K95Size.WINDOW_GAP.px),
                ) {
                    when (key.page) {
                        Page.Home -> HomeContent(state)
                        Page.Dial -> DialContent(state, key.appPage)
                        Page.Widgets -> WidgetsContent(state)
                        Page.Tools -> ToolsContent(state)
                        Page.Photos -> PhotosContent(state)
                        Page.Programs -> ProgramsContent(state, key.appPage)
                    }
                }
            }
            Box {
                val shown = state.visiblePages()
                Taskbar(
                    pageCount = shown.size,
                    pageIndex = shown.indexOf(state.page).coerceAtLeast(0),
                    startFocused = state.startOpen,
                    onStart = { if (state.startOpen) state.closeStart() else state.openStart() },
                    onBack = state::prevPage,
                    onNext = state::nextPage,
                    focus = state.taskbarFocus,
                    modifier = Modifier.cached(),
                )
                TaskbarDeco(state)
            }
        }
    }
}

@Composable
internal fun Background(wallpaper: String?, modifier: Modifier) {
    val t = LocalK95.current
    if (wallpaper != null) {
        CoverAssetImage(wallpaper, modifier)
    } else {
        Canvas(modifier) {
            drawRect(t.ground)
            val step = 16.dpx
            val r = 1.5f * ScreenScale.ui
            var y = step / 2
            while (y < size.height) {
                var x = step / 2
                while (x < size.width) {
                    drawCircle(t.dots, radius = r, center = Offset(x, y)); x += step
                }
                y += step
            }
        }
    }
}

@Composable
private fun BoxScope.StartMenu(state: LauncherState) {
    val t = LocalK95.current
    // Tap outside to close.
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null) { state.closeStart() },
    )
    Win95Window(
        "✿ start",
        t.bar1,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(
                start = K95Size.SCREEN_PADDING.px,
                bottom = (K95Size.SCREEN_PADDING + K95Size.TASKBAR_HEIGHT + 6).px,
            )
            .width(330.px),
    ) {
        Column(Modifier.padding(6.px)) {
            state.startItems.forEachIndexed { i, item ->
                val label = when (item) {
                    StartItem.Settings -> "Settings…"
                    StartItem.Theme -> "Theme: ${t.name}"
                    StartItem.Credits -> "Credits"
                    StartItem.HomeApp -> "Home app…"
                    StartItem.Update -> "⬆ Update ${state.updates.available?.version.orEmpty()}"
                }
                MenuRow("${i + 1}  $label", focused = state.startFocus == i, onClick = { state.activateStart(item) })
            }
        }
    }
}
