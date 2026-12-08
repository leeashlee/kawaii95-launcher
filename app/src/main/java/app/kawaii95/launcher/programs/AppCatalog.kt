package app.kawaii95.launcher.programs

import app.kawaii95.launcher.util.service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.util.Locale

/** A launchable app as the Programs page shows it. */
data class AppEntry(
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val iconCamp: String?,
    val iconGirly: String?,
    /** The name the app gives itself (shown in properties). */
    val sysLabel: String = label,
    /** The user changed its name or icon (Programs › # › properties). */
    val customized: Boolean = false,
)

/**
 * Every launchable app (MAIN/LAUNCHER), through LauncherApps: the API made for launchers. It needs no
 * permission and lists apps without the package-visibility `<queries>` dance.
 */
class AppCatalog(private val context: Context) {
    private val launcherApps = context.service<LauncherApps>()
    private val iconMap by lazy { IconMap.load(context) }
    private val roles = AppRoles(context)
    val overrides = AppOverrides(context)
    private val changed = Channel<Unit>(Channel.CONFLATED)

    /** Reload the list soon (after the user changed an app's name or icon). */
    fun refresh() { changed.trySend(Unit) }

    /** Reads the app list. Slow-ish (labels come from each app's resources): call off the main thread. */
    fun load(): List<AppEntry> {
        val user = Process.myUserHandle()
        val homeScreens = homeActivities()
        val roleIcons = roles.byPackage()
        return launcherApps.getActivityList(null, user)
            .filter { it.componentName.packageName != context.packageName }
            .filter { it.componentName !in homeScreens } // other launchers' home screens
            .map { info ->
                val c = info.componentName
                val sysLabel = info.label?.toString()?.trim().orEmpty().ifEmpty { c.packageName }
                // Icon: the user's pick, else the hand-made map, else a guess from the app's job.
                val m = iconMap.match(c.packageName, c.className, sysLabel)
                val guess = if (m?.iconCamp != null || m?.iconGirly != null) null
                    else roleIcons[c.packageName] ?: roles.byAppCategory(info.applicationInfo)
                val o = overrides.get(c)
                AppEntry(
                    label = o?.label ?: m?.label ?: sysLabel,
                    component = c,
                    user = user,
                    iconCamp = o?.camp ?: m?.iconCamp ?: guess?.camp,
                    iconGirly = o?.girly ?: m?.iconGirly ?: guess?.girly,
                    sysLabel = sysLabel,
                    customized = o != null,
                )
            }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    private fun homeActivities(): Set<ComponentName> {
        val pm = context.packageManager
        return listOf(Intent.CATEGORY_HOME, "android.intent.category.SECONDARY_HOME").flatMap { cat ->
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0)
                .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
        }.toSet()
    }

    fun launch(app: AppEntry) {
        runCatching { launcherApps.startMainActivity(app.component, app.user, null, null) }
            .onFailure { Toast.makeText(context, "Can't open ${app.label}", Toast.LENGTH_SHORT).show() }
    }

    /** Emits the list now and again whenever an app is installed, removed or changed. Runs until cancelled. */
    suspend fun watch(onApps: (List<AppEntry>) -> Unit) {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) { changed.trySend(Unit) }
            override fun onPackageAdded(packageName: String, user: UserHandle) { changed.trySend(Unit) }
            override fun onPackageChanged(packageName: String, user: UserHandle) { changed.trySend(Unit) }
            override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) { changed.trySend(Unit) }
            override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) { changed.trySend(Unit) }
        }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        try {
            changed.trySend(Unit) // first load
            for (u in changed) onApps(withContext(Dispatchers.IO) { load() })
        } finally {
            launcherApps.unregisterCallback(callback)
        }
    }
}
