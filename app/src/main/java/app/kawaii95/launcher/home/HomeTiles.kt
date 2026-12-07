package app.kawaii95.launcher.home

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast

/** What a Home tile opens. */
sealed interface TileTarget {
    /** Tries each intent in order and starts the first that resolves. */
    data class Intents(val intents: List<Intent>) : TileTarget
    /** Jumps to the Programs page (M2). */
    data object Programs : TileTarget
}

data class TileSpec(
    val label: String,
    /** File name inside the theme's icon folder (icons/cozy or icons/retro). */
    val icon: String,
    val target: TileTarget,
)

private fun mainOf(category: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)
private fun launcherOf(pkg: String) =
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)

/**
 * Default 3x3 Home grid (SPEC › Home). Phone-specific packages come first, generic Android
 * intents second, so the tiles also work on another phone. Picking tiles by long-press comes later.
 */
val DefaultHomeTiles = listOf(
    TileSpec("Phone", "phone.png", TileTarget.Intents(listOf(Intent(Intent.ACTION_DIAL)))),
    TileSpec("Messages", "messages.png", TileTarget.Intents(listOf(launcherOf("com.android.mms"), mainOf(Intent.CATEGORY_APP_MESSAGING)))),
    TileSpec("Contacts", "contacts.png", TileTarget.Intents(listOf(launcherOf("com.hnlens.contacts"), mainOf(Intent.CATEGORY_APP_CONTACTS)))),
    TileSpec("Camera", "camera.png", TileTarget.Intents(listOf(launcherOf("com.hnlens.camera"), Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))),
    TileSpec("Photos", "photos.png", TileTarget.Intents(listOf(mainOf(Intent.CATEGORY_APP_GALLERY)))),
    TileSpec("Music", "music.png", TileTarget.Intents(listOf(launcherOf("org.oxycblt.auxio"), launcherOf("com.google.android.apps.youtube.music"), mainOf(Intent.CATEGORY_APP_MUSIC)))),
    TileSpec("Notes", "notes.png", TileTarget.Intents(listOf(launcherOf("md.obsidian")))),
    TileSpec("Settings", "settings.png", TileTarget.Intents(listOf(Intent(Settings.ACTION_SETTINGS)))),
    // App store: Aurora (FOSS Play client) first, then Obtainium, then the Play Store.
    TileSpec("Store", "apps.png", TileTarget.Intents(listOf(launcherOf("com.aurora.store"), launcherOf("dev.imranr.obtainium"), launcherOf("com.android.vending")))),
)

/** Starts the tile's app. Returns false if nothing on the phone can open it. */
fun launchTile(context: Context, spec: TileSpec): Boolean {
    val target = spec.target as? TileTarget.Intents ?: return false
    for (intent in target.intents) {
        val resolved = resolveForLaunch(context.packageManager, intent) ?: continue
        try {
            context.startActivity(resolved.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: ActivityNotFoundException) {
            // try the next one
        } catch (_: SecurityException) {
        }
    }
    Toast.makeText(context, "No app for ${spec.label}", Toast.LENGTH_SHORT).show()
    return false
}

/**
 * Launcher activities often lack CATEGORY_DEFAULT, so a loose "this package's launcher" or
 * "any music app" intent fails in startActivity. Like other launchers, resolve those to an
 * explicit component first. Plain action intents (DIAL, SETTINGS, camera) are left alone so the
 * user's default app still wins.
 */
private fun resolveForLaunch(pm: PackageManager, intent: Intent): Intent? {
    val selector = intent.selector
    if (selector == null && intent.`package` == null) return Intent(intent)
    val probe = selector ?: intent
    val info = pm.queryIntentActivities(probe, 0).firstOrNull()?.activityInfo ?: return null
    return if (selector != null) {
        pm.getLaunchIntentForPackage(info.packageName)
    } else {
        Intent(intent).setPackage(null).setComponent(ComponentName(info.packageName, info.name))
    }
}

fun openHomeSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
