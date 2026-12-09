package app.kawaii95.launcher.photos

import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.util.dpx
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.kawaii95.launcher.LauncherState
import app.kawaii95.launcher.P_ADD
import app.kawaii95.launcher.P_SQ1
import app.kawaii95.launcher.P_SQ2
import app.kawaii95.launcher.P_WIDE
import app.kawaii95.launcher.Page
import app.kawaii95.launcher.components.PixelAssetImage
import app.kawaii95.launcher.components.Win95Window
import app.kawaii95.launcher.components.cachedWithMargin
import app.kawaii95.launcher.components.dottedRing
import app.kawaii95.launcher.components.k95Text
import app.kawaii95.launcher.components.win95Box
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px
import app.kawaii95.launcher.widgets.WhileStarted

// ✿ photos page and the photo frames (which can also sit on Widgets and Tools).

/** A photo, centre-cropped to fill the bounds. Decoded off the main thread at the shown size. */
@Composable
fun PhotoView(ref: PhotoRef?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    // remember + LaunchedEffect is what produceState does; written out because Compose lint's
    // ProduceStateDoesNotAssignValue misreads the producer lambda here.
    var image by remember { mutableStateOf(ref?.let { PhotoBitmaps.cached(it, size.width, size.height) }) }
    LaunchedEffect(ref?.key, size) {
        image = if (ref == null || size.width == 0) null else PhotoBitmaps.load(context, ref, size.width, size.height)
    }
    Canvas(modifier.onSizeChanged { size = it }) {
        val img = image ?: return@Canvas
        // Crop the middle of the image to the frame's shape.
        val s = maxOf(this.size.width / img.width, this.size.height / img.height)
        val cw = (this.size.width / s).toInt().coerceAtMost(img.width)
        val ch = (this.size.height / s).toInt().coerceAtMost(img.height)
        drawImage(
            img,
            srcOffset = IntOffset((img.width - cw) / 2, (img.height - ch) / 2),
            srcSize = IntSize(cw, ch),
            dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
            filterQuality = FilterQuality.Low, // photos, not pixel art: smooth scaling
        )
    }
}

/** Dashed 2 px border inside the bounds ("+ add photo", an empty frame). */
fun Modifier.dashed(color: Color): Modifier = drawBehind {
    val d = 2.dpx
    val dash = 6.dpx
    val step = 10.dpx
    var x = 0f
    while (x < size.width) {
        drawRect(color, Offset(x, 0f), Size(minOf(dash, size.width - x), d))
        drawRect(color, Offset(x, size.height - d), Size(minOf(dash, size.width - x), d))
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawRect(color, Offset(0f, y), Size(d, minOf(dash, size.height - y)))
        drawRect(color, Offset(size.width - d, y), Size(d, minOf(dash, size.height - y)))
        y += step
    }
}

