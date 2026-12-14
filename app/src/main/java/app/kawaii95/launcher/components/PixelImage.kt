@file:Suppress("DEPRECATION") // android.graphics.Movie, see PixelGif

package app.kawaii95.launcher.components

import kotlin.math.roundToInt
import kotlin.math.floor
import app.kawaii95.launcher.util.ScreenScale
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Movie
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Small cache of decoded PNG/JPG assets (icons, deco, wallpaper). */
object AssetBitmaps {
    private val cache = object : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /**
     * [minSide]: when set, big images are decoded at a power-of-two reduction that still keeps
     * both sides at least this many pixels (a 960×1600 wallpaper becomes 480×800 for the screen).
     */
    fun get(context: Context, path: String, minSide: Int = 0): ImageBitmap? {
        val key = if (minSide > 0) "$path@$minSide" else path
        cache.get(key)?.let { return it }
        val bmp = runCatching {
            val opts = BitmapFactory.Options()
            if (minSide > 0) {
                opts.inJustDecodeBounds = true
                ArtAssets.open(context, path).use { BitmapFactory.decodeStream(it, null, opts) }
                var sample = 1
                while (minOf(opts.outWidth, opts.outHeight) / (sample * 2) >= minSide) sample *= 2
                opts.inJustDecodeBounds = false
                opts.inSampleSize = sample
            }
            ArtAssets.open(context, path).use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull() ?: return null
        return bmp.asImageBitmap().also { cache.put(key, it) }
    }

    /** Drops [path] (at every size) from the cache, e.g. after a user picture is deleted. */
    fun forget(path: String) {
        for (k in cache.snapshot().keys) if (k == path || k.startsWith("$path@")) cache.remove(k)
    }
}

/**
 * Draws an asset image at [widthPx]×[heightPx] design pixels with nearest-neighbour scaling,
 * centered in the composable's bounds. Size the composable with `.px`.
 *
 * On a bigger screen (see ScreenScale) art drawn at a whole multiple of its own size stays at a
 * whole multiple (it grows only when the next multiple fits), so its pixels stay square. Art
 * shrunk from a big source just follows the screen scale.
 */
@Composable
fun PixelAssetImage(path: String, widthPx: Int, heightPx: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image = remember(path) { AssetBitmaps.get(context, path) } ?: return
    val (w, h) = remember(image, widthPx, heightPx) { snapArt(image.width, image.height, widthPx, heightPx) }
    Canvas(modifier) {
        val x = ((size.width - w) / 2).toInt()
        val y = ((size.height - h) / 2).toInt()
        drawImage(
            image,
            dstOffset = IntOffset(x, y),
            dstSize = IntSize(w, h),
            filterQuality = FilterQuality.None,
        )
    }
}

/** The screen size for art of [srcW]×[srcH] pixels drawn at [w]×[h] design pixels. */
internal fun snapArt(srcW: Int, srcH: Int, w: Int, h: Int): Pair<Int, Int> {
    val ui = ScreenScale.ui
    if (ui == 1f) return w to h
    val wholeMultiple = srcW > 0 && w >= srcW && w % srcW == 0 && h == srcH * (w / srcW)
    // The biggest whole multiple that fits the scaled box.
    val k = if (wholeMultiple) floor(w * ui / srcW + 0.001f).toInt() else 0
    return if (k >= 1) srcW * k to srcH * k else (w * ui).roundToInt() to (h * ui).roundToInt()
}

/** Fills the bounds with an asset image, center-cropped (used for wallpapers). */
@Composable
fun CoverAssetImage(path: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val screenMin = with(context.resources.displayMetrics) { minOf(widthPixels, heightPixels) }
    val image = remember(path) { AssetBitmaps.get(context, path, minSide = screenMin) } ?: return
    Canvas(modifier) {
        val scale = maxOf(size.width / image.width, size.height / image.height)
        val w = (image.width * scale).toInt()
        val h = (image.height * scale).toInt()
        drawImage(
            image,
            dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
            dstSize = IntSize(w, h),
            filterQuality = FilterQuality.None,
        )
    }
}

/** A GIF decoded once into its frames: a bitmap and how long it stays up (ms). */
class GifFrames(val frames: List<ImageBitmap>, val durations: IntArray) {
    val width get() = frames[0].width
    val height get() = frames[0].height
}

object AssetGifs {
    private val cache = HashMap<String, GifFrames?>()

    /**
     * Decodes [path] with android.graphics.Movie by sampling it every 10 ms and keeping each
     * distinct frame. Pet GIFs are tiny (32×32, ~5 frames), so this is quick and the result is a few KB.
     * (AnimatedImageDrawable was tried first: it stalled after the app went to the background.)
     */
    fun get(context: Context, path: String): GifFrames? = cache.getOrPut(path) {
        runCatching {
            val bytes = ArtAssets.open(context, path).use { it.readBytes() }
            val movie = Movie.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
            val w = movie.width().coerceAtLeast(1)
            val h = movie.height().coerceAtLeast(1)
            val total = movie.duration()
            val frames = ArrayList<Bitmap>()
            val durations = ArrayList<Int>()
            fun render(time: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                movie.setTime(time)
                movie.draw(Canvas(it), 0f, 0f)
            }
            if (total <= 0) {
                frames += render(0); durations += Int.MAX_VALUE
            } else {
                var t = 0
                while (t < total) {
                    val bmp = render(t)
                    if (frames.isNotEmpty() && frames.last().sameAs(bmp)) {
                        durations[durations.lastIndex] += STEP
                        bmp.recycle()
                    } else {
                        frames += bmp; durations += STEP
                    }
                    t += STEP
                }
            }
            GifFrames(frames.map { it.asImageBitmap() }, durations.toIntArray())
        }.getOrNull()
    }

    private const val STEP = 10
}

/**
 * Plays an animated GIF from assets, scaled by a whole number with nearest-neighbour filtering
 * ([scale] in the design; see ScreenScale.artScale).
 *
 * Frames are decoded once (see [AssetGifs]). While the app is visible, a coroutine waits for each
 * frame's own duration and bumps the frame index; only the draw phase reads it, and the
 * graphicsLayer gives the GIF its own render layer, so a new frame redraws this box and nothing else.
 */
@Composable
fun PixelGif(path: String, scale: Int, modifier: Modifier = Modifier, animate: Boolean = true) {
    val context = LocalContext.current
    val gif = remember(path) { AssetGifs.get(context, path) } ?: return
    var frame by remember(gif) { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    if (gif.frames.size > 1 && animate && LocalOnScreen.current) {
        LaunchedEffect(gif, lifecycleOwner) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(gif.durations[frame].toLong())
                    frame = (frame + 1) % gif.frames.size
                }
            }
        }
    }

    Canvas(modifier.graphicsLayer()) {
        val image = gif.frames[frame]
        val s = ScreenScale.artScale(scale)
        val w = gif.width * s
        val h = gif.height * s
        drawImage(
            image,
            dstOffset = IntOffset(((size.width - w) / 2).toInt(), (size.height - h).toInt()),
            dstSize = IntSize(w, h),
            filterQuality = FilterQuality.None,
        )
    }
}
