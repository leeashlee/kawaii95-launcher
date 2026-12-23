package app.kawaii95.launcher.programs

import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.theme.LocalTileIcon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import app.kawaii95.launcher.LauncherState
import app.kawaii95.launcher.components.BevelButton
import app.kawaii95.launcher.components.LetterIcon
import app.kawaii95.launcher.components.PixelAssetImage
import app.kawaii95.launcher.components.Tile
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.cached
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.pxSp
import app.kawaii95.launcher.util.px

/**
 * Every launchable app, A–Z, 9 per page (SPEC › Programs). Draws [appPage] rather than the
 * current one, so the page sliding out keeps its own apps.
 */
@Composable
fun ColumnScope.ProgramsContent(state: LauncherState, appPage: Int) {
    val t = LocalK95.current
    val onPage = state.appsOn(appPage)
    val current = appPage == state.appPage && state.pageFocused
    Box(Modifier.weight(1f)) {
    Win95Window("⌂ program manager", t.bar1, showButtons = true, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .cached()
                .padding(14.px),
            verticalArrangement = Arrangement.spacedBy(K95Size.TILE_GAP.px),
        ) {
            for (row in 0 until 3) {
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(K95Size.TILE_GAP.px),
                ) {
                    for (col in 0 until 3) {
                        val i = row * 3 + col
                        val app = onPage.getOrNull(i)
                        val cell = Modifier.weight(1f).fillMaxHeight()
                        if (app == null) {
                            Spacer(cell)
                        } else {
                            Tile(
                                keyNum = "${i + 1}",
                                label = app.label,
                                selected = current && state.appFocus == i,
                                pressed = current && state.pressed == i,
                                onClick = { state.launchApp(i) },
                                onLongClick = { state.editApp(i) },
                                modifier = cell,
                                iconSize = if (ScreenScale.tall) K95Size.TILE_ICON_TALL else K95Size.TILE_ICON,
                            ) { AppIcon(app) }
                        }
                    }
                }
            }
            Footer(state, appPage)
        }
    }
    if (state.decorationsOn) {
        Sticker(t.programDecorations.getOrNull(0), 44, Modifier.align(Alignment.TopEnd).offset((-86).px, (-14).px))
        Sticker(t.programDecorations.getOrNull(2), 40, Modifier.align(Alignment.CenterEnd).offset(14.px, 0.px))
    }
    }
}

@Composable
private fun Sticker(path: String?, sizePx: Int, modifier: Modifier) {
    path ?: return
    PixelAssetImage(path, sizePx, sizePx, modifier.size(sizePx.px))
}

/** An app's icon for the current theme, or a letter tile when it has none. */
@Composable
fun AppIcon(app: AppEntry) {
    val t = LocalK95.current
    val path = if (t.id == "girly") app.iconGirly else app.iconCamp
    if (path != null) {
        PixelAssetImage(path, LocalTileIcon.current, LocalTileIcon.current, Modifier.fillMaxSize())
    } else {
        LetterIcon(app.label, app.component.packageName)
    }
}

/** ◀ prev | page 1 / 4 | next ▶ */
@Composable
private fun Footer(state: LauncherState, appPage: Int) {
    val t = LocalK95.current
    val digits = SpanStyle(fontFamily = K95Fonts.numbers, fontSize = 30.pxSp)
    val pageLabel = buildAnnotatedString {
        append("page ")
        withStyle(digits) { append("${appPage + 1} / ${state.appPageCount}") }
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BevelButton("◀ prev", focused = false, onClick = { state.prevAppPage() })
        BasicText(pageLabel, style = k95Text(K95Fonts.title, 22, t.ink))
        BevelButton("next ▶", focused = false, onClick = { state.nextAppPage() })
    }
}

