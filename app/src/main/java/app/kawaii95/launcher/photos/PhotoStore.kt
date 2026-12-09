package app.kawaii95.launcher.photos

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.net.Uri
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.kawaii95.launcher.Page
import app.kawaii95.launcher.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max

/** A place a photo frame can sit. The Photos page has three; Widgets and Tools one spot each. */
enum class Slot(val id: String, val page: Page) {
    Wide("photos.wide", Page.Photos),
    Square1("photos.sq1", Page.Photos),
    Square2("photos.sq2", Page.Photos),
    WidgetsSpot("widgets.spot", Page.Widgets),
    ToolsSpot("tools.spot", Page.Tools),
}

/**
 * One photo: a favourite (a copy in the launcher's own files), a photo in the picked folder, or one
 * of the theme's sample pictures (an asset) shown until there are photos of your own.
 */
data class PhotoRef(val key: String, val file: File?, val uri: Uri?, val name: String, val asset: String? = null)

/**
 * ✿ my pictures: favourites picked with Android's photo picker (copied in, so the launcher needs no
 * storage permission and only ever sees what was picked) plus, optionally, the photos of one folder
 * picked through the system file picker. Also remembers which photo each frame shows.
 */
class PhotoStore(private val context: Context, private val settings: Settings) {
    private val prefs = context.getSharedPreferences("k95_photos", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "photos").apply { mkdirs() }

    private var favIds by mutableStateOf(prefs.getString("favs", "").orEmpty().split(',').filter { it.isNotEmpty() })
    private var folderPhotos by mutableStateOf(emptyList<PhotoRef>())
    var importing by mutableStateOf(false)
        private set

    /** Folder photos and theme pictures you removed: they stay where they are, just not shown. */
    private var hidden by mutableStateOf(prefs.getStringSet("hidden", emptySet()).orEmpty().toSet())
    val hiddenCount get() = hidden.size

    private val own: List<PhotoRef>
        get() = favIds.map { PhotoRef("fav:$it", File(dir, "$it.jpg"), null, "favourite") } +
            folderPhotos.filter { it.key !in hidden }

    private val showTheme get() = settings.themePhotos || own.isEmpty()

    /**
     * Every photo: favourites first (in the order picked), then the folder's (newest first), then
     * the current theme's pictures (unless turned off, and always while you have none).
     */
    val feed: List<PhotoRef>
        get() = if (showTheme) own + themeWide + themeSquare else own

    /**
     * The photos one frame flips through: your own photos fit any frame; theme pictures keep to
     * their shape (wide ones in the wide frame and the page strips, square ones in square frames).
     */
    fun feedFor(s: Slot): List<PhotoRef> {
        if (!showTheme) return own
        val square = s == Slot.Square1 || s == Slot.Square2
        // A theme without square art (Retro Girly) lends its wide pictures to the square frames.
        return own + if (square) themeSquare.ifEmpty { themeWide } else themeWide
    }

    /** assets/photos-sample/<theme>/<wide|square>/, from the theme packs (scripts/import-theme-pictures.sh). */
    private val themeDir get() = if (settings.themeId == "girly") "girly" else "cozy"
    private val themeWide get() = themePictures("$themeDir/wide").filter { it.key !in hidden }
    private val themeSquare get() = themePictures("$themeDir/square").filter { it.key !in hidden }

    private val listed = HashMap<String, List<PhotoRef>>()
    private fun themePictures(sub: String): List<PhotoRef> = listed.getOrPut(sub) {
        val path = "$SAMPLE_DIR/$sub"
        runCatching { context.assets.list(path)?.toList() }.getOrNull().orEmpty().sorted()
            .map { PhotoRef("theme:$sub/$it", null, null, "theme picture", asset = "$path/$it") }
    }

    val favourites: List<PhotoRef> get() = feed.filter { it.file != null }

    /** A favourite is deleted (the launcher's copy only); a folder photo or theme picture is hidden. */
    fun removePhoto(ref: PhotoRef) {
        if (ref.file != null) { removeFavourite(ref); return }
        hidden = hidden + ref.key
        prefs.edit().putStringSet("hidden", hidden).commit()
    }

    fun unhideAll() {
        hidden = emptySet()
        prefs.edit().remove("hidden").commit()
    }
    val hasFolder get() = settings.photosTree.isNotEmpty()

    /** Slot → photo key; "" = a frame showing its default photo; absent = no frame there. */
    private val frames = mutableStateMapOf<Slot, String>().apply {
        for (s in Slot.entries) {
            val v = prefs.getString("slot_${s.id}", null)
            when {
                v == null -> if (s.page == Page.Photos) put(s, "") // default: frames on Photos only
                v != NONE -> put(s, v)
            }
        }
    }

