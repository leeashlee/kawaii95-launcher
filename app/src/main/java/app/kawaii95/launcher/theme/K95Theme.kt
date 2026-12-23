package app.kawaii95.launcher.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors from design/tokens.json. Keep the two in step. */
data class K95Colors(
    val id: String,
    val name: String,
    val ink: Color,
    val ground: Color,
    val dots: Color,
    val paper: Color,
    val bevel: Color,
    val bar1: Color,
    val bar1Shade: Color,
    val bar2: Color,
    val bar2Shade: Color,
    val selected: Color,
    val pressed: Color,
    val ring: Color,
    val sky: Color,
    /** Start button: normal / hover / shade (BevelButton "sage" or "pink"). */
    val startFill: Color,
    val startHover: Color,
    val startShade: Color,
    val iconDir: String,
    /** Default wallpaper, and the folder of the others (made by scripts/ImportWallpapers.java). */
    val wallpaper: String,
    val wallpaperDir: String,
    /** Home stickers: clock corner, taskbar, clock top. */
    val decorations: List<String>,
    /** Programs stickers: title bar, taskbar, right edge. */
    val programDecorations: List<String>,
    /** Widgets stickers: weather window, taskbar. */
    val widgetDecorations: List<String>,
    /** Tools stickers: notes window, taskbar. */
    val toolDecorations: List<String>,
    /** Photos stickers: pictures window, taskbar. */
    val photoDecorations: List<String>,
)

object K95Themes {
    val Camp = K95Colors(
        id = "camp",
        name = "Cozy Camp",
        ink = Color(0xFF4A3426),
        ground = Color(0xFFFBF5E8),
        dots = Color(0xFFE6D9BE),
        paper = Color(0xFFFFFFFF),
        bevel = Color(0xFFC9B596),
        bar1 = Color(0xFFB9CC92),
        bar1Shade = Color(0xFF8EA466),
        bar2 = Color(0xFFF2A88E),
        bar2Shade = Color(0xFFC97A5C),
        selected = Color(0xFFF2D27A),
        pressed = Color(0xFFE8C25A),
        ring = Color(0xFF5E7D3E),
        sky = Color(0xFFA9C1DE),
        startFill = Color(0xFFB9CC92),
        startHover = Color(0xFFCBDBA9),
        startShade = Color(0xFF8EA466),
        iconDir = "icons/cozy",
        wallpaper = "wallpapers/wall-cozy.jpg",
        wallpaperDir = "wallpapers/cozy",
        decorations = listOf("deco/deco-frug.png", "deco/deco-mushie.png", "deco/deco-snail.png"),
        programDecorations = listOf("deco/deco-stars-folder.png", "deco/deco-plant.png", "deco/deco-duck.png"),
        widgetDecorations = listOf("deco/deco-fox.png", "deco/deco-carrot.png"),
        toolDecorations = listOf("deco/deco-frog-folder.png", "deco/deco-bee-folder.png"),
        photoDecorations = listOf("deco/deco-goldfish-folder.png", "deco/deco-duck-folder.png"),
    )

    val Girly = K95Colors(
        id = "girly",
        name = "Retro Girly",
        ink = Color(0xFF5B3A7A),
        ground = Color(0xFFFFF3F8),
        dots = Color(0xFFF5D3E4),
        paper = Color(0xFFFFFFFF),
        bevel = Color(0xFFD9B8E6),
        bar1 = Color(0xFFF7A8C8),
        bar1Shade = Color(0xFFD9739E),
        bar2 = Color(0xFFC9B3F5),
        bar2Shade = Color(0xFF9A7DD8),
        selected = Color(0xFFFFD6E7),
        pressed = Color(0xFFF7A8C8),
        ring = Color(0xFF8A5CC7),
        sky = Color(0xFFCDE3FA),
        startFill = Color(0xFFF7A8C8),
        startHover = Color(0xFFFBC4DA),
        startShade = Color(0xFFD9739E),
        iconDir = "icons/retro",
        wallpaper = "wallpapers/wall-girly.jpg",
        wallpaperDir = "wallpapers/girly",
        decorations = listOf("deco/deco-sakura.png", "deco/deco-bunny.png", "deco/deco-moon.png"),
        programDecorations = listOf("deco/deco-strawberries-folder.png", "deco/deco-butterfly-folder.png", "deco/deco-cloud.png"),
        widgetDecorations = listOf("deco/deco-clouds-folder.png", "deco/deco-bear-folder.png"),
        toolDecorations = listOf("deco/deco-sakura-folder.png", "deco/deco-roses-folder.png"),
        photoDecorations = listOf("deco/deco-sakura-branch-folder.png", "deco/deco-bottle.png"),
    )

    fun byId(id: String?) = if (id == Girly.id) Girly else Camp
}

/** Sizes from design/tokens.json, in real screen pixels (use with `.px` / `.pxSp`). */
object K95Size {
    // fonts
    const val CLOCK_HOME = 110
    const val TITLE_BAR = 28
    const val BODY = 24
    const val SMALL = 20
    const val TILE_KEY = 34
    // geometry
    const val SCREEN_PADDING = 16
    const val WINDOW_GAP = 14
    const val BORDER = 2
    const val BEVEL = 3
    const val DROP_SHADOW = 4
    const val TITLE_BAR_HEIGHT = 44
    const val TILE_GAP = 10
    const val TILE_ICON = 48
    /** Programs on long screens (ScreenScale.tall): exactly 2×, so pixel art stays sharp. */
    const val TILE_ICON_TALL = 96
    /** Dial's letter boxes there: drawn, not pixel art, and clear of the slot number. */
    const val AVATAR_TALL = 72
    const val TASKBAR_HEIGHT = 60
    const val PET_BOX = 104
    const val PET_SPRITE = 96

    /**
     * Smaller sizes for short screens (ScreenScale.compact, e.g. 480×640), so every page fits
     * without scrolling. On the 480×800 design screen none of these are used.
     */
    object Compact {
        const val CLOCK_HOME = 66
        const val CLOCK_LINE = 54
        const val PET_BOX = 72
        const val PET_SCALE = 2
        const val SPOT_HEIGHT = 96
    }
}

/** The icon size (design px) inside the current [app.kawaii95.launcher.components.Tile]. */
val LocalTileIcon = compositionLocalOf { K95Size.TILE_ICON }

val LocalK95 = staticCompositionLocalOf { K95Themes.Camp }

@Composable
fun K95Theme(colors: K95Colors, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalK95 provides colors, content = content)
}
