package app.kawaii95.launcher.util

import android.content.Context
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * How the 480-px-wide design maps onto this phone's screen.
 *
 * - [ui]: layout, text and spacing scale smoothly with the screen width (540 px wide → 1.125).
 * - Pixel art scales by whole numbers only, so it stays crisp: art drawn at 3× in the design is
 *   drawn at [artScale] (3) = floor(3 × ui), so 3× on a 540-wide screen and 4× on a 720-wide one.
 *   It sits centred in its (smoothly scaled) box.
 * - [compact]: a short screen (under 720 design px tall, e.g. 480×640): Home and Widgets shrink.
 *
 * On the AT-M140 (480×800) ui = 1, so everything draws exactly as designed.
 * Set once in each activity's onCreate (both are portrait-only, so it never changes).
 */
object ScreenScale {
    const val DESIGN_WIDTH = 480
    const val COMPACT_BELOW = 720

    var ui = 1f; private set
    var designHeight = 800f; private set
    val compact get() = designHeight < COMPACT_BELOW

    fun init(context: Context) {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION") // getRealMetrics: whole screen, works back to Android 5
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        val w = minOf(dm.widthPixels, dm.heightPixels)
        val h = maxOf(dm.widthPixels, dm.heightPixels)
        set(w, h)
    }

    /** For tests and previews. */
    fun set(widthPx: Int, heightPx: Int) {
        ui = (widthPx.toFloat() / DESIGN_WIDTH).coerceAtLeast(0.5f)
        designHeight = heightPx / ui
    }

    /** Whole-number scale for pixel art drawn at [designScale]× in the design (at least 1). */
    fun artScale(designScale: Int): Int = max(1, floor(designScale * ui + 0.001f).toInt())

    /**
     * A design length in real screen pixels. Thin lines (up to 4 px: borders, bevels, shadows) are
     * rounded to whole pixels, at least 1, so they stay sharp.
     */
    fun scaled(v: Float): Float = when {
        v == 0f -> 0f
        abs(v) <= 4f -> sign(v) * max(1, (abs(v) * ui).roundToInt())
        else -> v * ui
    }
}

/** A design length in real screen pixels, for Canvas / drawBehind code (see [ScreenScale.scaled]). */
val Int.dpx: Float get() = ScreenScale.scaled(toFloat())
val Float.dpx: Float get() = ScreenScale.scaled(this)
