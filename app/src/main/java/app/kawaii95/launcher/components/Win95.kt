package app.kawaii95.launcher.components

import app.kawaii95.launcher.util.Keypad
import app.kawaii95.launcher.theme.LocalTileIcon
import androidx.compose.runtime.CompositionLocalProvider
import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.util.dpx
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px
import app.kawaii95.launcher.util.pxSp

// All drawing here works in real screen pixels so borders and bevels land on whole pixels
// (design sizes go through `.dpx`, which rounds thin lines to whole pixels on bigger screens).

private val White = Color(0xFFFFFFFF)

private fun DrawScope.rectPx(color: Color, x: Float, y: Float, w: Float, h: Float) =
    drawRect(color, topLeft = Offset(x, y), size = Size(w, h))

/**
 * Win95 box: optional hard drop shadow, fill, ink border, and a bevel inside the border.
 * raised = light top-left / shade bottom-right; pressed = the inverse.
 */
fun Modifier.win95Box(
    fill: Color,
    ink: Color,
    shade: Color,
    raised: Boolean = true,
    border: Int = K95Size.BORDER,
    bevel: Int = K95Size.BEVEL,
    dropShadow: Int = 0,
): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val b = border.dpx
    val v = bevel.dpx
    if (dropShadow > 0) rectPx(ink, dropShadow.dpx, dropShadow.dpx, w, h)
    drawRect(fill)
    // bevel, inside the border
    val tl = if (raised) White else shade
    val br = if (raised) shade else White
    val brW = if (raised) v else (bevel - 1).dpx // pressed look uses a thinner light edge, like the mockup
    if (v > 0) {
        rectPx(br, b, h - b - brW, w - 2 * b, brW)
        rectPx(br, w - b - brW, b, brW, h - 2 * b)
        rectPx(tl, b, b, w - 2 * b, v)
        rectPx(tl, b, b, v, h - 2 * b)
    }
    // border
    rectPx(ink, 0f, 0f, w, b)
    rectPx(ink, 0f, h - b, w, b)
    rectPx(ink, 0f, 0f, b, h)
    rectPx(ink, w - b, 0f, b, h)
}

/** 2px dotted focus ring drawn outside the element, `offset` px away. */
fun Modifier.dottedRing(show: Boolean, color: Color, offset: Int = 3, dot: Int = 2): Modifier =
    if (!show) this else drawWithContent {
        drawContent()
        val d = dot.dpx
        val o = offset.dpx + d
        val x0 = -o
        val y0 = -o
        val x1 = size.width + o - d
        val y1 = size.height + o - d
        var x = x0
        while (x <= x1) {
            rectPx(color, x, y0, d, d); rectPx(color, x, y1, d, d); x += 2 * d
        }
        var y = y0
        while (y <= y1) {
            rectPx(color, x0, y, d, d); rectPx(color, x1, y, d, d); y += 2 * d
        }
    }

@Composable
fun k95Text(font: FontFamily, sizePx: Int, color: Color, lineHeightPx: Int? = null) = TextStyle(
    fontFamily = font,
    fontSize = sizePx.pxSp,
    color = color,
    lineHeight = (lineHeightPx ?: sizePx).pxSp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** A window: white paper, ink border, raised bevel, 4px hard shadow, title bar on top. */
@Composable
fun Win95Window(
    title: String,
    titleColor: Color,
    modifier: Modifier = Modifier,
    showButtons: Boolean = false,
    content: @Composable () -> Unit,
) {
    val t = LocalK95.current
    Column(modifier.win95Box(t.paper, t.ink, t.bevel, dropShadow = K95Size.DROP_SHADOW)) {
        TitleBar(title, titleColor, showButtons)
        content()
    }
}

@Composable
fun TitleBar(label: String, bg: Color, showButtons: Boolean) {
    val t = LocalK95.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(K95Size.TITLE_BAR_HEIGHT.px)
            .cached() // title bars never change: one texture instead of text drawn every frame
            .padding(start = K95Size.BORDER.px, top = K95Size.BORDER.px, end = K95Size.BORDER.px)
            .drawBehind {
                drawRect(bg)
                rectPx(t.ink, 0f, size.height - 2.dpx, size.width, 2.dpx)
            }
            .padding(start = 10.px, end = 6.px, bottom = 2.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, style = k95Text(K95Fonts.title, K95Size.TITLE_BAR, t.ink), maxLines = 1)
        if (showButtons) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.px)) {
                listOf("_", "x").forEach {
                    Box(
                        Modifier.size(30.px, 28.px).win95Box(t.ground, t.ink, t.bevel, bevel = 0),
                        contentAlignment = Alignment.Center,
                    ) { BasicText(it, style = k95Text(K95Fonts.body, 18, t.ink)) }
                }
            }
        }
    }
}

/** Raised button used for "✿ Start". */
@Composable
fun BevelButton(label: String, focused: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val t = LocalK95.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .heightIn(min = 46.px)
            .dottedRing(focused || pressed, t.ring, offset = 2)
            .win95Box(
                fill = if (focused) t.startHover else t.startFill,
                ink = t.ink,
                shade = t.startShade,
                raised = !pressed,
                bevel = 2,
            )
            .clickable(source, indication = null, onClick = onClick)
            .padding(horizontal = 14.px),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = k95Text(K95Fonts.title, 27, t.ink),
            modifier = if (pressed) Modifier.offset(1.px, 1.px) else Modifier,
        )
    }
}

