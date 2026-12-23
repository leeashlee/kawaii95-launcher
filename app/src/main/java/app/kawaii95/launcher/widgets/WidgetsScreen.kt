package app.kawaii95.launcher.widgets

import app.kawaii95.launcher.util.Keypad
import app.kawaii95.launcher.util.GEAR
import app.kawaii95.launcher.util.ScreenScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kawaii95.launcher.LauncherState
import app.kawaii95.launcher.T_NOTES
import app.kawaii95.launcher.T_PHOTO
import app.kawaii95.launcher.W_PHOTO
import app.kawaii95.launcher.photos.PhotoSpot
import app.kawaii95.launcher.photos.Slot
import app.kawaii95.launcher.W_RADIO
import app.kawaii95.launcher.programs.AppRole
import app.kawaii95.launcher.W_STEPS
import app.kawaii95.launcher.W_WEATHER
import app.kawaii95.launcher.components.PixelAssetImage
import app.kawaii95.launcher.components.PixelGif
import app.kawaii95.launcher.components.PixelGrid
import app.kawaii95.launcher.components.ControlIcons
import app.kawaii95.launcher.components.LocalOnScreen
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.cached
import app.kawaii95.launcher.components.cachedWithMargin
import app.kawaii95.launcher.components.dottedRing
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px

// Widgets and Tools pages (SPEC › Widgets). Each window is one focus stop; the control panel
// has four. Data sources only run while the page is shown and the launcher is in front.

/** Runs [block] each time the launcher comes to the front, while this composable is shown. */
@Composable
internal fun WhileStarted(key: Any?, block: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val onScreen = LocalOnScreen.current
    LaunchedEffect(key, lifecycle, onScreen) {
        if (onScreen) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { block() }
    }
}

/** A window that is one focus stop: dotted ring when focused, tap to activate. */
@Composable
private fun WidgetWindow(
    title: String,
    bar: Color,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showButtons: Boolean = false,
    /** Keep as one texture (not for a window with an animation inside). */
    cache: Boolean = true,
    content: @Composable () -> Unit,
) {
    val t = LocalK95.current
    Win95Window(
        title,
        bar,
        showButtons = showButtons,
        modifier = modifier
            .then(if (cache) Modifier.cachedWithMargin(8) else Modifier)
            .dottedRing(focused, t.ring, offset = 5)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        content = content,
    )
}

/** Theme icon from the tile icon folder (Camp's are 96 px, Girly's 48 px: both shown at 96). */
@Composable
private fun ThemeIcon(name: String, sizePx: Int) {
    val t = LocalK95.current
    PixelAssetImage("${t.iconDir}/$name", sizePx, sizePx, Modifier.size(sizePx.px))
}

// ---- Widgets page ------------------------------------------------------------------------------

