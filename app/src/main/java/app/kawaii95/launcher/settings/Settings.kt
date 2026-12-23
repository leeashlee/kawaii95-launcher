package app.kawaii95.launcher.settings

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import app.kawaii95.launcher.Page
import app.kawaii95.launcher.programs.AppRole
import app.kawaii95.launcher.theme.K95Colors
import app.kawaii95.launcher.theme.K95Themes
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** The pages Settings › Pages… can turn off, in ring order. */
val HIDEABLE_PAGES = listOf(Page.Dial, Page.Widgets, Page.Tools, Page.Photos)

/**
 * Every user setting, saved in the "k95" SharedPreferences. Each value is also Compose state, so
 * the UI redraws as soon as a setting changes (Settings window, Start › Theme…).
 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("k95", Context.MODE_PRIVATE)

    var themeId by string("theme", "camp")
    var wallpaper by bool("wallpaper", true)
    /** Each theme's wallpaper (asset path); empty = the theme's default. */
    var wallpaperCamp by string("wallpaper_camp", "")
    var wallpaperGirly by string("wallpaper_girly", "")
    var decorations by bool("decorations", true)
    var pet by string("pet", "cat1")

    /** The themed skin over Android's lock (see lock/LockWatcher). */
    var lockScreen by bool(app.kawaii95.launcher.lock.LockWatcher.KEY_ENABLED, false)

    /** A theme's chosen wallpaper (asset path), whether or not wallpapers are on. */
    fun wallpaperOf(theme: K95Colors): String =
        (if (theme == K95Themes.Girly) wallpaperGirly else wallpaperCamp).ifEmpty { theme.wallpaper }

    /** Weather: off while the city is empty (no network calls at all). */
    var weatherCity by string("weather_city", "")
    var weatherLat by string("weather_lat", "")
    var weatherLon by string("weather_lon", "")
    var fahrenheit by bool("fahrenheit", false)
    /** Weather from the phone's rough location instead of [weatherCity]. */
    var weatherHere by bool("weather_here", false)

    var stepGoal by int("step_goal", 6000)

    /** Free space at the top for a camera hole, in design px; -1 = what Android reports. */
    var topSpace by int("top_space", -1)

    /** The package each [AppRole] button opens ("" = its default), and whether detection has run. */
    private var radioApp by string("radio_app", "")
    private var radioDetected by bool("radio_detected", false)
    private var magnifierApp by string("magnifier_app", "")
    private var magnifierDetected by bool("magnifier_detected", false)

    fun roleApp(role: AppRole) = if (role == AppRole.Radio) radioApp else magnifierApp
    fun setRoleApp(role: AppRole, pkg: String) {
        if (role == AppRole.Radio) radioApp = pkg else magnifierApp = pkg
    }
    fun roleDetected(role: AppRole) = if (role == AppRole.Radio) radioDetected else magnifierDetected
    fun setRoleDetected(role: AppRole) {
        if (role == AppRole.Radio) radioDetected = true else magnifierDetected = true
    }

    /** Ask GitHub once a day whether a newer release exists (see update/UpdateChecker). On by default. */
    var updateCheck by bool("update_check", true)

    /**
     * Pages turned off in Settings › Pages… ([Page.name]s). Only [HIDEABLE_PAGES] can be hidden:
     * Home is the base and Programs the only way to every app.
     */
    private val hiddenState = mutableStateOf(
        prefs.getStringSet("hidden_pages", emptySet()).orEmpty()
            .mapNotNull { n -> HIDEABLE_PAGES.firstOrNull { it.name == n } }.toSet()
    )
    var hiddenPages: Set<Page>
        get() = hiddenState.value
        set(v) {
            val keep = v.filter { it in HIDEABLE_PAGES }.toSet()
            hiddenState.value = keep
            prefs.edit().putStringSet("hidden_pages", keep.map { it.name }.toSet()).apply()
        }

    /** Notes widget: the folder picked through the system file picker (a tree URI), and its name. */
    var notesTree by string("notes_tree", "")
    var notesName by string("notes_name", "")

    /** Photos: an optional folder (tree URI) whose pictures join the favourites, and its name. */
    var photosTree by string("photos_tree", "")
    var photosName by string("photos_name", "")
    /** The theme pack's sample pictures follow your own photos in the frames. */
    var themePhotos by bool("theme_photos", true)

    /** Home tiles picked by the user, slot 0..8 → app; null keeps the default tile. */
    private val tileStates = List(9) { i -> mutableStateOf(prefs.getString("tile_$i", null)) }
    fun tileApp(slot: Int): ComponentName? = tileStates[slot].value?.let(ComponentName::unflattenFromString)
    fun setTileApp(slot: Int, c: ComponentName?) {
        val s = c?.flattenToString()
        tileStates[slot].value = s
        prefs.edit().apply { if (s == null) remove("tile_$slot") else putString("tile_$slot", s) }.commit()
    }

    // ---- delegates ---------------------------------------------------------------------------

    private fun <T> pref(initial: T, write: (T) -> Unit) = object : ReadWriteProperty<Any?, T> {
        val state: MutableState<T> = mutableStateOf(initial)
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            state.value = value
            write(value)
        }
    }

    private fun bool(key: String, def: Boolean) =
        pref(prefs.getBoolean(key, def)) { prefs.edit().putBoolean(key, it).apply() }

    private fun int(key: String, def: Int) =
        pref(prefs.getInt(key, def)) { prefs.edit().putInt(key, it).apply() }

    private fun string(key: String, def: String) =
        pref(prefs.getString(key, def) ?: def) { prefs.edit().putString(key, it).apply() }
}