    fun hasFrame(s: Slot) = s in frames
    /** Empty places a frame can move to; pages hidden in Settings › Pages… are left out. */
    fun freeSlots(): List<Slot> = Slot.entries.filter { it !in frames && it.page !in settings.hiddenPages }

    /** The photo a frame shows, or null when there is no frame or no photos at all. */
    fun photoFor(s: Slot): PhotoRef? {
        val key = frames[s] ?: return null
        val all = feedFor(s)
        if (all.isEmpty()) return null
        return all.firstOrNull { it.key == key } ?: all[DEFAULT_INDEX.getValue(s) % all.size]
    }

    fun next(s: Slot, dir: Int = 1) {
        val all = feedFor(s)
        if (all.isEmpty() || s !in frames) return
        val i = all.indexOf(photoFor(s)).coerceAtLeast(0)
        set(s, all[(i + dir + all.size) % all.size].key)
    }

    fun show(s: Slot, key: String) = set(s, key)

    /**
     * OK on a small frame: it trades photos with the wide one. Theme pictures keep to their shape,
     * so when either one is a theme picture the square frame just shows its next photo.
     */
    fun swapWithWide(s: Slot) {
        if (s == Slot.Wide || s !in frames || Slot.Wide !in frames) return
        val a = photoFor(s) ?: return
        val b = photoFor(Slot.Wide) ?: return
        if (a.asset != null || b.asset != null) { next(s); return }
        set(s, b.key)
        set(Slot.Wide, a.key)
    }

    fun move(from: Slot, to: Slot) {
        if (from !in frames || to in frames) return
        // A theme picture that doesn't fit the new place's shape: the frame starts on its default.
        val key = photoFor(from)?.key?.takeIf { k -> feedFor(to).any { it.key == k } } ?: ""
        set(to, key)
        remove(from)
    }

    fun create(s: Slot) { if (s !in frames) set(s, "") }

    fun remove(s: Slot) {
        frames.remove(s)
        prefs.edit().putString("slot_${s.id}", NONE).commit()
    }

    private fun set(s: Slot, key: String) {
        frames[s] = key
        prefs.edit().putString("slot_${s.id}", key).commit()
    }

    // ---- favourites ------------------------------------------------------------------------------

    /** Copies picked photos in, upright and at most 1024 px on the long side. */
    suspend fun addFavourites(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importing = true
        val added = withContext(Dispatchers.IO) {
            uris.mapNotNull { uri ->
                runCatching {
                    val fit = { w: Int, h: Int ->
                        val long = max(w, h)
                        if (long > MAX_SIDE) {
                            val f = MAX_SIDE.toFloat() / long
                            (w * f).toInt() to (h * f).toInt()
                        } else null
                    }
                    val bmp = if (Build.VERSION.SDK_INT >= 28) {
                        val src = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(src) { d, info, _ ->
                            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            fit(info.size.width, info.size.height)?.let { (w, h) -> d.setTargetSize(w, h) }
                        }
                    } else {
                        decodeLegacy({ context.contentResolver.openInputStream(uri)!! }, fit)!!
                    }
                    val id = UUID.randomUUID().toString().take(12)
                    File(dir, "$id.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    bmp.recycle()
                    id
                }.getOrNull()
            }
        }
        favIds = favIds + added
        saveFavs()
        importing = false
    }

    fun removeFavourite(ref: PhotoRef) {
        val id = ref.key.removePrefix("fav:")
        File(dir, "$id.jpg").delete()
        PhotoBitmaps.forget(ref.key)
        favIds = favIds - id
        saveFavs()
    }

    private fun saveFavs() { prefs.edit().putString("favs", favIds.joinToString(",")).commit() }

    // ---- folder ----------------------------------------------------------------------------------

    /** Called with the folder picked in the system picker; null clears it. */
    fun setFolder(tree: Uri?) {
        if (tree == null) {
            settings.photosTree = ""
            settings.photosName = ""
            folderPhotos = emptyList()
            return
        }
        runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val id = DocumentsContract.getTreeDocumentId(tree)
        settings.photosTree = tree.toString()
        settings.photosName = id.substringAfterLast('/').substringAfterLast(':').ifEmpty { "folder" }
    }

    /** Re-reads the folder: images in it and one level down, newest first (at most 60). */
    suspend fun loadFolder() {
        if (!hasFolder) { folderPhotos = emptyList(); return }
        val tree = Uri.parse(settings.photosTree)
        folderPhotos = withContext(Dispatchers.IO) {
            runCatching {
                val found = ArrayList<Pair<PhotoRef, Long>>()
                fun visit(parent: String, depth: Int) {
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
                    val cols = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    )
                    context.contentResolver.query(children, cols, null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0)
                            val name = c.getString(1) ?: continue
                            if (name.startsWith(".")) continue
                            val mime = c.getString(2).orEmpty()
                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                if (depth < 1) visit(id, depth + 1)
                            } else if (mime.startsWith("image/")) {
                                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                                found += PhotoRef("dir:$id", null, uri, name) to c.getLong(3)
                            }
                        }
                    }
                }
                visit(DocumentsContract.getTreeDocumentId(tree), 0)
                found.sortedByDescending { it.second }.take(MAX_FOLDER).map { it.first }
            }.getOrDefault(emptyList())
        }
    }

    companion object {
        private const val NONE = "-"
        private const val SAMPLE_DIR = "photos-sample"
        private const val MAX_SIDE = 1024
        private const val MAX_FOLDER = 60
        /** Which photo a new frame starts on, so the three Photos frames don't all show the same one. */
        private val DEFAULT_INDEX = mapOf(
            Slot.Wide to 0, Slot.Square1 to 1, Slot.Square2 to 2, Slot.WidgetsSpot to 0, Slot.ToolsSpot to 1,
        )
    }
}

