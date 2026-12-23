package app.kawaii95.launcher.status

import app.kawaii95.launcher.util.artPx
import app.kawaii95.launcher.util.ScreenScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import app.kawaii95.launcher.util.dpx
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import android.text.format.DateFormat
import app.kawaii95.launcher.components.PixelGrid
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px
import app.kawaii95.launcher.util.pxSp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val STATUS_STRIP_HEIGHT = 38
private const val ICON_SCALE = 2 // icon grids are drawn at 2 screen px per pixel

/**
 * The launcher's own status bar (the system one is hidden while the launcher is in front).
 * Looks like the tray at the right end of a Win95 taskbar.
 */
@Composable
fun StatusStrip(label: String, showTime: Boolean, modifier: Modifier = Modifier) {
    val t = LocalK95.current
    val s by rememberPhoneStatus()
    if (ScreenScale.pillBar > 0) {
        PillStrip(label, showTime, s, modifier)
        return
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(STATUS_STRIP_HEIGHT.px)
            .win95Box(t.ground, t.ink, t.bevel, bevel = 2)
            .padding(start = 10.px, end = 4.px, top = 4.px, bottom = 4.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        StripLabel(label, 22, 30)
        // Sunken tray
        Row(
            Modifier
                .fillMaxHeight()
                .win95Box(t.ground, t.bevel, t.bevel, raised = false, border = 1, bevel = 2)
                .padding(horizontal = 8.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.px),
        ) {
            ModeIcons(s)
            SignalIcons(s)
            Battery(s.batteryPct, s.charging)
            BasicText("${s.batteryPct}%", style = k95Text(K95Fonts.numbers, 26, t.ink))
            if (showTime) StripTime(s)
        }
    }
}

/**
 * The strip on a phone with a camera pill: as tall as Settings › Top space asks, with one line level
 * with the pill: time and page name | signal, Wi-Fi, battery. There's no width left for alarm and do
 * not disturb, so those sit under the right half while they are on. It takes the plain strip's room
 * in the layout and grows upwards into the space SafeArea keeps free.
 */
@Composable
private fun PillStrip(label: String, showTime: Boolean, s: PhoneStatus, modifier: Modifier) {
    val t = LocalK95.current
    val room = STATUS_STRIP_HEIGHT.px
    Box(
        Modifier
            .layout { measurable, constraints ->
                val bar = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val height = room.roundToPx()
                layout(bar.width, height) { bar.place(0, height - bar.height) }
            }
            .then(modifier)
            .fillMaxWidth()
            .height(ScreenScale.pillBar.px)
            .drawBehind {
                val line = 2.dpx
                drawRect(t.ground)
                drawRect(t.bevel, Offset(0f, size.height - 2 * line), Size(size.width, line))
                drawRect(t.ink, Offset(0f, size.height - line), Size(size.width, line))
            }
            .padding(start = 14.px, end = 9.px),
    ) {
        // The pill sits a little below the middle of the bar.
        PillLine(Modifier.align(Alignment.CenterStart).padding(top = 10.px), gap = 6) {
            if (showTime) {
                StripTime(s, 24)
                StripLabel(label.substringAfter(' '), 14, 19) // without its icon, to fit
            } else StripLabel(label, 17, 24)
        }
        // The same sunken tray as the plain strip, with less room inside.
        PillLine(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 10.px)
                .height(26.px)
                .win95Box(t.ground, t.bevel, t.bevel, raised = false, border = 1, bevel = 2)
                .padding(horizontal = 5.px),
            gap = 4,
        ) {
            SignalIcons(s)
            Battery(s.batteryPct, s.charging)
            BasicText("${s.batteryPct}%", style = k95Text(K95Fonts.numbers, 24, t.ink), maxLines = 1, softWrap = false)
        }
        PillLine(Modifier.align(Alignment.BottomEnd).padding(end = 6.px, bottom = 6.px), gap = 6) { ModeIcons(s) }
    }
}

@Composable
private fun PillLine(modifier: Modifier, gap: Int, content: @Composable () -> Unit) = Row(
    modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(gap.px),
) { content() }

@Composable
private fun StripLabel(label: String, size: Int, digits: Int) {
    // Digits in the label switch to VT323 (SPEC: numbers always use VT323).
    val digitSize = digits.pxSp
    val styled = remember(label, digitSize) {
        buildAnnotatedString {
            label.forEach { c ->
                if (c.isDigit()) withStyle(SpanStyle(fontFamily = K95Fonts.numbers, fontSize = digitSize)) { append(c) }
                else append(c)
            }
        }
    }
    BasicText(styled, style = k95Text(K95Fonts.title, size, LocalK95.current.ink), maxLines = 1, softWrap = false)
}