@Composable
fun ColumnScope.WidgetsContent(state: LauncherState) {
    val t = LocalK95.current
    val current = state.page == app.kawaii95.launcher.Page.Widgets && state.pageFocused
    WhileStarted(Unit) { state.weather.refresh() }
    WhileStarted(state.steps.permitted) { state.steps.watch() }

    Box {
        WeatherWindow(state, focused = current && state.widgetFocus == W_WEATHER)
        if (state.decorationsOn) {
            Sticker(t.widgetDecorations.getOrNull(0), 48, Modifier.align(Alignment.TopEnd).offset((-92).px, (-20).px))
        }
    }
    PhotoSpot(state, Slot.WidgetsSpot, current && state.widgetFocus == W_PHOTO)
    Row(
        Modifier.weight(1f).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(K95Size.WINDOW_GAP.px),
    ) {
        // A photo frame on this page leaves less room: smaller pet and icon.
        val compact = state.photos.hasFrame(Slot.WidgetsSpot) || ScreenScale.compact
        StepsWindow(state, current && state.widgetFocus == W_STEPS, compact, Modifier.weight(1f).fillMaxHeight())
        RadioWindow(state, current && state.widgetFocus == W_RADIO, compact, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun WeatherWindow(state: LauncherState, focused: Boolean) {
    val t = LocalK95.current
    val w = state.weather
    val now = w.now
    WidgetWindow("☁ weather.exe", t.bar1, focused, { state.activateWidget(W_WEATHER) }, showButtons = true) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.px, vertical = 12.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.px),
        ) {
            if (!w.enabled) {
                PixelAssetImage("weather/${t.id}/partly-day.png", 96, 96, Modifier.size(96.px))
                Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
                    BasicText("weather is off", style = k95Text(K95Fonts.title, 26, t.ink))
                    BasicText("turn it on in Settings", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
                }
                return@Row
            }
            val icon = now?.let { weatherIcon(it.code, it.isDay) } ?: "cloudy"
            PixelAssetImage("weather/${t.id}/$icon.png", 128, 128, Modifier.size(128.px))
            BasicText(
                now?.let { formatTemp(it.tempC, state.settings.fahrenheit) } ?: "--°",
                style = k95Text(K95Fonts.numbers, 100, t.ink),
            )
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.px),
            ) {
                val right = TextAlign.End
                BasicText(
                    w.status ?: now?.let { weatherText(it.code) } ?: "—",
                    style = k95Text(K95Fonts.body, K95Size.BODY, t.ink).copy(textAlign = right),
                )
                BasicText(airText(now?.aqi), style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink).copy(textAlign = right))
                BasicText(
                    w.placeLabel,
                    style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink).copy(textAlign = right),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StepsWindow(state: LauncherState, focused: Boolean, compact: Boolean, modifier: Modifier) {
    val t = LocalK95.current
    val s = state.steps
    val goal = state.settings.stepGoal
    WidgetWindow("♥ steps.exe", t.bar2, focused, { state.activateWidget(W_STEPS) }, modifier, cache = false) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.px, vertical = 10.px),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.px, Alignment.CenterVertically),
        ) {
            Box(Modifier.size(if (compact) 64.px else 96.px)) {
                // The pet walks here (steps!); idle elsewhere.
                PixelGif("pets/${state.pet}-walking.gif", scale = if (compact) 2 else 3, modifier = Modifier.fillMaxSize())
            }
            // Everything under the pet is one texture, so the pet's frames don't redraw the text.
            Column(
                Modifier.cached(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.px),
            ) {
            when {
                !s.hasSensor -> Note("no step\ncounter")
                !s.permitted -> Note(Keypad.hint("OK", "Tap") + " to start\ncounting")
                else -> {
                    val n = s.steps ?: 0
                    BasicText("$n", style = k95Text(K95Fonts.numbers, if (compact) 48 else 60, t.ink))
                    BasicText("steps today", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
                    ProgressBar(n.toFloat() / goal)
                    if (!compact) Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText("goal ", style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink))
                        BasicText("$goal", style = k95Text(K95Fonts.numbers, 26, t.ink))
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    val t = LocalK95.current
    BasicText(text, style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink, lineHeightPx = 28).copy(textAlign = TextAlign.Center))
}

@Composable
private fun ProgressBar(fraction: Float) {
    val t = LocalK95.current
    val f = fraction.coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(22.px)
            .win95Box(t.paper, t.ink, t.paper, bevel = 0)
            .padding(2.px)
            .drawBehind { drawRect(t.bar1, size = Size((size.width * f).toInt().toFloat(), size.height)) },
    )
}

@Composable
private fun RadioWindow(state: LauncherState, focused: Boolean, compact: Boolean, modifier: Modifier) {
    val t = LocalK95.current
    val radio = state.roleEntry(AppRole.Radio)
    WidgetWindow("♪ radio.exe", t.selected, focused, { state.activateWidget(W_RADIO) }, modifier) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.px, vertical = 10.px),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.px, Alignment.CenterVertically),
        ) {
            ThemeIcon("radio.png", if (compact) 48 else 96)
            BasicText(
                if (radio == null) "pick a radio app" else radio.label,
                style = k95Text(K95Fonts.title, if (radio == null) 22 else 28, t.ink).copy(textAlign = TextAlign.Center),
                maxLines = 2,
            )
            Box(
                Modifier
                    .win95Box(if (focused) t.startHover else t.startFill, t.ink, t.startShade, bevel = 2)
                    .padding(horizontal = 16.px, vertical = 8.px),
            ) {
                BasicText(if (radio == null) "▶ choose app" else "▶ listen", style = k95Text(K95Fonts.title, 26, t.ink))
            }
        }
    }
}

// ---- Tools page --------------------------------------------------------------------------------

@Composable
fun ColumnScope.ToolsContent(state: LauncherState) {
    val t = LocalK95.current
    val current = state.page == app.kawaii95.launcher.Page.Tools && state.pageFocused
    WhileStarted(state.settings.notesTree) { state.notes.load() }
    WhileStarted(Unit) { state.controls.watch() }

    Box(Modifier.weight(1f)) {
        NotesWindow(state, current && state.toolFocus == T_NOTES, Modifier.fillMaxSize())
        if (state.decorationsOn) {
            Sticker(t.toolDecorations.getOrNull(0), 48, Modifier.align(Alignment.TopEnd).offset((-90).px, (-18).px))
        }
    }
    PhotoSpot(state, Slot.ToolsSpot, current && state.toolFocus == T_PHOTO)
    ControlPanelWindow(state, if (current) state.toolFocus else -1)
}