/** Decoded photos at the size they are shown, in a small memory cache (~6 MB). */
object PhotoBitmaps {
    private val cache = object : LruCache<String, ImageBitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private fun id(ref: PhotoRef, w: Int, h: Int) = "${ref.key}@${w}x$h"

    fun cached(ref: PhotoRef, w: Int, h: Int): ImageBitmap? = cache.get(id(ref, w, h))

    fun forget(key: String) {
        cache.snapshot().keys.filter { it.startsWith("$key@") }.forEach { cache.remove(it) }
    }

    /** Decodes [ref] just big enough to cover [w]×[h] (EXIF rotation applied). */
    suspend fun load(context: Context, ref: PhotoRef, w: Int, h: Int): ImageBitmap? {
        cached(ref, w, h)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val cover = { iw: Int, ih: Int ->
                    val s = max(w.toFloat() / iw, h.toFloat() / ih)
                    if (s < 1f) ceil(iw * s).toInt() to ceil(ih * s).toInt() else null
                }
                if (Build.VERSION.SDK_INT >= 28) {
                    val src = when {
                        ref.file != null -> ImageDecoder.createSource(ref.file)
                        ref.asset != null -> ImageDecoder.createSource(context.assets, ref.asset)
                        else -> ImageDecoder.createSource(context.contentResolver, ref.uri!!)
                    }
                    ImageDecoder.decodeBitmap(src) { d, info, _ ->
                        cover(info.size.width, info.size.height)?.let { (tw, th) -> d.setTargetSize(tw, th) }
                    }.asImageBitmap()
                } else {
                    val open = {
                        when {
                            ref.file != null -> ref.file.inputStream()
                            ref.asset != null -> context.assets.open(ref.asset)
                            else -> context.contentResolver.openInputStream(ref.uri!!)!!
                        }
                    }
                    decodeLegacy(open, cover)!!.asImageBitmap()
                }
            }.getOrNull()
        } ?: return null
        cache.put(id(ref, w, h), bmp)
        return bmp
    }
}

/**
 * Android 5–8 (no ImageDecoder): decode with BitmapFactory, sampled down by powers of two, then
 * turned upright from EXIF and scaled to exactly [size] of the upright picture (null = keep size).
 */
/** [filter] = false scales with nearest-neighbour (user icons: pixel art stays crisp). */
internal fun decodeLegacy(
    open: () -> java.io.InputStream,
    size: (w: Int, h: Int) -> Pair<Int, Int>?,
    filter: Boolean = true,
): Bitmap? {
    val rotation = runCatching {
        open().use { androidx.exifinterface.media.ExifInterface(it).rotationDegrees }
    }.getOrDefault(0)
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sideways = rotation == 90 || rotation == 270
    val uw = if (sideways) bounds.outHeight else bounds.outWidth
    val uh = if (sideways) bounds.outWidth else bounds.outHeight
    val target = size(uw, uh)
    var sample = 1
    if (target != null) while (uw / (sample * 2) >= target.first && uh / (sample * 2) >= target.second) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    var bmp = open().use { android.graphics.BitmapFactory.decodeStream(it, null, opts) } ?: return null
    if (rotation != 0) {
        val m = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
        val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (turned !== bmp) bmp.recycle()
        bmp = turned
    }
    if (target != null && (bmp.width != target.first || bmp.height != target.second)) {
        val scaled = Bitmap.createScaledBitmap(bmp, target.first, target.second, filter)
        if (scaled !== bmp) bmp.recycle()
        bmp = scaled
    }
    return bmp
}
