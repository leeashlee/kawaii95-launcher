package app.kawaii95.launcher.programs

import app.kawaii95.launcher.components.ArtAssets
import app.kawaii95.launcher.art.UserArt
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as SystemSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.kawaii95.launcher.theme.K95Colors
import app.kawaii95.launcher.theme.K95Themes

const val PICKER_COLUMNS = 4

/**
 * The properties window for one app (Programs: `#` or long-press a tile): rename it, pick its icon
 * from the theme's full pack, or reset it. Changes are saved in [AppOverrides] right away.
 * It also opens Android's own App info page and uninstall dialog for the app.
 */
class AppEditor(
    app: AppEntry,
    private val context: Context,
    private val catalog: AppCatalog,
    private val theme: () -> K95Colors,
    private val onClose: () -> Unit,
    /** The photo picker for "+ My picture…" (see LauncherState.pickImage). */
    private val pickImage: (onPicked: (Uri) -> Unit) -> Unit = {},
    private val scope: CoroutineScope? = null,
) {
    enum class Mode { Menu, Rename, Icons }
    enum class Row { Rename, Icon, Reset, AppInfo, Uninstall }

    /** Kept fresh when the app list reloads after a change. */
    var app by mutableStateOf(app)
    var mode by mutableStateOf(Mode.Menu)
        private set
    var row by mutableIntStateOf(0)
        private set
    var name by mutableStateOf(TextFieldValue(""))
    /** Icons offered in the picker (asset paths), for the current theme. */
    var icons by mutableStateOf(emptyList<String>())
        private set
    /** Icon grid focus: 0 = "+ My picture…", then [icons] (i - 1). */
    var iconFocus by mutableIntStateOf(0)
        private set

    /**
     * Android refuses to uninstall a system app that was never updated (FLAG_SYSTEM without
     * FLAG_UPDATED_SYSTEM_APP); "Uninstall" is greyed out for those. An updated one can go back to
     * its factory version, so it stays on.
     */
    val canUninstall: Boolean = try {
        val flags = context.packageManager.getApplicationInfo(app.component.packageName, 0).flags
        flags and ApplicationInfo.FLAG_SYSTEM == 0 || flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun enabled(r: Row) = r != Row.Uninstall || canUninstall

    private val current get() = catalog.overrides.get(app.component) ?: AppOverride()

    fun activate(r: Row) {
        row = r.ordinal
        when (r) {
            Row.Rename -> {
                name = TextFieldValue(app.label, TextRange(0, app.label.length))
                mode = Mode.Rename
            }
            Row.Icon -> {
                icons = iconsFor(theme())
                val now = if (theme().id == "girly") app.iconGirly else app.iconCamp
                // Your own picture (or nothing found) focuses "+ My picture…".
                iconFocus = icons.indexOf(now) + 1
                mode = Mode.Icons
            }
            Row.Reset -> {
                val o = current
                catalog.overrides.set(app.component, null)
                UserArt.delete(context, o.camp)
                UserArt.delete(context, o.girly)
                catalog.refresh()
            }
            Row.AppInfo -> open(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()), "Can't open App info")
            // The system dialog asks first. Once the app is gone, AppCatalog.watch reloads the list and
            // LauncherState.updateApps closes this window and forgets the app's tile and override.
            Row.Uninstall -> if (canUninstall) open(Intent(Intent.ACTION_DELETE, packageUri()), "Can't uninstall ${app.label}")
        }
    }

    private fun packageUri() = Uri.parse("package:${app.component.packageName}")

    private fun open(intent: Intent, failed: String) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
        }
    }

    fun saveName() {
        val n = name.text.trim()
        catalog.overrides.set(app.component, current.copy(label = n.ifEmpty { null }.takeIf { n != app.sysLabel }))
        catalog.refresh()
        mode = Mode.Menu
    }

    /**
     * Sets the icon for the current theme. If the other theme's pack has a file with the same name
     * (e.g. "camera.png"), that one is used there too, so both themes stay in step.
     */
    fun pickIcon(path: String) {
        val file = path.substringAfterLast('/')
        val girlyNow = theme().id == "girly"
        val other = if (girlyNow) K95Themes.Camp else K95Themes.Girly
        val twin = listOf("${other.iconDir}/$file", "${other.iconDir}-all/$file").firstOrNull { exists(it) }
        val o = current
        val next = if (girlyNow) o.copy(girly = path, camp = twin ?: o.camp) else o.copy(camp = path, girly = twin ?: o.girly)
        setIcons(o, next)
        mode = Mode.Menu
    }

    /** [i] 0 = "+ My picture…", else icons[i - 1]. */
    fun pickAt(i: Int) {
        if (i == 0) pickMine() else icons.getOrNull(i - 1)?.let(::pickIcon)
    }

    /** "+ My picture…": the photo picker; the picture becomes this app's icon in both themes. */
    fun pickMine() {
        val component = app.component
        pickImage { uri ->
            val s = scope ?: return@pickImage
            s.launch {
                val path = UserArt.importIcon(context, uri)
                if (path == null) {
                    Toast.makeText(context, "Can't read that picture", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val o = catalog.overrides.get(component) ?: AppOverride()
                setIcons(o, o.copy(camp = path, girly = path), component)
                if (app.component == component && mode == Mode.Icons) mode = Mode.Menu
            }
        }
    }

    /** Saves [next] and deletes your own pictures that [old] used and [next] no longer does. */
    private fun setIcons(old: AppOverride, next: AppOverride, component: android.content.ComponentName = app.component) {
        catalog.overrides.set(component, next)
        catalog.refresh()
        for (p in setOf(old.camp, old.girly)) if (p != next.camp && p != next.girly) UserArt.delete(context, p)
    }

    fun cancel() {
        if (mode == Mode.Menu) onClose() else mode = Mode.Menu
    }

    /** Returns true when handled. While renaming, typing keys go to the keyboard (TT9) and the text field. */
    fun onKey(e: KeyEvent, down: Boolean, up: Boolean): Boolean {
        val code = e.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return false
        val ok = code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        when (mode) {
            Mode.Rename -> {
                if (code == KeyEvent.KEYCODE_BACK) { if (up && !e.isCanceled) cancel(); return true }
                if (ok) { if (up && !e.isCanceled) saveName(); return true }
                return false
            }
            Mode.Icons -> {
                val n = icons.size + 1
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down && iconFocus > 0) iconFocus--
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && iconFocus < n - 1) iconFocus++
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) iconFocus = (iconFocus - PICKER_COLUMNS).coerceAtLeast(0)
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) iconFocus = (iconFocus + PICKER_COLUMNS).coerceAtMost(n - 1)
                    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL -> if (up && !e.isCanceled) cancel()
                    else -> if (ok && up && !e.isCanceled) pickAt(iconFocus)
                }
                return true
            }
            Mode.Menu -> {
                val rows = Row.entries
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) step(-1)
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) step(+1)
                    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_POUND, KeyEvent.KEYCODE_STAR ->
                        if (up && !e.isCanceled) onClose()
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                        val i = code - KeyEvent.KEYCODE_1
                        if (up && i < rows.size && enabled(rows[i])) activate(rows[i])
                    }
                    else -> if (ok && up && !e.isCanceled && enabled(rows[row])) activate(rows[row])
                }
                return true
            }
        }
    }

    /** Moves the menu focus up or down (wrapping), skipping greyed-out rows. */
    private fun step(dir: Int) {
        val rows = Row.entries
        var r = row
        do { r = (r + dir + rows.size) % rows.size } while (!enabled(rows[r]) && r != row)
        row = r
    }

    // ---- icon lists -------------------------------------------------------------------------

    private fun list(dir: String) = ArtAssets.list(context, dir)
        .filter { it.endsWith(".png") }.sorted().map { "$dir/$it" }

    private fun exists(path: String) = path.substringAfterLast('/') in list(path.substringBeforeLast('/')).map { it.substringAfterLast('/') }

    /** The theme's hand-picked icons first, then the rest of its full pack (same file names skipped). */
    private fun iconsFor(t: K95Colors): List<String> {
        val picked = list(t.iconDir)
        val names = picked.map { it.substringAfterLast('/') }.toSet()
        return picked + list("${t.iconDir}-all").filter { it.substringAfterLast('/') !in names }
    }
}
