package app.kawaii95.launcher.settings

import app.kawaii95.launcher.util.hasDndAccess
import app.kawaii95.launcher.util.canWriteSettings
import app.kawaii95.launcher.util.canDrawOverlays
import androidx.core.app.ActivityCompat
import app.kawaii95.launcher.util.service
import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.kawaii95.launcher.LauncherState
import app.kawaii95.launcher.Page
import app.kawaii95.launcher.util.GEAR
import app.kawaii95.launcher.REQ_LOCATION
import app.kawaii95.launcher.REQ_STEPS
import app.kawaii95.launcher.home.DefaultHomeTiles
import app.kawaii95.launcher.lock.LockInbox
import app.kawaii95.launcher.photos.PHOTO_COLUMNS
import app.kawaii95.launcher.programs.AppEntry
import app.kawaii95.launcher.programs.AppRole
import app.kawaii95.launcher.art.UserArt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import android.provider.Settings as SystemSettings

const val PET_COLUMNS = 5
const val WALL_COLUMNS = 4

private const val TOP_SPACE_MAX = 120
private const val TOP_SPACE_STEP = 8

/**
 * ⚙ settings.exe (Start › Settings…): a list of rows, each with its value on the right.
 * Up/down moves, OK (or the row's number) changes it or opens its sub-pane, Back steps out.
 * Also opened straight into the app list to pick a Home tile (Home: `#` or long-press).
 */
