package app.kawaii95.launcher.util

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import android.content.Context
import android.util.DisplayMetrics
import android.view.WindowManager
import app.kawaii95.launcher.status.STATUS_STRIP_HEIGHT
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
 * - [tall]: a long screen (900+ design px, e.g. 540×1168): Programs and Dial draw bigger icons.
 *
 * On the AT-M140 (480×800) ui = 1, so everything draws exactly as designed.
 * Set once in each activity's onCreate (both are portrait-only, so it never changes).
 */
object ScreenScale {
    const val DESIGN_WIDTH = 480
    const val COMPACT_BELOW = 720
    const val TALL_FROM = 900
    private const val PILL_FROM = 56
    private const val PILL_MARGIN = 8

    var ui = 1f; private set
    var designHeight = 800f; private set
    val compact get() = designHeight < COMPACT_BELOW

    /** Design px left free at the top for a camera hole (see components/SafeArea). */
    var topSpace by mutableIntStateOf(0); private set

    /** Height of the status strip when it wraps around a camera pill (design px); 0 = the plain strip. */
    var pillBar by mutableIntStateOf(0); private set

    /**
     * [setting] is Settings › Top space (-1 = auto), [cutout] what Android reports, both in design px.
     * A tall space set by hand means a camera pill in the middle: the strip moves up around it.
     */
    fun setTop(setting: Int, cutout: Int) {
        pillBar = if (setting >= PILL_FROM) setting + PILL_MARGIN else 0
        topSpace = when {
            pillBar > 0 -> pillBar - STATUS_STRIP_HEIGHT // the strip's usual room is part of the bar
            setting >= 0 -> setting
            else -> cutout
        }
    }
    val tall get() = designHeight - topSpace >= TALL_FROM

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
