package app.kawaii95.launcher.components

import android.content.Context
import android.util.Base64
import app.kawaii95.launcher.BuildConfig
import app.kawaii95.launcher.art.UserArt
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Opens art from the APK's assets. The public build ships some art encrypted (Retro Girly's full
 * icon set, whose license allows it inside the finished app but not as a loose icon library): the
 * build turns `name.png` into `name.png.k95` (12-byte IV + AES-GCM), see app/build.gradle.kts.
 * Callers keep using the plain `name.png` path; this decrypts in memory when needed.
 * Paths starting with `file:` are the user's own pictures, read from private storage (see UserArt).
 */
object ArtAssets {
    private const val SUFFIX = ".k95"
    private val key by lazy {
        BuildConfig.ART_KEY.takeIf { it.isNotEmpty() }?.let { SecretKeySpec(Base64.decode(it, Base64.DEFAULT), "AES") }
    }

    fun open(context: Context, path: String): InputStream = if (UserArt.isUser(path)) {
        // The user's own picture, copied into private storage (see UserArt).
        UserArt.file(context, path)?.inputStream() ?: throw FileNotFoundException(path)
    } else try {
        context.assets.open(path)
    } catch (e: FileNotFoundException) {
        val k = key ?: throw e
        val data = context.assets.open(path + SUFFIX).use { it.readBytes() }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, data, 0, 12))
        ByteArrayInputStream(c.doFinal(data, 12, data.size - 12))
    }

    /** File names in an assets folder, with encrypted ones listed under their plain name. */
    fun list(context: Context, dir: String): List<String> =
        runCatching { context.assets.list(dir)?.toList() }.getOrNull().orEmpty().map { it.removeSuffix(SUFFIX) }
}
