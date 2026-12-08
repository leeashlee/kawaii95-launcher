package app.kawaii95.launcher.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/*
 * The designs are drawn in pixels of a 480×800 screen. These helpers turn a design pixel value into
 * Dp / Sp for this phone: scaled by the screen width (ScreenScale.ui), then converted with the
 * device's real density, so on the 480-wide AT-M140 every design pixel is exactly one screen pixel.
 */

/** Layout and spacing: scales smoothly with the screen width. */
val Int.px: Dp
    @Composable @ReadOnlyComposable
    get() = with(LocalDensity.current) { ScreenScale.scaled(this@px.toFloat()).toDp() }

/** Text sizes: scale with the screen width; the system font-size setting is ignored on purpose. */
val Int.pxSp: TextUnit
    @Composable @ReadOnlyComposable
    get() = with(LocalDensity.current) { (this@pxSp * ScreenScale.ui).toSp() }

/** [this] art pixels drawn at [scale]× in the design, as a whole-number multiple on this screen. */
@Composable @ReadOnlyComposable
fun Int.artPx(scale: Int = 1): Dp = with(LocalDensity.current) { (this@artPx * ScreenScale.artScale(scale)).toDp() }
