package app.kawaii95.launcher.settings

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.util.Keypad
import app.kawaii95.launcher.util.GEAR
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.kawaii95.launcher.components.BevelButton
import app.kawaii95.launcher.components.CoverAssetImage
import app.kawaii95.launcher.components.MenuRow
import app.kawaii95.launcher.components.PixelGif
import app.kawaii95.launcher.components.PixelGrid
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.dottedRing
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.photos.PhotoGrid
import app.kawaii95.launcher.programs.AppIcon
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px

/** Start › Settings…, drawn over the current page like the other windows. */
@Composable
fun BoxScope.SettingsWindow(panel: SettingsPanel) {
    val t = LocalK95.current
    // Tap outside to close (or step back from a sub-pane).
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null) { panel.cancel() },
    )
    val title = when (panel.mode) {
        SettingsPanel.Mode.Menu -> "$GEAR settings.exe"
        SettingsPanel.Mode.Walls -> "✿ pick a wallpaper"
        SettingsPanel.Mode.Pets -> "♥ pick a pet"
        SettingsPanel.Mode.Tiles -> "✿ home tiles"
        SettingsPanel.Mode.TileApps -> "✿ tile ${panel.tileSlot + 1}: pick an app"
        SettingsPanel.Mode.RoleApps -> "✿ ${panel.role.label.lowercase()}"
        SettingsPanel.Mode.Weather -> "☁ weather"
        SettingsPanel.Mode.City -> "☁ weather city"
        SettingsPanel.Mode.Photos -> "✿ photos"
        SettingsPanel.Mode.RemoveFav -> "✿ remove photos"
        SettingsPanel.Mode.Permissions -> "$GEAR permissions"
        SettingsPanel.Mode.Pages -> "✿ pages"
    }
    val small = panel.mode == SettingsPanel.Mode.City
    Win95Window(
        title,
        t.bar1,
        showButtons = true,
        modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = K95Size.SCREEN_PADDING.px, vertical = if (small) 0.px else 40.px)
            .then(if (small) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
            // swallow taps inside the window
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.padding(12.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
            when (panel.mode) {
                SettingsPanel.Mode.Menu -> MenuPane(panel)
                SettingsPanel.Mode.Walls -> WallsPane(panel)
                SettingsPanel.Mode.Pets -> PetsPane(panel)
                SettingsPanel.Mode.Tiles -> TilesPane(panel)
                SettingsPanel.Mode.TileApps -> TileAppsPane(panel)
                SettingsPanel.Mode.RoleApps -> TileAppsPane(panel, role = true)
                SettingsPanel.Mode.Weather -> WeatherPane(panel)
                SettingsPanel.Mode.City -> CityPane(panel)
                SettingsPanel.Mode.Photos -> PhotosPane(panel)
                SettingsPanel.Mode.RemoveFav -> {
                    PhotoGrid(panel.removable, panel.favFocus, onPick = panel::removeFav)
                    Hint(Keypad.hint("OK", "Tapping") + " removes it: favourites lose the launcher's copy, folder photos and theme pictures are hidden" + Keypad.hint(" · Back", ""))
                }
                SettingsPanel.Mode.Permissions -> PermissionsPane(panel)
                SettingsPanel.Mode.Pages -> PagesPane(panel)
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    val t = LocalK95.current
    BasicText(text, style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
}

/** A value on the right of a row; digits in VT323. */
@Composable
private fun Value(text: String) {
    val t = LocalK95.current
    val numeric = text.isNotEmpty() && text.first().isDigit()
    BasicText(
        text,
        style = if (numeric) k95Text(K95Fonts.numbers, 30, t.ink) else k95Text(K95Fonts.body, K95Size.BODY, t.ink),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 8.px),
    )
}

@Composable
private fun Arrow(label: String, onClick: () -> Unit) {
    val t = LocalK95.current
    BasicText(
        label,
        style = k95Text(K95Fonts.title, 24, t.ink),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 12.px),
    )
}

/** Keeps [focus] on screen in a list moved by the D-pad. */
@Composable
private fun FollowFocus(list: LazyListState, focus: Int) {
    LaunchedEffect(focus) {
        val info = list.layoutInfo
        val visible = info.visibleItemsInfo.filter { it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset }
        if (visible.isEmpty()) { list.scrollToItem(focus); return@LaunchedEffect }
        val first = visible.first().index
        val last = visible.last().index
        if (focus < first) list.scrollToItem(focus)
        else if (focus > last) list.scrollToItem((focus - (last - first)).coerceAtLeast(0))
    }
}

@Composable
private fun ColumnScope.MenuPane(panel: SettingsPanel) {
    val list = rememberLazyListState()
    FollowFocus(list, panel.row)
    // Top space moves this window: scroll along, so the row being tapped stays under the finger.
    val top = ScreenScale.topSpace.px
    val topPx = with(LocalDensity.current) { top.toPx() }
    val lastTop = remember { floatArrayOf(topPx) }
    LaunchedEffect(topPx) {
        val moved = topPx - lastTop[0]
        lastTop[0] = topPx
        if (moved != 0f) list.scrollBy(moved)
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
        itemsIndexed(SettingsPanel.Row.entries) { i, r ->
            val num = if (i < 9) "${i + 1}" else " "
            MenuRow("$num  ${panel.label(r)}", focused = panel.row == i, onClick = { panel.activate(r) }) {
                val v = panel.value(r)
                // Without a D-pad, tappable ◀ ▶ around the number.
                val arrows = !Keypad.present && panel.adjustable(r)
                if (arrows) Arrow("◀") { panel.adjust(r, -1) }
                if (v.isNotEmpty()) Value(v)
                if (arrows) Arrow("▶") { panel.adjust(r, +1) }
            }
        }
    }
    Hint(
        if (!Keypad.present) "Tap to change · tap outside to close"
        else if (panel.adjustable(SettingsPanel.Row.entries[panel.row])) "◀ ▶ change · Back closes"
        else "OK changes · Back closes",
    )
}

@Composable
private fun ColumnScope.WallsPane(panel: SettingsPanel) {
    val t = LocalK95.current
    val grid = rememberLazyGridState()
    LaunchedEffect(panel.wallFocus) { grid.animateScrollToItem((panel.wallFocus - WALL_COLUMNS).coerceAtLeast(0)) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(WALL_COLUMNS),
        state = grid,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.px),
        verticalArrangement = Arrangement.spacedBy(8.px),
    ) {
        items(panel.walls.size + 2) { i ->
            val focused = i == panel.wallFocus
            Box(
                Modifier
                    .aspectRatio(0.6f)
                    .padding(4.px)
                    .dottedRing(focused, t.ring)
                    .win95Box(t.ground, t.ink, t.bevel, raised = false, bevel = 0)
                    .padding(2.px)
                    .clickable { panel.pickWall(i) },
                contentAlignment = Alignment.Center,
            ) {
                val mine = panel.myWall
                when {
                    i == 0 -> BasicText("none", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
                    i == SettingsPanel.MY_WALL && mine != null -> CoverAssetImage(mine, Modifier.fillMaxSize())
                    i == SettingsPanel.MY_WALL -> BasicText(
                        "+ My\npicture",
                        style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink).copy(textAlign = TextAlign.Center),
                    )
                    else -> CoverAssetImage(panel.wallThumb(panel.walls[i - 2]), Modifier.fillMaxSize())
                }
            }
        }
    }
    val name = when (panel.wallFocus) {
        0 -> "none"
        SettingsPanel.MY_WALL -> "My picture…"
        else -> panel.wallName(panel.walls[panel.wallFocus - 2])
    }
    Hint("${t.name}: $name · " + Keypad.hint("OK picks · Back", "tap to pick"))
}

