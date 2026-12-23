package app.kawaii95.launcher.components

import app.kawaii95.launcher.theme.LocalTileIcon
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.theme.K95Size
import app.kawaii95.launcher.theme.LocalK95
import app.kawaii95.launcher.util.px

/**
 * Generic pixel tile for apps without a mapped icon: the first letter (VT323) on a theme color.
 * [seed] (the package name) picks the color, so an app keeps the same one.
 */
@Composable
fun LetterIcon(label: String, seed: String) {
    val t = LocalK95.current
    val fills = listOf(t.bar1, t.bar2, t.selected)
    val fill = fills[Math.floorMod(seed.hashCode(), fills.size)]
    val letter = label.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
    val size = LocalTileIcon.current
    Box(
        Modifier
            .size(size.px)
            .win95Box(fill, t.ink, t.bevel, bevel = 2),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(letter, style = k95Text(K95Fonts.numbers, 44 * size / K95Size.TILE_ICON, t.ink, lineHeightPx = 40 * size / K95Size.TILE_ICON))
    }
}
