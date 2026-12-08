package app.kawaii95.launcher.home

import app.kawaii95.launcher.util.ScreenScale
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import app.kawaii95.launcher.LauncherState
import app.kawaii95.launcher.Page
import app.kawaii95.launcher.StartItem
import app.kawaii95.launcher.programs.AppIcon
import app.kawaii95.launcher.components.CoverAssetImage
import app.kawaii95.launcher.components.MenuRow
import app.kawaii95.launcher.components.PixelAssetImage
import app.kawaii95.launcher.components.PixelGif
import app.kawaii95.launcher.components.Taskbar
import app.kawaii95.launcher.components.Tile
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.cached
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.status.StatusStrip
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Home's windows (the frame around them is in LauncherRoot). */
@Composable
fun ColumnScope.HomeContent(state: LauncherState) {
    Box {
        ClockWindow(state.pet)
        if (state.decorationsOn) {
            Deco(0, 48, Modifier.align(Alignment.BottomStart).offset((-14).px, 26.px))
            Deco(2, 40, Modifier.align(Alignment.TopCenter).offset(20.px, (-16).px))
        }
    }
    MenuWindow(state, Modifier.weight(1f))
}

/** The critter sitting on the taskbar's right end; each page brings its own. */
@Composable
fun BoxScope.TaskbarDeco(state: LauncherState) {
    if (!state.decorationsOn) return
    val t = LocalK95.current
    val path = when (state.page) {
        Page.Home -> t.decorations.getOrNull(1)
        Page.Dial -> null // no stickers picked for Dial yet
        Page.Widgets -> t.widgetDecorations.getOrNull(1)
        Page.Tools -> t.toolDecorations.getOrNull(1)
        Page.Photos -> t.photoDecorations.getOrNull(1)
        Page.Programs -> t.programDecorations.getOrNull(1)
    } ?: return
    PixelAssetImage(path, 56, 56, Modifier.align(Alignment.TopEnd).offset(12.px, (-50).px).size(56.px))
}

@Composable
private fun Deco(index: Int, sizePx: Int, modifier: Modifier) {
    val t = LocalK95.current
    val path = t.decorations.getOrNull(index) ?: return
    PixelAssetImage(path, sizePx, sizePx, modifier.size(sizePx.px))
}

/** The clock + pet window; the lock screen shows it too, as ♥ lock.exe. */
@Composable
internal fun ClockWindow(pet: String, title: String = "♥ clock.exe") {
    val t = LocalK95.current
    val context = LocalContext.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60_000 - value % 60_000 + 50) // wake just after each minute starts
        }
    }
    val timeFmt = remember(DateFormat.is24HourFormat(context)) {
        SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Locale.US)
    }
    val dateFmt = remember { SimpleDateFormat("EEE · MMM dd", Locale.US) }

    val compact = ScreenScale.compact
    Win95Window(title, t.bar1, showButtons = true) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 18.px, end = 18.px, top = if (compact) 8.px else 14.px, bottom = if (compact) 8.px else 16.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.cached(), verticalArrangement = Arrangement.spacedBy(4.px)) {
                BasicText(
                    timeFmt.format(Date(now)),
                    style = if (compact) {
                        k95Text(K95Fonts.numbers, K95Size.Compact.CLOCK_HOME, t.ink, lineHeightPx = K95Size.Compact.CLOCK_LINE)
                    } else {
                        k95Text(K95Fonts.numbers, K95Size.CLOCK_HOME, t.ink, lineHeightPx = 92)
                    },
                )
                BasicText(dateFmt.format(Date(now)), style = k95Text(K95Fonts.body, K95Size.BODY, t.ink))
            }
            Box(
                Modifier
                    .size((if (compact) K95Size.Compact.PET_BOX else K95Size.PET_BOX).px)
                    .win95Box(t.sky, t.ink, t.sky, bevel = 0),
            ) {
                PixelGif("pets/$pet-idle.gif", scale = if (compact) K95Size.Compact.PET_SCALE else 3, modifier = Modifier.fillMaxSize().padding(bottom = 2.px))
            }
        }
    }
}

@Composable
private fun MenuWindow(state: LauncherState, modifier: Modifier) {
    val t = LocalK95.current
    Win95Window("✿ menu", t.bar2, modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .cached()
                .padding(if (ScreenScale.compact) 8.px else 14.px),
            verticalArrangement = Arrangement.spacedBy((if (ScreenScale.compact) 6 else K95Size.TILE_GAP).px),
        ) {
            for (row in 0 until 3) {
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(K95Size.TILE_GAP.px),
                ) {
                    for (col in 0 until 3) {
                        val i = row * 3 + col
                        val spec = state.tiles[i]
                        val app = state.tileApp(i) // the user's pick, if any
                        Tile(
                            keyNum = "${i + 1}",
                            label = app?.label ?: spec.label,
                            selected = state.pageFocused && state.focus == i,
                            pressed = state.pressed == i,
                            onClick = { state.activateTile(i) },
                            onLongClick = { state.openTilePicker(i) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            if (app != null) {
                                AppIcon(app)
                            } else {
                                PixelAssetImage(
                                    "${t.iconDir}/${spec.icon}",
                                    K95Size.TILE_ICON,
                                    K95Size.TILE_ICON,
                                    Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