@Composable
private fun ColumnScope.PetsPane(panel: SettingsPanel) {
    val t = LocalK95.current
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.px)) {
        panel.pets.chunked(PET_COLUMNS).forEachIndexed { r, rowPets ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.px)) {
                rowPets.forEachIndexed { c, pet ->
                    val i = r * PET_COLUMNS + c
                    val focused = i == panel.petFocus
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.px)
                            .dottedRing(focused, t.ring)
                            .win95Box(if (focused) t.selected else t.sky, t.ink, t.bevel, raised = !focused)
                            .clickable { panel.pickPet(i) },
                    ) {
                        // Only the focused pet moves (keeps the window light).
                        PixelGif("pets/$pet-idle.gif", scale = 2, animate = focused, modifier = Modifier.fillMaxSize().padding(bottom = 4.px))
                    }
                }
                repeat(PET_COLUMNS - rowPets.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
    Hint("${panel.pets.getOrNull(panel.petFocus).orEmpty()} · " + Keypad.hint("OK picks · Back", "tap to pick"))
}

@Composable
private fun ColumnScope.TilesPane(panel: SettingsPanel) {
    Column(Modifier.weight(1f)) {
        for (slot in 0 until 9) {
            MenuRow("${slot + 1}  ${panel.tileLabel(slot)}", focused = panel.tileSlot == slot, onClick = { panel.openTile(slot) }) {
                Value(if (panel.isTileChanged(slot)) "changed" else "default")
            }
        }
    }
    Hint(Keypad.hint("OK picks an app · Back", "Tap to pick an app"))
}

