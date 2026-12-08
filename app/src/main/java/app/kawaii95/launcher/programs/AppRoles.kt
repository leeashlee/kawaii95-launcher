package app.kawaii95.launcher.programs

import app.kawaii95.launcher.util.service
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager

/** A pixel icon for each theme (asset paths); null = letter tile in that theme. */
data class RoleIcon(val camp: String?, val girly: String?)

/**
 * Guesses an icon for apps that design/icon-map.json doesn't know, from the job Android says they
 * do: the default phone and SMS apps, and apps that declare themselves the calculator, browser,
 * gallery… (Intent.CATEGORY_APP_*). This works on any phone, whatever the maker calls its apps.
 * The packages behind each job are read once per app-list load (no permission needed; the
 * matching <queries> are in the manifest).
 */
class AppRoles(private val context: Context) {

    private fun same(name: String) = RoleIcon("icons/cozy/$name.png", "icons/retro/$name.png")

    // Most specific first: a package keeps the first role it matches.
    private val categoryRoles = listOf(
        Intent.CATEGORY_APP_CALCULATOR to same("calculator"),
        Intent.CATEGORY_APP_CONTACTS to same("contacts"),
        Intent.CATEGORY_APP_MESSAGING to same("messages"),
        Intent.CATEGORY_APP_GALLERY to same("photos"),
        Intent.CATEGORY_APP_MUSIC to same("music"),
        Intent.CATEGORY_APP_MAPS to same("maps"),
        Intent.CATEGORY_APP_FILES to same("files"),
        Intent.CATEGORY_APP_MARKET to same("play-store"),
        Intent.CATEGORY_APP_EMAIL to RoleIcon("icons/cozy-all/mail.png", "icons/retro-all/mail.png"),
        Intent.CATEGORY_APP_CALENDAR to RoleIcon("icons/cozy-all/calender.png", "icons/retro-all/calendar.png"),
        Intent.CATEGORY_APP_BROWSER to RoleIcon("icons/cozy-all/safari.png", "icons/retro-all/internet.png"),
        "android.intent.category.APP_WEATHER" to RoleIcon("icons/cozy-all/weather.png", null),
        "android.intent.category.APP_FITNESS" to RoleIcon("icons/cozy-all/fitness.png", "icons/retro/pedometer.png"),
    )

    /** Package name → icon, for this phone's apps right now. */
    fun byPackage(): Map<String, RoleIcon> {
        val pm = context.packageManager
        val out = LinkedHashMap<String, RoleIcon>()
        fun put(pkg: String?, icon: RoleIcon) { if (pkg != null && pkg !in out) out[pkg] = icon }
        fun query(intent: Intent, icon: RoleIcon) =
            runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
                .forEach { put(it.activityInfo.packageName, icon) }

        if (Build.VERSION.SDK_INT >= 23) {
            put(runCatching { context.service<TelecomManager>().defaultDialerPackage }.getOrNull(), same("phone"))
        } else {
            query(Intent(Intent.ACTION_DIAL), same("phone"))
        }
        put(runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(), same("messages"))
        query(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), same("camera"))
        query(Intent(AlarmClock.ACTION_SHOW_ALARMS), same("clock"))
        query(Intent(Settings.ACTION_SETTINGS), same("settings"))
        categoryRoles.forEach { (cat, icon) -> query(Intent(Intent.ACTION_MAIN).addCategory(cat), icon) }
        return out
    }

    /** Last resort: the category the app's developer picked (music, photo and map apps). */
    fun byAppCategory(info: ApplicationInfo): RoleIcon? = if (Build.VERSION.SDK_INT < 26) null else when (info.category) {
        ApplicationInfo.CATEGORY_AUDIO -> same("music")
        ApplicationInfo.CATEGORY_IMAGE -> same("photos")
        ApplicationInfo.CATEGORY_MAPS -> same("maps")
        else -> null
    }
}
