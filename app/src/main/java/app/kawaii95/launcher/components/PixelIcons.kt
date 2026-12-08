package app.kawaii95.launcher.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.util.artPx

/**
 * A tiny icon drawn from a text grid, [scale] design px per pixel (see ScreenScale.artScale).
 * '.' = empty, '#' = always on, a digit = on when [lit] (digit) is true (used for signal levels).
 */
@Composable
fun PixelGrid(
    grid: List<String>,
    on: Color,
    off: Color,
    scale: Int,
    modifier: Modifier = Modifier,
    lit: (Int) -> Boolean = { true },
) {
    val w = grid.maxOf { it.length }
    val h = grid.size
    Canvas(modifier.size(w.artPx(scale), h.artPx(scale))) {
        val p = ScreenScale.artScale(scale).toFloat()
        grid.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                val color = when {
                    c == '#' -> on
                    c.isDigit() -> if (lit(c.digitToInt())) on else off
                    else -> null
                }
                if (color != null) drawRect(color, topLeft = Offset(x * p, y * p), size = Size(p, p))
            }
        }
    }
}

/** Control panel icons, 12×12 (from design/reference/Widgets.dc.html). */
object ControlIcons {
    val Flash = listOf(
        "..#..#..#...",
        "...#.#.#....",
        "............",
        ".#########..",
        ".#.......#..",
        "..#.....#...",
        "...#####....",
        "...#.#.#....",
        "...#####....",
        "...#...#....",
        "...#...#....",
        "...#####....",
    )
    val Zoom = listOf(
        "..####......",
        ".#....#.....",
        "#......#....",
        "#..##..#....",
        "#..##..#....",
        "#......#....",
        ".#....#.....",
        "..######....",
        ".......##...",
        "........##..",
        ".........##.",
        "..........##",
    )
    val Sound = listOf(
        ".....#......",
        "....##..#...",
        "...###...#..",
        "######..#.#.",
        "######...#.#",
        "######...#.#",
        "######...#.#",
        "######..#.#.",
        "...###...#..",
        "....##..#...",
        ".....#......",
        "............",
    )
    val Brightness = listOf(
        ".....##.....",
        ".#...##...#.",
        "..#......#..",
        "....####....",
        "...######...",
        "##.######.##",
        "##.######.##",
        "...######...",
        "....####....",
        "..#......#..",
        ".#...##...#.",
        ".....##.....",
    )
}