@Composable
private fun NotesWindow(state: LauncherState, focused: Boolean, modifier: Modifier) {
    val t = LocalK95.current
    val n = state.notes
    val note = n.note
    WidgetWindow("✎ notes.exe", t.bar2, focused, { state.activateTool(T_NOTES) }, modifier, showButtons = true) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.px, vertical = 12.px),
            horizontalArrangement = Arrangement.spacedBy(12.px),
        ) {
            ThemeIcon("notes.png", 72)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .win95Box(t.selected, t.ink, t.selected, bevel = 0)
                    .padding(horizontal = 12.px, vertical = 10.px),
                verticalArrangement = Arrangement.spacedBy(6.px),
            ) {
                val body = k95Text(K95Fonts.body, K95Size.SMALL, t.ink, lineHeightPx = 28)
                when {
                    !n.hasFolder -> {
                        BasicText("no notes folder yet", style = k95Text(K95Fonts.title, 24, t.ink))
                        BasicText(Keypad.hint("OK", "Tap") + " to pick your Obsidian vault", style = body)
                    }
                    note == null -> BasicText(if (n.loading) "reading…" else "no notes found", style = body)
                    else -> {
                        BasicText(
                            note.title,
                            style = k95Text(K95Fonts.title, 24, t.ink),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // Long paragraphs wrap; whatever doesn't fit ends in "…".
                        BasicText(
                            note.lines.joinToString("\n"),
                            style = body,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        BasicText(Keypad.hint("OK", "Tap") + " to open", style = body.copy(color = t.ink.copy(alpha = 0.6f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlPanelWindow(state: LauncherState, focus: Int) {
    val t = LocalK95.current
    Win95Window("$GEAR control panel", t.bar1) {
        Column(
            Modifier.fillMaxWidth().padding(14.px),
            verticalArrangement = Arrangement.spacedBy(K95Size.TILE_GAP.px),
        ) {
            for (row in 0 until 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(K95Size.TILE_GAP.px)) {
                    for (col in 0 until 2) {
                        val c = Control.entries[row * 2 + col]
                        val stop = c.ordinal + 1
                        ControlButton(
                            state,
                            c,
                            focused = focus == stop,
                            pressed = focus == stop && state.pressed == stop,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlButton(state: LauncherState, c: Control, focused: Boolean, pressed: Boolean, modifier: Modifier) {
    val t = LocalK95.current
    val on = state.controls.isOn(c)
    val sunk = on || pressed
    val grid = when (c) {
        Control.Flash -> ControlIcons.Flash
        Control.Zoom -> ControlIcons.Zoom
        Control.Sound -> ControlIcons.Sound
        Control.Brightness -> ControlIcons.Brightness
    }
    Row(
        modifier
            .height(84.px)
            .dottedRing(focused, t.ring)
            .win95Box(
                fill = when {
                    pressed -> t.pressed
                    on -> t.bar1
                    focused -> t.selected
                    else -> t.paper
                },
                ink = t.ink,
                shade = t.bevel,
                raised = !sunk,
            )
            .clickable(remember { MutableInteractionSource() }, indication = null) { state.activateTool(c.ordinal + 1) }
            .padding(horizontal = 14.px)
            .then(if (sunk) Modifier.offset(1.px, 1.px) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.px),
    ) {
        PixelGrid(grid, t.ink, t.ink, scale = 4)
        ControlLabel(state.controls.label(c))
    }
}

/** "Lite 77%": the number in VT323, words in Pixelify Sans. */
@Composable
private fun ControlLabel(label: String) {
    val t = LocalK95.current
    val split = label.indexOfFirst { it.isDigit() }
    if (split < 0) {
        BasicText(label, style = k95Text(K95Fonts.title, 26, t.ink))
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(label.substring(0, split), style = k95Text(K95Fonts.title, 26, t.ink))
            BasicText(label.substring(split), style = k95Text(K95Fonts.numbers, 32, t.ink))
        }
    }
}

@Composable
private fun Sticker(path: String?, sizePx: Int, modifier: Modifier) {
    path ?: return
    PixelAssetImage(path, sizePx, sizePx, modifier.size(sizePx.px))
}
