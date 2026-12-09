package app.kawaii95.launcher.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kawaii95.launcher.BuildConfig
import app.kawaii95.launcher.settings.Settings
import app.kawaii95.launcher.util.Tls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** A newer release than the one installed. */
data class UpdateInfo(val version: String, val url: String)

/**
 * "A new version is out" notice. Asks GitHub for the latest release (the one request:
 * api.github.com/repos/…/releases/latest, no account, nothing about the phone or the user is sent)
 * at most once a day, while Settings › Updates is on. It never downloads or installs anything:
 * the notice opens the release page in the browser and you install it yourself.
 */
class UpdateChecker(private val context: Context, private val settings: Settings) {
    private val prefs = context.getSharedPreferences("k95_update", Context.MODE_PRIVATE)

    /** The newer release, or null (up to date, off, or not checked yet). Shown in the Start menu. */
    var available by mutableStateOf(readCache())
        private set

    /** Checks if it is on and the last check is over a day old (or [force]). Returns true if it found something new. */
    suspend fun check(force: Boolean = false): Boolean {
        if (!settings.updateCheck) { available = null; return false }
        val last = prefs.getLong("checked_at", 0L)
        val now = System.currentTimeMillis()
        if (!force && now - last in 0 until MIN_GAP_MS) { available = readCache(); return false }
        val latest = withContext(Dispatchers.IO) { runCatching { fetchLatest() }.getOrNull() } ?: return false
        prefs.edit().putLong("checked_at", now).putString("version", latest.version).putString("url", latest.url).apply()
        available = latest.takeIf { newer(it.version, BuildConfig.VERSION_NAME) }
        return available != null && prefs.getString("notified", "") != latest.version
    }

    /** Remember that the one-time toast for this version was shown. */
    fun markNotified() {
        available?.let { prefs.edit().putString("notified", it.version).apply() }
    }

    /** Opens the release page in the browser. */
    fun open() {
        val url = available?.url ?: return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun readCache(): UpdateInfo? {
        if (!settings.updateCheck) return null
        val v = prefs.getString("version", null) ?: return null
        val u = prefs.getString("url", null) ?: return null
        return UpdateInfo(v, u).takeIf { newer(v, BuildConfig.VERSION_NAME) }
    }

    private fun fetchLatest(): UpdateInfo {
        val c = URL(API).openConnection() as HttpURLConnection
        if (c is HttpsURLConnection) c.sslSocketFactory = Tls.socketFactory(context)
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "Kawaii95Launcher")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val tag = j.getString("tag_name").removePrefix("v")
            // Only ever send people to our own releases page, whatever the reply says.
            val url = j.optString("html_url").takeIf { it.startsWith(RELEASES) } ?: "$RELEASES/latest"
            return UpdateInfo(tag, url)
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private const val API = "https://api.github.com/repos/leeashlee/kawaii95-launcher/releases/latest"
        private const val RELEASES = "https://github.com/leeashlee/kawaii95-launcher/releases"
        private const val MIN_GAP_MS = 24L * 60 * 60 * 1000

        /** True if [a] is a higher version than [b] ("0.5.1" vs "0.5.0"); anything unparsable counts as not newer. */
        fun newer(a: String, b: String): Boolean {
            val x = a.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: return false }
            val y = b.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: return false }
            for (i in 0 until maxOf(x.size, y.size)) {
                val p = x.getOrElse(i) { 0 }
                val q = y.getOrElse(i) { 0 }
                if (p != q) return p > q
            }
            return false
        }
    }
}