/** Menu tile: key number top-left (VT323), icon centered, label below. */
@OptIn(ExperimentalFoundationApi::class) // combinedClickable, for long-press
@Composable
fun Tile(
    keyNum: String,
    label: String,
    selected: Boolean,
    pressed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    iconSize: Int = K95Size.TILE_ICON,
    icon: @Composable () -> Unit,
) {
    val t = LocalK95.current
    val source = remember { MutableInteractionSource() }
    val touchPressed by source.collectIsPressedAsState()
    val down = pressed || touchPressed
    val nudge = if (down) Modifier.offset(1.px, 1.px) else Modifier
    Box(
        modifier
            .dottedRing(selected || down, t.ring)
            .win95Box(
                fill = when {
                    down -> t.pressed
                    selected -> t.selected
                    else -> t.paper
                },
                ink = t.ink,
                shade = t.bevel,
                raised = !(down || selected),
            )
            .combinedClickable(source, indication = null, onLongClick = onLongClick, onClick = onClick),
    ) {
        BasicText(
            keyNum,
            style = k95Text(K95Fonts.numbers, K95Size.TILE_KEY, t.ink),
            modifier = Modifier.padding(start = 7.px, top = 5.px).then(nudge),
        )
        // Short screens (ScreenScale.compact): less space above and between, and a smaller label.
        val compact = ScreenScale.compact
        Column(
            Modifier.align(Alignment.Center).padding(top = if (compact) 0.px else 10.px).then(nudge),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.px else 6.px),
        ) {
            Box(Modifier.size(iconSize.px), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalTileIcon provides iconSize) { icon() }
            }
            BasicText(
                label,
                style = k95Text(K95Fonts.body, if (compact) K95Size.SMALL else K95Size.BODY, t.ink).copy(textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.px),
            )
        }
    }
}

/**
 * Taskbar pinned to the bottom: ✿ Start | page dots | back / next.
 * Each button only shows when there is a page on that side ([onBack] / [onNext] null = none).
 * [focus] is the button the D-pad is on (0 Start, 1 back, 2 next), or -1.
 */
@Composable
fun Taskbar(
    pageCount: Int,
    pageIndex: Int,
    startFocused: Boolean,
    onStart: () -> Unit,
    onBack: (() -> Unit)?,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
    focus: Int = -1,
) {
    val t = LocalK95.current
    Row(
        modifier
            .fillMaxWidth()
            .height(K95Size.TASKBAR_HEIGHT.px)
            .win95Box(t.ground, t.ink, t.bevel)
            .padding(horizontal = 9.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.px),
    ) {
        BevelButton("✿ Start", startFocused || focus == 0, onStart)
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.px, Alignment.CenterHorizontally),
        ) {
            repeat(pageCount) { i ->
                PixelGrid(if (i == pageIndex) DOT_ON else DOT_OFF, t.ink, t.ink, scale = 2)
            }
        }
        onBack?.let { TaskbarButton("back", focus == 1, it) }
        onNext?.let { TaskbarButton("next", focus == 2, it) }
    }
}

/** Page indicator dots, 7×7 pixels: the current page filled, the others as rings. */
private val DOT_ON = listOf("..###..", ".#####.", "#######", "#######", "#######", ".#####.", "..###..")
private val DOT_OFF = listOf("..###..", ".#...#.", "#.....#", "#.....#", "#.....#", ".#...#.", "..###..")

@Composable
private fun TaskbarButton(label: String, focused: Boolean, onClick: () -> Unit) {
    val t = LocalK95.current
    Box(
        Modifier
            .dottedRing(focused, t.ring, offset = 2)
            .win95Box(if (focused) t.selected else t.paper, if (focused) t.ink else t.bevel, t.bevel, bevel = 0)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.px, vertical = 5.px),
    ) {
        BasicText(label, style = k95Text(K95Fonts.body, K95Size.BODY, t.ink), maxLines = 1)
    }
}

/** A row of the Start menu. */
@Composable
fun MenuRow(
    label: String,
    focused: Boolean,
    onClick: () -> Unit,
    /** false: greyed out and not tappable (callers also skip it with the keys). */
    enabled: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val t = LocalK95.current
    @Suppress("NAME_SHADOWING") val focused = focused && Keypad.present
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { if (focused) drawRect(t.selected) }
            .dottedRing(focused, t.ring, offset = -3)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.px, vertical = 10.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label.isNotEmpty()) {
            val ink = if (enabled) t.ink else t.ink.copy(alpha = 0.4f)
            BasicText(label, style = k95Text(K95Fonts.body, K95Size.BODY, ink), modifier = Modifier.weight(1f))
        }
        trailing?.invoke(this)
    }
}

/**
 * Keeps this part as a ready-made texture on the GPU (an offscreen layer). The screen is redrawn
 * whenever the pet GIF moves; cached parts are then pasted back instead of being redrawn from
 * scratch. Only for parts that rarely change. Content outside the bounds (drop shadows) is clipped.
 */
fun Modifier.cached(): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)

/**
 * Like [cached], but the texture reaches [margin] screen px past the bounds, so a drop shadow or
 * a dotted focus ring drawn outside the element is kept. Layout is unchanged.
 */
fun Modifier.cachedWithMargin(margin: Int = 8): Modifier = this
    .layout { measurable, constraints ->
        val m2 = margin * 2
        val p = measurable.measure(constraints.offset(m2, m2))
        layout(p.width - m2, p.height - m2) { p.place(-margin, -margin) }
    }
    .cached()
    .layout { measurable, constraints ->
        val m2 = margin * 2
        val p = measurable.measure(constraints.offset(-m2, -m2))
        layout(p.width + m2, p.height + m2) { p.place(margin, margin) }
    }