@Composable
private fun ColumnScope.TileAppsPane(panel: SettingsPanel, role: Boolean = false) {
    val pick: (Int) -> Unit = if (role) panel::pickRoleApp else panel::pickTileApp
    val t = LocalK95.current
    val list = rememberLazyListState()
    FollowFocus(list, panel.appFocus)
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
        item {
            MenuRow(if (role) "↺  default" else "↺  default tile", focused = panel.appFocus == 0, onClick = { pick(0) })
        }
        itemsIndexed(panel.apps, key = { _, a -> a.component.flattenToString() }) { i, app ->
            MenuRow("", focused = panel.appFocus == i + 1, onClick = { pick(i + 1) }) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.px),
                ) {
                    Box(Modifier.size(K95Size.TILE_ICON.px)) { AppIcon(app) }
                    BasicText(
                        app.label,
                        style = k95Text(K95Fonts.body, K95Size.BODY, t.ink),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    Hint(Keypad.hint("◀ ▶ jump · OK picks · Back", "Tap to pick"))
}

@Composable
private fun ColumnScope.WeatherPane(panel: SettingsPanel) {
    Column(Modifier.weight(1f)) {
        SettingsPanel.Source.entries.forEachIndexed { i, src ->
            MenuRow("${i + 1}  ${panel.sourceLabel(src)}", focused = panel.sourceFocus == i, onClick = { panel.pickSource(src) }) {
                if (panel.isSource(src)) Value("✓")
            }
        }
        Column(Modifier.padding(top = 14.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
            Hint("Weather comes from Open-Meteo: no account, nothing else is sent.")
            Hint("My location: Android's rough position (needs the location permission), checked only when the weather refreshes, at most every 30 minutes. It's rounded to about 1 km before it leaves the phone.")
        }
    }
    Hint(Keypad.hint("OK picks · Back", "Tap to pick"))
}

@Composable
private fun ColumnScope.CityPane(panel: SettingsPanel) {
    val t = LocalK95.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Hint("City name (empty = weather off).\nOnly weather.exe uses the internet.")
    Box(
        Modifier
            .fillMaxWidth()
            .win95Box(t.paper, t.ink, t.bevel, raised = false)
            .padding(horizontal = 10.px, vertical = 8.px),
    ) {
        BasicTextField(
            value = panel.city,
            // The keypad's OK can arrive as a typed new line: treat it as "save" (see AppEditorWindow).
            onValueChange = { v ->
                if ('\n' in v.text) {
                    panel.city = v.copy(text = v.text.replace("\n", ""))
                    panel.saveCity()
                } else {
                    panel.city = v
                }
            },
            maxLines = 1,
            textStyle = k95Text(K95Fonts.body, K95Size.BODY, t.ink),
            cursorBrush = SolidColor(t.ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { panel.saveCity() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
    panel.cityStatus?.let { Hint(it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.px, Alignment.End)) {
        BevelButton("Cancel", focused = false, onClick = { panel.cancel() })
        BevelButton("OK", focused = true, onClick = { panel.saveCity() })
    }
}

@Composable
private fun ColumnScope.PhotosPane(panel: SettingsPanel) {
    Column(Modifier.weight(1f)) {
        SettingsPanel.PhotoRow.entries.forEachIndexed { i, r ->
            MenuRow("${i + 1}  ${panel.photoLabel(r)}", focused = panel.photoRow == i, onClick = { panel.activatePhoto(r) }) {
                val v = panel.photoValue(r)
                if (v.isNotEmpty()) Value(v)
            }
        }
        Column(Modifier.padding(top = 14.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
            Hint("Favourites: picked with Android's photo picker; the launcher keeps a small copy of just those.")
            Hint("Folder: its photos follow your favourites, newest first. Pick it again to clear it.")
            Hint("Theme pictures: the theme's own art, after your photos (always shown while you have none).")
            Hint(Keypad.hint("On a frame, #", "Holding a frame") + " hides its photo or moves the frame to another page.")
        }
    }
    Hint(Keypad.hint("OK · Back", "Tap outside to go back"))
}

/** A Win95 checkbox: a sunken white square, ticked when [checked]. */
@Composable
private fun CheckBox(checked: Boolean) {
    val t = LocalK95.current
    Box(
        Modifier.padding(start = 8.px).size(26.px).win95Box(t.paper, t.ink, t.bevel, raised = false),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) PixelGrid(TICK, t.ink, t.ink, scale = 2)
    }
}

/** The Win95 checkbox tick, 7×7. */
private val TICK = listOf(
    "......#",
    ".....##",
    "#...###",
    "##.###.",
    "#####..",
    ".###...",
    "..#....",
)

@Composable
private fun ColumnScope.PagesPane(panel: SettingsPanel) {
    Column(Modifier.weight(1f)) {
        MenuRow("   ♥ Home", focused = false, onClick = {}) { Value("always") }
        HIDEABLE_PAGES.forEachIndexed { i, p ->
            MenuRow("${i + 1}  ${panel.pageLabel(p)}", focused = panel.pageFocus == i, onClick = { panel.togglePage(i) }) {
                CheckBox(panel.isPageShown(p))
            }
        }
        MenuRow("   ⌂ Programs", focused = false, onClick = {}) { Value("always") }
        Column(Modifier.padding(top = 14.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
            Hint("Hidden pages are skipped by " + Keypad.hint("the D-pad, swipes", "swipes") + ", the taskbar arrows and Back.")
            Hint("Home and Programs always stay: Programs is the way to every app.")
            if (Keypad.present) Hint("Dial hidden: holding a number still calls its saved contact.")
            Hint("Photo frames on a hidden page are kept and come back with it.")
        }
    }
    Hint(Keypad.hint("OK or 1–4 shows/hides · Back", "Tap to show or hide"))
}

@Composable
private fun ColumnScope.PermissionsPane(panel: SettingsPanel) {
    Column(Modifier.weight(1f)) {
        SettingsPanel.Perm.entries.forEachIndexed { i, p ->
            MenuRow("${i + 1}  ${panel.permLabel(p)}", focused = panel.permFocus == i, onClick = { panel.openPerm(p) }) {
                Value(if (panel.granted(p)) "allowed" else "off")
            }
        }
        Column(Modifier.padding(top = 14.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
            Hint("Step counter: steps.exe counts your steps.")
            Hint("Location: weather for where you are (optional).")
            Hint("Brightness: the control panel's Lite button.")
            Hint("Silent mode: lets the Sound button go silent (Do Not Disturb access).")
            Hint("Lock screen: \"Display over other apps\", so the lock skin can start.")
            Hint("Lock inbox: Notification access, for per-app counts only (never the text).")
        }
    }
    Hint(Keypad.hint("OK opens the system page · Back", "Tap to open the system page"))
}
