package app.kawaii95.launcher.programs

import android.content.ComponentName
import android.content.Context
import org.json.JSONObject

/** What the user changed for one app: its name and/or its icon in each theme (null = default). */
data class AppOverride(val label: String? = null, val camp: String? = null, val girly: String? = null) {
    val isEmpty get() = label == null && camp == null && girly == null
}

/**
 * The user's own names and icons for apps (Programs › # › properties), saved on the phone.
 * They win over design/icon-map.json and over the automatic guesses.
 */
class AppOverrides(context: Context) {
    private val prefs = context.getSharedPreferences("k95_app_overrides", Context.MODE_PRIVATE)

    private fun key(c: ComponentName) = c.flattenToShortString()

    fun get(c: ComponentName): AppOverride? {
        val json = prefs.getString(key(c), null) ?: return null
        return runCatching {
            val o = JSONObject(json)
            AppOverride(o.optStringOrNull("label"), o.optStringOrNull("camp"), o.optStringOrNull("girly"))
        }.getOrNull()
    }

    /** Every app with an override. */
    fun components(): List<ComponentName> =
        prefs.all.keys.mapNotNull(ComponentName::unflattenFromString)

    fun set(c: ComponentName, o: AppOverride?) {
        if (o == null || o.isEmpty) {
            prefs.edit().remove(key(c)).commit() // written now: rare, tiny, and must survive the app being killed
            return
        }
        val json = JSONObject().apply {
            o.label?.let { put("label", it) }
            o.camp?.let { put("camp", it) }
            o.girly?.let { put("girly", it) }
        }
        prefs.edit().putString(key(c), json.toString()).commit()
    }

    private fun JSONObject.optStringOrNull(name: String) = if (has(name) && !isNull(name)) getString(name) else null
}