/**
 * One photo frame: ink border, hard bevel shadow, the photo inside. Kept as one texture (0% idle).
 * [slot] without a frame draws a dashed "＋ frame" box (Photos page only).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoFrame(
    state: LauncherState,
    slot: Slot,
    focused: Boolean,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val t = LocalK95.current
    val store = state.photos
    val has = store.hasFrame(slot)
    val ref = if (has) store.photoFor(slot) else null
    Box(
        modifier
            .cachedWithMargin(8)
            .dottedRing(focused, t.ring, offset = 4)
            .combinedClickable(
                remember { MutableInteractionSource() },
                indication = null,
                onLongClick = { state.frameAction(slot) },
                onClick = { state.activateFrame(slot) },
            )
            .then(
                if (has) Modifier.win95Box(t.sky, t.ink, t.bevel, bevel = 0, dropShadow = 3)
                else Modifier.dashed(t.bevel),
            )
            .padding(if (has) K95Size.BORDER.px else 0.px),
    ) {
        when {
            !has -> BasicText(
                "＋ frame",
                style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink),
                modifier = Modifier.align(Alignment.Center),
            )
            ref == null -> BasicText(
                "no photos yet\n+ add photo",
                style = k95Text(K95Fonts.body, K95Size.SMALL, t.ink, lineHeightPx = 28).copy(textAlign = TextAlign.Center),
                modifier = Modifier.align(Alignment.Center),
            )
            else -> {
                PhotoView(ref, Modifier.fillMaxSize())
                overlay()
            }
        }
    }
}

// ---- Photos page --------------------------------------------------------------------------------

@Composable
fun ColumnScope.PhotosContent(state: LauncherState) {
    val t = LocalK95.current
    val store = state.photos
    val current = state.page == Page.Photos && state.pageFocused
    val focus = if (current) state.photoFocus else -1
    WhileStarted(state.settings.photosTree) { store.loadFolder() }

    Box(Modifier.weight(1f)) {
        Win95Window("✿ my pictures", t.bar2, showButtons = true, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
            MenuBar(state, focus == P_ADD)
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(14.px),
                verticalArrangement = Arrangement.spacedBy(14.px),
            ) {
                // Short screens: the wide frame is flatter and the squares take what's left.
                val compact = ScreenScale.compact
                PhotoFrame(state, Slot.Wide, focus == P_WIDE, Modifier.fillMaxWidth().aspectRatio(if (compact) 2.6f else 2.1f)) {
                    FlipButton("◀", Modifier.align(Alignment.CenterStart).padding(start = 8.px)) { store.next(Slot.Wide, -1) }
                    FlipButton("▶", Modifier.align(Alignment.CenterEnd).padding(end = 8.px)) { store.next(Slot.Wide, +1) }
                }
                if (compact) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.px)) {
                        PhotoFrame(state, Slot.Square1, focus == P_SQ1, Modifier.weight(1f).fillMaxHeight())
                        PhotoFrame(state, Slot.Square2, focus == P_SQ2, Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.px)) {
                        PhotoFrame(state, Slot.Square1, focus == P_SQ1, Modifier.weight(1f).aspectRatio(1f))
                        PhotoFrame(state, Slot.Square2, focus == P_SQ2, Modifier.weight(1f).aspectRatio(1f))
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            Footer(state)
            }
        }
        if (state.decorationsOn) {
            t.photoDecorations.getOrNull(0)?.let {
                PixelAssetImage(it, 48, 48, Modifier.align(Alignment.TopEnd).offset((-92).px, (-20).px).size(48.px))
            }
        }
    }
}

@Composable
private fun FlipButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalK95.current
    Box(
        modifier
            .size(44.px)
            .win95Box(t.selected, t.ink, t.bevel, bevel = 2)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { BasicText(label, style = k95Text(K95Fonts.title, 24, t.ink)) }
}

/** "File Edit View Help" like the mockup, and the "+ add photo" button (a focus stop). */
@Composable
private fun MenuBar(state: LauncherState, focused: Boolean) {
    val t = LocalK95.current
    val small = k95Text(K95Fonts.body, K95Size.SMALL, t.ink)
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(t.bevel, Offset(0f, size.height - 2.dpx), Size(size.width, 2.dpx)) }
            .padding(horizontal = 14.px, vertical = 6.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.px),
    ) {
        listOf("File", "Edit", "View").forEach { BasicText(it, style = small) }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .dottedRing(focused, t.ring, offset = 2)
                .then(if (focused) Modifier.drawBehind { drawRect(t.selected) } else Modifier)
                .dashed(t.bevel)
                .clickable(remember { MutableInteractionSource() }, indication = null) { state.pickFavourites() }
                .padding(horizontal = 10.px, vertical = 6.px),
        ) {
            BasicText(if (state.photos.importing) "adding…" else "+ add photo", style = small)
        }
    }
}

@Composable
private fun Footer(state: LauncherState) {
    val t = LocalK95.current
    val all = state.photos.feedFor(Slot.Wide)
    val wide = state.photos.photoFor(Slot.Wide)
    val at = all.indexOf(wide)
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(t.bevel, Offset.Zero, Size(size.width, 2.dpx)) }
            .padding(horizontal = 14.px, vertical = 6.px),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val n = k95Text(K95Fonts.numbers, 26, t.ink)
        val w = k95Text(K95Fonts.body, K95Size.SMALL, t.ink)
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("${all.size}", style = n)
            BasicText(" photos", style = w)
        }
        // Kept left of centre: the taskbar sticker sits on the right corner.
        BasicText(if (at >= 0) "${at + 1} / ${all.size}" else "", style = n, modifier = Modifier.padding(end = 120.px))
    }
}

/** A frame sitting on Widgets or Tools: a short wide strip. Not drawn while the spot is free. */
@Composable
fun PhotoSpot(state: LauncherState, slot: Slot, focused: Boolean) {
    if (!state.photos.hasFrame(slot)) return
    val h = if (ScreenScale.compact) K95Size.Compact.SPOT_HEIGHT else SPOT_HEIGHT
    PhotoFrame(state, slot, focused, Modifier.fillMaxWidth().height(h.px))
}

const val SPOT_HEIGHT = 140