@Composable
private fun StripTime(s: PhoneStatus, size: Int = 28) {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    val fmt = remember(is24) { SimpleDateFormat(if (is24) "H:mm" else "h:mm", Locale.US) }
    BasicText(fmt.format(Date(s.now)), style = k95Text(K95Fonts.numbers, size, LocalK95.current.ink))
}

/** Alarm and do not disturb, while they are on. */
@Composable
private fun ModeIcons(s: PhoneStatus) {
    val t = LocalK95.current
    if (s.alarmSet) PixelGrid(ALARM, t.ink, t.ink, ICON_SCALE)
    if (s.dnd) PixelGrid(DND, t.ink, t.ink, ICON_SCALE)
}

@Composable
private fun SignalIcons(s: PhoneStatus) {
    val t = LocalK95.current
    when {
        s.airplane -> PixelGrid(PLANE, t.ink, t.ink, ICON_SCALE)
        else -> CellBars(s.cellLevel, s.simPresent && s.inService)
    }
    s.wifiLevel?.let { lvl -> PixelGrid(WIFI, t.ink, t.bevel, ICON_SCALE) { d -> d <= lvl } }
}

// ---- pixel icons -------------------------------------------------------------------------
// Grids for PixelGrid: '.' = empty, '#' = always on, a digit = on when lit(digit) is true (levels).

private val WIFI = listOf(
    ".3333333.",
    "3.......3",
    "..22222..",
    ".2.....2.",
    "...111...",
    "....0....",
)
private val DND = listOf(
    "..###..",
    ".#...#.",
    "#.....#",
    "#.###.#",
    "#.....#",
    ".#...#.",
    "..###..",
)
private val ALARM = listOf(
    "#.....#",
    ".#####.",
    "#..#..#",
    "#..#..#",
    "#..##.#",
    "#.....#",
    ".#####.",
)
private val PLANE = listOf(
    "...#...",
    "...#...",
    "..###..",
    "#######",
    "...#...",
    "..###..",
    ".......",
)

private fun DrawScope.pixel(color: Color, x: Float, y: Float, p: Float) =
    drawRect(color, topLeft = Offset(x, y), size = Size(p, p))

/** Four rising bars; dim bars above the level. All dim with an X when there is no SIM or no service. */
@Composable
private fun CellBars(level: Int, sim: Boolean) {
    val t = LocalK95.current
    Box {
        Canvas(Modifier.size(16.artPx(), 14.artPx())) {
            val a = ScreenScale.artScale(1).toFloat()
            for (i in 0 until 4) {
                val barH = 4f + i * 3.33f
                val h = barH.toInt() * a // whole pixels
                drawRect(
                    if (sim && level > i) t.ink else t.bevel,
                    topLeft = Offset(i * 4f * a, size.height - h),
                    size = Size(3f * a, h),
                )
            }
            if (!sim) {
                // small x in the top-left corner
                for (k in 0 until 3) {
                    pixel(t.ink, k * 2f * a, k * 2f * a, 2f * a)
                    pixel(t.ink, (2 - k) * 2f * a, k * 2f * a, 2f * a)
                }
            }
        }
    }
}

/** Battery outline with a fill that follows the level; shade colors when charging or low. */
@Composable
private fun Battery(pct: Int, charging: Boolean) {
    val t = LocalK95.current
    Canvas(Modifier.size(28.artPx(), 14.artPx())) {
        val ink = t.ink
        val a = ScreenScale.artScale(1).toFloat()
        // body 24x14 with 2px outline, nub 2x6 on the right (in art pixels)
        drawRect(ink, Offset(0f, 0f), Size(24f * a, 2f * a))
        drawRect(ink, Offset(0f, 12f * a), Size(24f * a, 2f * a))
        drawRect(ink, Offset(0f, 0f), Size(2f * a, 14f * a))
        drawRect(ink, Offset(22f * a, 0f), Size(2f * a, 14f * a))
        drawRect(ink, Offset(24f * a, 4f * a), Size(2f * a, 6f * a))
        val inner = 18f
        val fillW = (inner * pct.coerceIn(0, 100) / 100f).toInt().toFloat().coerceAtLeast(if (pct > 0) 2f else 0f) * a
        val fill = when {
            charging -> t.bar1Shade
            pct <= 15 -> t.bar2Shade
            else -> ink
        }
        drawRect(fill, Offset(3f * a, 3f * a), Size(fillW, 8f * a))
    }
}
