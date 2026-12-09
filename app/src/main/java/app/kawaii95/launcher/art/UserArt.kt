package app.kawaii95.launcher.art

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import app.kawaii95.launcher.components.AssetBitmaps
import app.kawaii95.launcher.photos.decodeLegacy
import app.kawaii95.launcher.util.ScreenScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The user's own pictures, used as app icons and wallpapers. A picked image is copied into the
 * app's private storage (`files/user-art/`), so it keeps working after the picker's URI expires.
 *
 * They are referred to as `file:user-art/<name>.png`, in the same fields that hold asset paths
 * (`k95_app_overrides`, `wallpaper_camp/girly`); [app.kawaii95.launcher.components.ArtAssets.open]
 * reads that prefix from private storage, so every image composable works with them unchanged.
 * Each import gets a new name, so a cached bitmap of an older picture is never shown by mistake.
 */
object UserArt {
    const val PREFIX = "file:"
    private const val DIR = "user-art"

    /** Icons bigger than this (shortest side) are shrunk: 3× the 48 px tile icon covers big screens. */
    private const val ICON_MAX = 144

    fun isUser(path: String?) = path != null && path.startsWith(PREFIX)

    /** The file behind a `file:user-art/…` path, or null for anything else (no other folders). */
    fun file(context: Context, path: String): File? {
        if (!isUser(path)) return null
        val rel = path.removePrefix(PREFIX)
        val name = rel.removePrefix("$DIR/")
        if (name == rel || name.isEmpty() || '/' in name || name.startsWith(".")) return null
        return File(File(context.filesDir, DIR), name)
    }

    /** Removes a user picture (no-op for asset paths or null). */
    fun delete(context: Context, path: String?) {
        if (path == null) return
        file(context, path)?.delete()
        AssetBitmaps.forget(path)
    }

    /**
     * An app icon: EXIF rotation applied, centre-cropped to a square, shrunk with nearest-neighbour
     * (so pixel art stays crisp) when bigger than [ICON_MAX]. Small pixel art is kept at its own size;
     * the icon drawing scales it up without smoothing. Returns the new path, or null if it can't be read.
     */
    suspend fun importIcon(context: Context, uri: Uri): String? = import(context, uri, "icon") { open ->
        val fit = { w: Int, h: Int ->
            val side = min(w, h)
            if (side > ICON_MAX) {
                val f = ICON_MAX.toFloat() / side
                max(ICON_MAX, (w * f).roundToInt()) to max(ICON_MAX, (h * f).roundToInt())
            } else null
        }
        val bmp = decodeLegacy(open, fit, filter = false) ?: return@import null
        val side = min(bmp.width, bmp.height)
        crop(bmp, side, side)
    }

    /**
     * A wallpaper: EXIF rotation applied, centre-cropped to the screen's shape (480×800 on the
     * AT-M140, scaled by [ScreenScale] elsewhere) without stretching. Bigger pictures are shrunk to the
     * screen; smaller ones (pixel art) are kept as they are and scaled up without smoothing when drawn.
     */
    suspend fun importWallpaper(context: Context, uri: Uri): String? = import(context, uri, "wall") { open ->
        val sw = (ScreenScale.DESIGN_WIDTH * ScreenScale.ui).roundToInt().coerceAtLeast(1)
        val sh = (ScreenScale.designHeight * ScreenScale.ui).roundToInt().coerceAtLeast(1)
        val fit = { w: Int, h: Int ->
            val f = max(sw.toFloat() / w, sh.toFloat() / h)
            if (f < 1f) max(sw, ceil(w * f).toInt()) to max(sh, ceil(h * f).toInt()) else null
        }
        val bmp = decodeLegacy(open, fit) ?: return@import null
        // Crop to the screen's aspect ratio (and to the screen's size when the picture covers it).
        val cw = min(bmp.width, (bmp.height.toLong() * sw / sh).toInt()).coerceAtLeast(1)
        val ch = min(bmp.height, (bmp.width.toLong() * sh / sw).toInt()).coerceAtLeast(1)
        crop(bmp, cw, ch)
    }

    private suspend fun import(
        context: Context,
        uri: Uri,
        kind: String,
        decode: (open: () -> java.io.InputStream) -> Bitmap?,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decode { context.contentResolver.openInputStream(uri)!! } ?: return@runCatching null
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val name = "$kind-${UUID.randomUUID().toString().take(12)}.png"
            File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            "$PREFIX$DIR/$name"
        }.getOrNull()
    }

    /** The centre [w]×[h] of [bmp] (recycles [bmp] when a new bitmap is made). */
    private fun crop(bmp: Bitmap, w: Int, h: Int): Bitmap {
        if (bmp.width == w && bmp.height == h) return bmp
        val out = Bitmap.createBitmap(bmp, (bmp.width - w) / 2, (bmp.height - h) / 2, w, h)
        if (out !== bmp) bmp.recycle()
        return out
    }
}