class SettingsPanel(
    private val state: LauncherState,
    private val context: Context,
    private val scope: CoroutineScope,
    private val onClose: () -> Unit,
) {
    enum class Mode { Menu, Walls, Pets, Tiles, TileApps, RoleApps, Weather, City, Photos, RemoveFav, Permissions, Pages }

    /** Photos pane rows. */
    enum class PhotoRow { Add, Folder, Theme, Remove, Unhide }

    /** Weather source pane rows. */
    enum class Source { Off, City, Here }

    enum class Row {
        Theme, Wallpaper, Pages, Stickers, Pet, HomeTiles, LockScreen, WeatherCity, Units, StepGoal,
        TopSpace,
        NotesFolder, Photos, RadioApp, MagnifierApp, Permissions, KeyTester, HomeApp, Credits, Updates,
    }

    enum class Perm { Steps, Location, Brightness, Silent, LockScreen, Inbox }

    private val s get() = state.settings

    var mode by mutableStateOf(Mode.Menu)
        private set
    var row by mutableIntStateOf(0)
        private set
    var petFocus by mutableIntStateOf(0)
        private set
    /** Wallpaper picker: 0 = none (dotted paper), 1 = My picture…, then [walls] (i - 2). */
    var wallFocus by mutableIntStateOf(0)
        private set
    /** The current theme's wallpapers: its default first, then the rest of the pack. */
    var walls by mutableStateOf(emptyList<String>())
        private set
    /** Home tiles pane: which slot (0..8). */
    var tileSlot by mutableIntStateOf(0)
        private set
    /** App list for a tile: 0 = "default", then [apps] in order. */
    var appFocus by mutableIntStateOf(0)
        private set
    var permFocus by mutableIntStateOf(0)
        private set
    var sourceFocus by mutableIntStateOf(0)
        private set
    var photoRow by mutableIntStateOf(0)
        private set
    var favFocus by mutableIntStateOf(0)
        private set
    /** Pages pane: focused row in [HIDEABLE_PAGES]. */
    var pageFocus by mutableIntStateOf(0)
        private set

    fun pageLabel(p: Page) = when (p) {
        Page.Dial -> "☎ Dial"
        Page.Widgets -> "☁ Widgets"
        Page.Tools -> "$GEAR Tools"
        Page.Photos -> "✿ Photos"
        else -> p.name
    }

    fun isPageShown(p: Page) = p !in s.hiddenPages

    fun togglePage(i: Int) {
        val p = HIDEABLE_PAGES.getOrNull(i) ?: return
        pageFocus = i
        state.setPageHidden(p, hide = isPageShown(p))
    }

    fun photoLabel(r: PhotoRow) = when (r) {
        PhotoRow.Add -> "Add favourites…"
        PhotoRow.Folder -> "Photo folder…"
        PhotoRow.Theme -> "Theme pictures"
        PhotoRow.Remove -> "Remove photos…"
        PhotoRow.Unhide -> "Bring back hidden"
    }

    fun photoValue(r: PhotoRow) = when (r) {
        PhotoRow.Add -> "${state.photos.favourites.size}"
        PhotoRow.Folder -> s.photosName.ifEmpty { "none" }
        PhotoRow.Theme -> if (s.themePhotos) "on" else "off"
        PhotoRow.Remove -> ""
        PhotoRow.Unhide -> "${state.photos.hiddenCount}"
    }

    fun activatePhoto(r: PhotoRow) {
        photoRow = r.ordinal
        when (r) {
            PhotoRow.Add -> state.pickFavourites()
            // Picking again while one is set clears it (the folder's photos leave the frames).
            PhotoRow.Folder -> if (state.photos.hasFolder) state.photos.setFolder(null) else state.pickPhotoFolder()
            PhotoRow.Theme -> s.themePhotos = !s.themePhotos
            PhotoRow.Remove -> { favFocus = 0; mode = Mode.RemoveFav }
            PhotoRow.Unhide -> state.photos.unhideAll()
        }
    }

    fun removeFav(i: Int) {
        val favs = state.photos.feed
        favs.getOrNull(i)?.let { state.photos.removePhoto(it) }
        favFocus = favFocus.coerceAtMost(maxOf(0, favs.size - 2))
    }
    var city by mutableStateOf(TextFieldValue(""))
    /** "looking up…", "not found" or null. */
    var cityStatus by mutableStateOf<String?>(null)
        private set
    /** Bumped when the launcher comes back to the front, so permission states are re-read. */
    var tick by mutableIntStateOf(0)
        private set

    /** Opened from Home for one tile: Back closes the window instead of returning to the menu. */
    private var directTile = false

    val pets: List<String> = runCatching { context.assets.list("pets")?.toList() }.getOrNull().orEmpty()
        .filter { it.endsWith("-idle.gif") }.map { it.removeSuffix("-idle.gif") }.sorted()
    val apps: List<AppEntry> get() = state.apps
    /** Every photo shown in the frames (Settings › Photos › Remove photos…). */
    val removable get() = state.photos.feed

    // ---- values shown on the right ---------------------------------------------------------------

    fun value(r: Row): String = when (r) {
        Row.Theme -> state.theme.name
        Row.Wallpaper -> if (s.wallpaper) wallName(state.wallpaperPath) else "off"
        Row.Pages -> "${state.visiblePages().size} / ${Page.entries.size}"
        Row.Stickers -> if (s.decorations) "on" else "off"
        Row.Pet -> s.pet
        Row.HomeTiles -> "${(0 until 9).count { s.tileApp(it) != null }} changed"
        Row.WeatherCity -> when {
            s.weatherHere -> "my location"
            else -> s.weatherCity.ifEmpty { "off" }
        }
        Row.LockScreen -> when {
            !s.lockScreen -> "off"
            granted(Perm.LockScreen) -> "on"
            else -> "needs permission"
        }
        Row.Units -> if (s.fahrenheit) "°F" else "°C"
        Row.StepGoal -> "${s.stepGoal}"
        Row.TopSpace -> if (s.topSpace < 0) "auto" else "${s.topSpace}"
        Row.NotesFolder -> s.notesName.ifEmpty { "none" }
        Row.Photos -> "${state.photos.favourites.size}"
        Row.RadioApp -> state.roleEntry(AppRole.Radio)?.label ?: "not set"
        Row.MagnifierApp -> state.roleEntry(AppRole.Magnifier)?.label ?: "not set"
        Row.Permissions -> "${Perm.entries.count { granted(it) }} / ${Perm.entries.size}"
        Row.Updates -> if (s.updateCheck) "on" else "off"
        Row.KeyTester, Row.HomeApp, Row.Credits -> ""
    }

    fun label(r: Row): String = when (r) {
        Row.Theme -> "Theme"
        Row.Wallpaper -> "Wallpaper…"
        Row.Pages -> "Pages…"
        Row.Stickers -> "Stickers"
        Row.Pet -> "Pet…"
        Row.HomeTiles -> "Home tiles…"
        Row.LockScreen -> "Lock screen"
        Row.WeatherCity -> "Weather…"
        Row.Units -> "Units"
        Row.StepGoal -> "Step goal"
        Row.TopSpace -> "Top space"
        Row.NotesFolder -> "Notes folder…"
        Row.Photos -> "Photos…"
        Row.RadioApp -> "${AppRole.Radio.label}…"
        Row.MagnifierApp -> "${AppRole.Magnifier.label}…"
        Row.Permissions -> "Permissions…"
        Row.KeyTester -> "Key tester"
        Row.HomeApp -> "Home app…"
        Row.Credits -> "Credits"
        Row.Updates -> "Updates"
    }

    /** What a Home slot shows now: the picked app's label, or the default tile's. */
    fun tileLabel(slot: Int): String = state.tileApp(slot)?.label ?: DefaultHomeTiles[slot].label

    fun isTileChanged(slot: Int) = s.tileApp(slot) != null

    fun permLabel(p: Perm) = when (p) {
        Perm.Steps -> "Step counter"
        Perm.Location -> "Location"
        Perm.Brightness -> "Brightness"
        Perm.Silent -> "Silent mode"
        Perm.LockScreen -> "Lock screen"
        Perm.Inbox -> "Lock inbox"
    }

    fun granted(p: Perm): Boolean {
        tick.hashCode() // a state read: re-read after returning from the system pages
        return when (p) {
            Perm.Steps -> state.steps.permitted
            Perm.Location -> state.weather.locationAllowed
            Perm.Brightness -> context.canWriteSettings()
            Perm.Silent -> context.hasDndAccess()
            Perm.LockScreen -> context.canDrawOverlays()
            Perm.Inbox -> LockInbox.allowed(context)
        }
    }

    fun refresh() { tick++ }

    // ---- actions -----------------------------------------------------------------------------------

    fun activate(r: Row) {
        row = r.ordinal
        when (r) {
            Row.Theme -> state.toggleTheme()
            Row.Wallpaper -> {
                val t = state.theme
                val pack = runCatching { context.assets.list(t.wallpaperDir)?.toList() }.getOrNull().orEmpty()
                    .filter { it.endsWith(".jpg") || it.endsWith(".png") }.sorted().map { "${t.wallpaperDir}/$it" }
                walls = listOf(t.wallpaper) + pack
                wallFocus = when {
                    !s.wallpaper -> 0
                    UserArt.isUser(state.wallpaperPath) -> MY_WALL
                    else -> walls.indexOf(state.wallpaperPath).let { if (it < 0) 0 else it + 2 }
                }
                mode = Mode.Walls
            }
            Row.Pages -> { pageFocus = 0; mode = Mode.Pages }
            Row.Stickers -> s.decorations = !s.decorations
            Row.Pet -> { petFocus = pets.indexOf(s.pet).coerceAtLeast(0); mode = Mode.Pets }
            Row.HomeTiles -> { tileSlot = 0; mode = Mode.Tiles }
            Row.LockScreen -> {
                s.lockScreen = !s.lockScreen
                // It can't start without "Display over other apps": go straight to that page.
                if (s.lockScreen && !granted(Perm.LockScreen)) {
                    Toast.makeText(context, "Allow \"Display over other apps\" for the lock screen", Toast.LENGTH_LONG).show()
                    openPerm(Perm.LockScreen)
                }
            }
            Row.WeatherCity -> {
                sourceFocus = when {
                    s.weatherHere -> Source.Here.ordinal
                    s.weatherCity.isNotEmpty() -> Source.City.ordinal
                    else -> Source.Off.ordinal
                }
                mode = Mode.Weather
            }
            Row.Units -> s.fahrenheit = !s.fahrenheit
            Row.StepGoal, Row.TopSpace -> adjust(r, +1)
            Row.NotesFolder -> state.pickNotesFolder()
            Row.Photos -> { photoRow = 0; mode = Mode.Photos }
            Row.RadioApp -> openRole(AppRole.Radio)
            Row.MagnifierApp -> openRole(AppRole.Magnifier)
            Row.Permissions -> { permFocus = 0; mode = Mode.Permissions }
            Row.KeyTester -> { onClose(); state.openKeyTester() }
            Row.HomeApp -> { onClose(); app.kawaii95.launcher.home.openHomeSettings(context) }
            Row.Credits -> { onClose(); state.openCredits() }
            Row.Updates -> {
                s.updateCheck = !s.updateCheck
                state.checkForUpdate(force = s.updateCheck)
            }
        }
    }

    /** Rows with a number that ◀ ▶ change. */
    fun adjustable(r: Row) = r == Row.StepGoal || r == Row.TopSpace

    fun adjust(r: Row, dir: Int) {
        row = r.ordinal
        when (r) {
            Row.StepGoal -> stepGoal(dir)
            Row.TopSpace -> topSpace(dir)
            else -> {}
        }
    }

    /** auto, then 0 … [TOP_SPACE_MAX] in steps of [TOP_SPACE_STEP], wrapping around. */
    private fun topSpace(dir: Int) {
        val steps = listOf(-1) + (0..TOP_SPACE_MAX step TOP_SPACE_STEP)
        val at = steps.indexOf(s.topSpace).coerceAtLeast(0)
        s.topSpace = steps[(at + dir + steps.size) % steps.size]
    }

    /** 3000 … 15000 in steps of 1000, wrapping around. */
    fun stepGoal(dir: Int) {
        val next = s.stepGoal + dir * 1000
        s.stepGoal = when {
            next > 15000 -> 3000
            next < 3000 -> 15000
            else -> next
        }
    }

    /** "default", "my picture", or the file name without its extension. */
    fun wallName(path: String) = when {
        path == state.theme.wallpaper -> "default"
        UserArt.isUser(path) -> "my picture"
        else -> path.substringAfterLast('/').substringBeforeLast('.')
    }

    /** The current theme's own picture, if it has one (shown on the "My picture…" tile). */
    val myWall: String? get() = state.settings.wallpaperOf(state.theme).takeIf { UserArt.isUser(it) }

    /** Small picture for the picker: the pack's thumbnail, else the image itself. */
    fun wallThumb(path: String): String {
        if (UserArt.isUser(path)) return path
        val dir = path.substringBeforeLast('/')
        val thumb = "$dir/thumb/${path.substringAfterLast('/')}"
        val has = runCatching { context.assets.list("$dir/thumb")?.contains(path.substringAfterLast('/')) }.getOrNull() == true
        return if (has) thumb else path
    }

    /** [i] 0 = no wallpaper, 1 = My picture… (the photo picker), else walls[i - 2]. */
    fun pickWall(i: Int) {
        wallFocus = i
        if (i == MY_WALL) state.pickWallpaper()
        else state.setWallpaper(if (i == 0) null else walls.getOrNull(i - 2) ?: return)
        mode = Mode.Menu
    }

    fun pickPet(i: Int) {
        pets.getOrNull(i)?.let { s.pet = it }
        mode = Mode.Menu
    }

    /** Opens the app list for one Home slot. [direct] = from Home, so Back closes the window. */
    fun openTile(slot: Int, direct: Boolean = false) {
        tileSlot = slot
        directTile = direct
        val now = s.tileApp(slot)
        appFocus = if (now == null) 0 else apps.indexOfFirst { it.component == now }.let { if (it < 0) 0 else it + 1 }
        mode = Mode.TileApps
    }

    /** [i] 0 = back to the default tile, else apps[i - 1]. */
    fun pickTileApp(i: Int) {
        s.setTileApp(tileSlot, if (i == 0) null else apps.getOrNull(i - 1)?.component)
        leaveTileApps()
    }

    /** The button whose app is being picked. */
    var role by mutableStateOf(AppRole.Radio)
        private set

    /** Opens the app list for [role]. [direct] = from the button itself, so Back closes the window. */
    fun openRole(role: AppRole, direct: Boolean = false) {
        this.role = role
        directTile = direct
        val now = state.roleEntry(role)
        appFocus = if (now == null) 0 else apps.indexOfFirst { it.component == now.component }.let { if (it < 0) 0 else it + 1 }
        mode = Mode.RoleApps
    }

    /** [i] 0 = back to the default, else apps[i - 1]. */
    fun pickRoleApp(i: Int) {
        s.setRoleApp(role, if (i == 0) "" else apps.getOrNull(i - 1)?.component?.packageName ?: return)
        leaveRoleApps()
    }

    private fun leaveRoleApps() {
        if (directTile) return onClose()
        mode = Mode.Menu
        row = (if (role == AppRole.Radio) Row.RadioApp else Row.MagnifierApp).ordinal
    }

    private fun leaveTileApps() {
        if (directTile) onClose() else mode = Mode.Tiles
    }

    fun sourceLabel(src: Source) = when (src) {
        Source.Off -> "Off (no internet at all)"
        Source.City -> "Type a city…"
        Source.Here -> "My location"
    }

    fun isSource(src: Source) = when (src) {
        Source.Off -> !state.weather.enabled
        Source.City -> !s.weatherHere && s.weatherCity.isNotEmpty()
        Source.Here -> s.weatherHere
    }

    fun pickSource(src: Source) {
        sourceFocus = src.ordinal
        when (src) {
            Source.Off -> { scope.launch { state.weather.setCity("") }; mode = Mode.Menu }
            Source.City -> {
                city = TextFieldValue(s.weatherCity, TextRange(0, s.weatherCity.length))
                cityStatus = null
                mode = Mode.City
            }
            Source.Here -> {
                if (!state.weather.locationAllowed) {
                    (context as? Activity)?.let {
                        ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
                    }
                }
                scope.launch { state.weather.useLocation() }
                mode = Mode.Menu
            }
        }
    }

    fun saveCity() {
        val name = city.text.trim()
        if (name.isEmpty()) {
            scope.launch { state.weather.setCity("") }
            mode = Mode.Menu
            return
        }
        cityStatus = "looking up…"
        scope.launch {
            val found = state.weather.setCity(name)
            if (found == null) {
                cityStatus = "not found (or offline)"
            } else {
                cityStatus = null
                if (mode == Mode.City) mode = Mode.Menu
            }
        }
    }

    fun openPerm(p: Perm) {
        permFocus = p.ordinal
        val pkg = Uri.parse("package:${context.packageName}")
        val intent = when (p) {
            Perm.Steps -> {
                if (!granted(p)) {
                    val activity = context as? Activity
                    // Asks once; after "don't ask again" Android stays silent, so open the app's page instead.
                    if (activity != null && !denyForever(activity)) {
                        ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), REQ_STEPS)
                        askedSteps = true
                        return
                    }
                }
                Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
            }
            Perm.Location -> {
                if (!granted(p)) {
                    (context as? Activity)?.let {
                        ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
                    }
                    return
                }
                Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
            }
            Perm.Brightness -> Intent(SystemSettings.ACTION_MANAGE_WRITE_SETTINGS, pkg)
            Perm.Silent -> Intent(SystemSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            Perm.LockScreen -> Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)
            Perm.Inbox -> Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                SystemSettings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, LockInbox::class.java).flattenToString(),
            )
        }
        // Some phones lack the per-app notification access page: fall back to the full list.
        val fallback = if (p == Perm.Inbox) Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS) else null
        for (i in listOfNotNull(intent, fallback)) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            }
        }
        Toast.makeText(context, "Can't open that settings page", Toast.LENGTH_SHORT).show()
    }

    private var askedSteps = false
    private fun denyForever(a: Activity) =
        askedSteps && !ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.ACTIVITY_RECOGNITION)

    fun cancel() {
        when (mode) {
            Mode.Menu -> onClose()
            Mode.TileApps -> leaveTileApps()
            Mode.RoleApps -> leaveRoleApps()
            Mode.City -> mode = Mode.Weather
            Mode.Tiles -> { mode = Mode.Menu; row = Row.HomeTiles.ordinal }
            Mode.RemoveFav -> mode = Mode.Photos
            else -> mode = Mode.Menu
        }
    }

    // ---- keys --------------------------------------------------------------------------------------

    fun onKey(e: KeyEvent, down: Boolean, up: Boolean): Boolean {
        val code = e.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return false
        val ok = code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        val back = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DEL
        val release = up && !e.isCanceled
        if (mode == Mode.City) {
            // Typing goes to the keyboard app and the text field.
            if (code == KeyEvent.KEYCODE_BACK) { if (release) cancel(); return true }
            if (ok) { if (release) saveCity(); return true }
            return false
        }
        if (back || code == KeyEvent.KEYCODE_STAR) { if (release) cancel(); return true }
        when (mode) {
            Mode.Menu -> {
                val rows = Row.entries
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) row = (row - 1 + rows.size) % rows.size
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) row = (row + 1) % rows.size
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down && adjustable(rows[row])) adjust(rows[row], -1)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && adjustable(rows[row])) adjust(rows[row], +1)
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                        val i = code - KeyEvent.KEYCODE_1
                        if (release && i < rows.size) activate(rows[i])
                    }
                    else -> if (ok && release) activate(rows[row])
                }
            }
            Mode.Walls -> {
                val n = walls.size + 2
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down && wallFocus > 0) wallFocus--
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && wallFocus < n - 1) wallFocus++
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) wallFocus = (wallFocus - WALL_COLUMNS).coerceAtLeast(0)
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) wallFocus = (wallFocus + WALL_COLUMNS).coerceAtMost(n - 1)
                    else -> if (ok && release) pickWall(wallFocus)
                }
            }
            Mode.Pets -> {
                val n = pets.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down && petFocus > 0) petFocus--
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && petFocus < n - 1) petFocus++
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) petFocus = (petFocus - PET_COLUMNS).coerceAtLeast(0)
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) petFocus = (petFocus + PET_COLUMNS).coerceAtMost(n - 1)
                    else -> if (ok && release) pickPet(petFocus)
                }
            }
            Mode.Tiles -> when (code) {
                KeyEvent.KEYCODE_DPAD_UP -> if (down) tileSlot = (tileSlot - 1 + 9) % 9
                KeyEvent.KEYCODE_DPAD_DOWN -> if (down) tileSlot = (tileSlot + 1) % 9
                in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> if (release) openTile(code - KeyEvent.KEYCODE_1)
                else -> if (ok && release) openTile(tileSlot)
            }
            Mode.TileApps, Mode.RoleApps -> {
                val n = apps.size + 1
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) appFocus = (appFocus - 1 + n) % n
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) appFocus = (appFocus + 1) % n
                    // Left/right jump a screenful.
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down) appFocus = (appFocus - APP_JUMP).coerceAtLeast(0)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) appFocus = (appFocus + APP_JUMP).coerceAtMost(n - 1)
                    else -> if (ok && release) { if (mode == Mode.RoleApps) pickRoleApp(appFocus) else pickTileApp(appFocus) }
                }
            }
            Mode.Weather -> {
                val n = Source.entries.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) sourceFocus = (sourceFocus - 1 + n) % n
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) sourceFocus = (sourceFocus + 1) % n
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_3 -> if (release) pickSource(Source.entries[code - KeyEvent.KEYCODE_1])
                    else -> if (ok && release) pickSource(Source.entries[sourceFocus])
                }
            }
            Mode.Photos -> {
                val n = PhotoRow.entries.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) photoRow = (photoRow - 1 + n) % n
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) photoRow = (photoRow + 1) % n
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_5 -> if (release) activatePhoto(PhotoRow.entries[code - KeyEvent.KEYCODE_1])
                    else -> if (ok && release) activatePhoto(PhotoRow.entries[photoRow])
                }
            }
            Mode.RemoveFav -> {
                val n = state.photos.feed.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down && favFocus > 0) favFocus--
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && favFocus < n - 1) favFocus++
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) favFocus = (favFocus - PHOTO_COLUMNS).coerceAtLeast(0)
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) favFocus = (favFocus + PHOTO_COLUMNS).coerceAtMost(maxOf(0, n - 1))
                    else -> if (ok && release) removeFav(favFocus)
                }
            }
            Mode.Permissions -> {
                val n = Perm.entries.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) permFocus = (permFocus - 1 + n) % n
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) permFocus = (permFocus + 1) % n
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                        val i = code - KeyEvent.KEYCODE_1
                        if (release && i < n) openPerm(Perm.entries[i])
                    }
                    else -> if (ok && release) openPerm(Perm.entries[permFocus])
                }
            }
            Mode.Pages -> {
                val n = HIDEABLE_PAGES.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) pageFocus = (pageFocus - 1 + n) % n
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) pageFocus = (pageFocus + 1) % n
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                        val i = code - KeyEvent.KEYCODE_1
                        if (release && i < n) togglePage(i)
                    }
                    else -> if (ok && release) togglePage(pageFocus)
                }
            }
            Mode.City -> Unit
        }
        return true
    }

    companion object {
        const val APP_JUMP = 8
        /** Wallpaper grid: the "My picture…" tile, right after "none". */
        const val MY_WALL = 1
    }
}
