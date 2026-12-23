package app.kawaii95.launcher.dial

import androidx.compose.ui.text.style.TextAlign
import app.kawaii95.launcher.util.Keypad
import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.theme.LocalTileIcon
import app.kawaii95.launcher.util.dpx
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import app.kawaii95.launcher.LauncherState
import app.kawaii95.launcher.components.BevelButton
import app.kawaii95.launcher.components.LetterIcon
import app.kawaii95.launcher.components.MenuRow
import app.kawaii95.launcher.components.Tile
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px
import app.kawaii95.launcher.util.pxSp

const val DIAL_PAGES = 11

/** First slot (1-based) on grid page [dialPage]. */
fun firstSlotOf(dialPage: Int) = dialPage * 9 + 1

/**
 * ☎ dial.exe (SPEC › Dial, design/reference/Dial.dc.html): an LCD header, 9 slots in a 3×3 grid,
 * ◀ prev / next ▶. Draws [dialPage] rather than the current one, so the page sliding out keeps its slots.
 */
@Composable
fun ColumnScope.DialContent(state: LauncherState, dialPage: Int) {
    val t = LocalK95.current
    val current = dialPage == state.dialPage && state.pageFocused
    val first = firstSlotOf(dialPage)
    val entries = state.speedDial.entries
    Win95Window("☎ dial.exe", t.bar1, showButtons = true, modifier = Modifier.weight(1f).fillMaxWidth()) {
        Column(
            Modifier.fillMaxSize().padding(14.px),
            verticalArrangement = Arrangement.spacedBy(K95Size.TILE_GAP.px),
        ) {
            Header(first)
            for (row in 0 until 3) {
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(K95Size.TILE_GAP.px),
                ) {
                    for (col in 0 until 3) {
                        val i = row * 3 + col
                        val slot = first + i
                        val entry = entries[slot]
                        Tile(
                            keyNum = slot.toString().padStart(2, '0'),
                            label = entry?.name ?: "empty",
                            selected = current && state.dialFocus == i,
                            pressed = current && state.pressed == i,
                            onClick = { state.activateDialSlot(i) },
                            onLongClick = { state.assignDialSlot(i) },
                            iconSize = if (ScreenScale.tall) K95Size.AVATAR_TALL else K95Size.TILE_ICON,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            if (entry == null) EmptyAvatar() else LetterIcon(entry.name, entry.number)
                        }
                    }
                }
            }
            Footer(state)
        }
    }
}

/** The sky-blue LCD strip: "Speed dial    01–09 of 99". */
@Composable
private fun Header(first: Int) {
    val t = LocalK95.current
    val last = minOf(first + 8, LAST_SLOT)
    val digits = SpanStyle(fontFamily = K95Fonts.numbers, fontSize = 28.pxSp)
    val range = buildAnnotatedString {
        withStyle(digits) { append("%02d–%02d".format(first, last)) }
        append(" of ")
        withStyle(digits) { append("99") }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .win95Box(t.sky, t.ink, t.bevel, raised = false, bevel = 2)
            .padding(horizontal = 14.px, vertical = 6.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText("Speed dial", style = k95Text(K95Fonts.title, 26, t.ink))
        BasicText(range, style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
    }
}

/** An empty slot: a dashed box with a "+". */
@Composable
private fun EmptyAvatar() {
    val t = LocalK95.current
    Box(
        Modifier
            .size(LocalTileIcon.current.px)
            .drawBehind {
                val d = 2.dpx
                val dash = 6.dpx
                var x = 0f
                while (x < size.width) {
                    val w = minOf(dash, size.width - x)
                    drawRect(t.bevel, Offset(x, 0f), Size(w, d))
                    drawRect(t.bevel, Offset(x, size.height - d), Size(w, d))
                    x += dash * 2
                }
                var y = 0f
                while (y < size.height) {
                    val h = minOf(dash, size.height - y)
                    drawRect(t.bevel, Offset(0f, y), Size(d, h))
                    drawRect(t.bevel, Offset(size.width - d, y), Size(d, h))
                    y += dash * 2
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText("+", style = k95Text(K95Fonts.title, 32 * LocalTileIcon.current / K95Size.TILE_ICON, t.bevel))
    }
}

/** ◀ prev | hint | next ▶ */
@Composable
private fun Footer(state: LauncherState) {
    val t = LocalK95.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BevelButton("◀ prev", focused = false, onClick = { state.prevDialPage() })
        // Short on purpose: a longer hint squeezes "next ▶" onto two lines. Empty slots show their "+".
        BasicText(
            Keypad.hint("hold = call", "tap = call\nhold = change"),
            style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink).copy(textAlign = TextAlign.Center),
            maxLines = if (Keypad.present) 1 else 2,
        )
        BevelButton("next ▶", focused = false, onClick = { state.nextDialPage() })
    }
}

/** A [DialMenu] over the page. */
@Composable
fun BoxScope.DialMenuWindow(menu: DialMenu) {
    val t = LocalK95.current
    Box(
        Modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null) { menu.cancel() },
    )
    Win95Window(
        menu.title,
        t.bar2,
        showButtons = true,
        modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = K95Size.SCREEN_PADDING.px)
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.padding(14.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
            menu.message?.let { BasicText(it, style = k95Text(K95Fonts.body, K95Size.BODY, t.ink)) }
            menu.rows.forEachIndexed { i, label ->
                MenuRow("${i + 1}  $label", focused = menu.row == i, onClick = { menu.choose(i) })
            }
            BasicText(Keypad.hint("Back closes", "Tap outside to close"), style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
        }
    }
}

/** The "4_" chip while a held digit waits for a second one. */
@Composable
fun BoxScope.HoldChip(digit: String) {
    val t = LocalK95.current
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = (K95Size.SCREEN_PADDING + K95Size.TASKBAR_HEIGHT + 14).px)
            .win95Box(t.selected, t.ink, t.bevel, dropShadow = K95Size.DROP_SHADOW)
            .padding(horizontal = 16.px, vertical = 8.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.px),
    ) {
        BasicText("☎ ${digit}_", style = k95Text(K95Fonts.numbers, 44, t.ink, lineHeightPx = 40))
        Column {
            BasicText("2nd digit → slot ${digit}x", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
            BasicText("OK calls %02d · Back stops".format(digit.toInt()), style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
        }
    }
}
