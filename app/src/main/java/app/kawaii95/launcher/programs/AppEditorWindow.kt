package app.kawaii95.launcher.programs

import app.kawaii95.launcher.util.Keypad
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import app.kawaii95.launcher.art.UserArt
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import app.kawaii95.launcher.components.BevelButton
import app.kawaii95.launcher.components.LetterIcon
import app.kawaii95.launcher.components.MenuRow
import app.kawaii95.launcher.components.PixelAssetImage
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.dottedRing
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px

/** Programs › `#` (or long-press): an app's properties, drawn over the page. */
@Composable
fun BoxScope.AppEditorWindow(editor: AppEditor) {
    val t = LocalK95.current
    // Tap outside to close (or step back from the picker / rename).
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null) { editor.cancel() },
    )
    val full = editor.mode == AppEditor.Mode.Icons
    Win95Window(
        if (full) "✿ pick an icon" else "✎ properties",
        t.bar1,
        showButtons = true,
        modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = K95Size.SCREEN_PADDING.px, vertical = if (full) 56.px else 0.px)
            .then(if (full) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            // swallow taps inside the window
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        when (editor.mode) {
            AppEditor.Mode.Menu -> MenuPane(editor)
            AppEditor.Mode.Rename -> RenamePane(editor)
            AppEditor.Mode.Icons -> IconPane(editor)
        }
    }
}

@Composable
private fun Header(app: AppEntry) {
    val t = LocalK95.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
        Box(
            Modifier.size(72.px).win95Box(t.paper, t.ink, t.bevel),
            contentAlignment = Alignment.Center,
        ) {
            val path = if (t.id == "girly") app.iconGirly else app.iconCamp
            if (path != null) PixelAssetImage(path, K95Size.TILE_ICON, K95Size.TILE_ICON, Modifier.fillMaxSize())
            else LetterIcon(app.label, app.component.packageName)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.px)) {
            BasicText(app.label, style = k95Text(K95Fonts.title, 26, t.ink), maxLines = 1)
            if (app.label != app.sysLabel) {
                BasicText("(${app.sysLabel})", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink), maxLines = 1)
            }
        }
    }
}

@Composable
private fun MenuPane(editor: AppEditor) {
    val t = LocalK95.current
    Column(Modifier.padding(14.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
        Header(editor.app)
        Column {
            AppEditor.Row.entries.forEachIndexed { i, r ->
                val label = when (r) {
                    AppEditor.Row.Rename -> "Rename…"
                    AppEditor.Row.Icon -> "Change icon…"
                    AppEditor.Row.Reset -> if (editor.app.customized) "Reset to default" else "Reset (nothing changed)"
                    AppEditor.Row.AppInfo -> "App info…"
                    AppEditor.Row.Uninstall -> if (editor.canUninstall) "Uninstall…" else "Uninstall (system app)"
                }
                MenuRow(
                    "${i + 1}  $label",
                    focused = editor.row == i,
                    onClick = { editor.activate(r) },
                    enabled = editor.enabled(r),
                )
            }
        }
        BasicText(Keypad.hint("Back closes", "Tap outside to close"), style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
    }
}

@Composable
private fun RenamePane(editor: AppEditor) {
    val t = LocalK95.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.padding(14.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
        Header(editor.app)
        BasicText("New name (empty = default):", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
        Box(
            Modifier
                .fillMaxWidth()
                .win95Box(t.paper, t.ink, t.bevel, raised = false)
                .padding(horizontal = 10.px, vertical = 8.px),
        ) {
            BasicTextField(
                value = editor.name,
                // The keypad's OK can arrive as a typed new line (the keyboard app eats the key itself):
                // treat it as "save". Not singleLine, which would silently drop that new line.
                onValueChange = { v ->
                    if ('\n' in v.text) {
                        editor.name = v.copy(text = v.text.replace("\n", ""))
                        editor.saveName()
                    } else {
                        editor.name = v
                    }
                },
                maxLines = 1,
                textStyle = k95Text(K95Fonts.body, K95Size.BODY, t.ink),
                cursorBrush = SolidColor(t.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { editor.saveName() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.px, Alignment.End)) {
            BevelButton("Cancel", focused = false, onClick = { editor.cancel() })
            BevelButton("OK", focused = true, onClick = { editor.saveName() })
        }
    }
}

@Composable
private fun IconPane(editor: AppEditor) {
    val t = LocalK95.current
    val grid = rememberLazyGridState()
    // Keep the focused icon on screen while the D-pad moves.
    LaunchedEffect(editor.iconFocus) {
        val visible = grid.layoutInfo.visibleItemsInfo
        if (visible.isEmpty()) { grid.scrollToItem(editor.iconFocus); return@LaunchedEffect }
        val rowStart = editor.iconFocus - editor.iconFocus % PICKER_COLUMNS
        val fullyVisible = visible.filter { it.offset.y >= 0 && it.offset.y + it.size.height <= grid.layoutInfo.viewportEndOffset }
        val first = fullyVisible.minOfOrNull { it.index } ?: visible.first().index
        val last = fullyVisible.maxOfOrNull { it.index } ?: visible.last().index
        if (editor.iconFocus < first) grid.scrollToItem(rowStart)
        else if (editor.iconFocus > last) {
            val rows = ((last - first) / PICKER_COLUMNS).coerceAtLeast(0)
            grid.scrollToItem((rowStart - rows * PICKER_COLUMNS).coerceAtLeast(0))
        }
    }
    Column(Modifier.padding(12.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(PICKER_COLUMNS),
            state = grid,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.px),
            verticalArrangement = Arrangement.spacedBy(8.px),
        ) {
            item(key = "mine") {
                // "+ My picture…": shows your current picture when this app has one.
                val focused = editor.iconFocus == 0
                val now = if (t.id == "girly") editor.app.iconGirly else editor.app.iconCamp
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .padding(3.px)
                        .dottedRing(focused, t.ring)
                        .win95Box(if (focused) t.selected else t.paper, t.ink, t.bevel, raised = !focused)
                        .clickable { editor.pickMine() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (UserArt.isUser(now)) PixelAssetImage(now!!, K95Size.TILE_ICON, K95Size.TILE_ICON, Modifier.fillMaxSize())
                    else BasicText("+", style = k95Text(K95Fonts.title, 40, t.ink))
                }
            }
            itemsIndexed(editor.icons, key = { _, p -> p }) { idx, path ->
                val i = idx + 1
                val focused = i == editor.iconFocus
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .padding(3.px)
                        .dottedRing(focused, t.ring)
                        .win95Box(if (focused) t.selected else t.paper, t.ink, t.bevel, raised = !focused)
                        .clickable { editor.pickIcon(path) },
                    contentAlignment = Alignment.Center,
                ) {
                    PixelAssetImage(path, K95Size.TILE_ICON, K95Size.TILE_ICON, Modifier.fillMaxSize())
                }
            }
        }
        val name = if (editor.iconFocus == 0) "+ My picture…"
        else editor.icons.getOrNull(editor.iconFocus - 1)?.substringAfterLast('/')?.removeSuffix(".png").orEmpty()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText(name, style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink), maxLines = 1, modifier = Modifier.weight(1f))
            BasicText(
                "${editor.iconFocus + 1} / ${editor.icons.size + 1}",
                style = k95Text(K95Fonts.numbers, 26, t.ink),
            )
        }
    }
}
