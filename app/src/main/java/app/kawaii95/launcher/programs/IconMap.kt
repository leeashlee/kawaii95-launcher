package app.kawaii95.launcher.programs

import android.content.Context
import org.json.JSONObject

/** One row of design/icon-map.json (copied into the APK's assets at build time). */
data class IconMapEntry(
    val label: String,
    val pkg: String?,
    val activity: String?,
    /** Asset paths relative to the APK's assets/ folder, e.g. "icons/cozy/phone.png". */
    val iconCamp: String?,
    val iconGirly: String?,
)

class IconMap(private val entries: List<IconMapEntry>) {

    /** Activity first, then package (entries that name an activity don't match by package), then label. */
    fun match(pkg: String, activity: String, label: String): IconMapEntry? =
        entries.firstOrNull { it.activity == activity }
            ?: entries.firstOrNull { it.activity == null && it.pkg == pkg }
            ?: entries.firstOrNull { it.activity == null && it.label.equals(label, ignoreCase = true) }

    companion object {
        fun load(context: Context): IconMap = runCatching {
            val json = context.assets.open("icon-map.json").bufferedReader().use { it.readText() }
            val apps = JSONObject(json).getJSONArray("apps")
            IconMap(List(apps.length()) { i ->
                val o = apps.getJSONObject(i)
                IconMapEntry(
                    label = o.getString("label"),
                    pkg = o.optStringOrNull("package"),
                    activity = o.optStringOrNull("activity"),
                    iconCamp = o.optStringOrNull("icon_camp")?.removePrefix("assets/"),
                    iconGirly = o.optStringOrNull("icon_girly")?.removePrefix("assets/"),
                )
            })
        }.getOrElse { IconMap(emptyList()) }

        private fun JSONObject.optStringOrNull(key: String): String? =
            if (isNull(key)) null else optString(key).ifEmpty { null }
    }
}
