package app.kawaii95.launcher.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

/**
 * The designs are drawn in real screen pixels (480x800 @ 220 dpi, so 1 dp = 1.375 px).
 * These helpers turn a design pixel value into Dp / Sp using the device's actual density,
 * so pixel art lands on whole pixels instead of being rounded.
 */
val Int.px: Dp
    @Composable @ReadOnlyComposable
    get() = with(LocalDensity.current) { this@px.toDp() }

val Int.pxSp: TextUnit
    @Composable @ReadOnlyComposable
    get() = with(LocalDensity.current) { this@pxSp.toSp() }
