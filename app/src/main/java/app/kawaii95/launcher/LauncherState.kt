package app.kawaii95.launcher

import app.kawaii95.launcher.util.Keypad
import app.kawaii95.launcher.util.GEAR
import androidx.core.content.ContextCompat
import androidx.core.app.ActivityCompat
import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.view.KeyEvent
import android.widget.Toast
import android.net.Uri
import app.kawaii95.launcher.art.UserArt
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kawaii95.launcher.dial.DIAL_PAGES
import app.kawaii95.launcher.dial.DialMenu
import app.kawaii95.launcher.dial.HoldDial
import app.kawaii95.launcher.dial.PickedNumber
import app.kawaii95.launcher.dial.SpeedDialEntry
import app.kawaii95.launcher.dial.SpeedDialStore
import app.kawaii95.launcher.dial.firstSlotOf
import app.kawaii95.launcher.home.DefaultHomeTiles
import app.kawaii95.launcher.home.TileSpec
import app.kawaii95.launcher.home.TileTarget
import app.kawaii95.launcher.home.launchTile
import app.kawaii95.launcher.home.openHomeSettings
import app.kawaii95.launcher.programs.AppCatalog
import app.kawaii95.launcher.programs.AppEditor
import app.kawaii95.launcher.programs.AppEntry
import app.kawaii95.launcher.programs.AppRole
import app.kawaii95.launcher.photos.FrameMenu
import app.kawaii95.launcher.photos.PhotoStore
import app.kawaii95.launcher.photos.Slot
import app.kawaii95.launcher.settings.Settings
import app.kawaii95.launcher.settings.SettingsPanel
import app.kawaii95.launcher.theme.K95Themes
import app.kawaii95.launcher.widgets.Control
import app.kawaii95.launcher.widgets.ControlPanel
import app.kawaii95.launcher.widgets.NotesRepo
import app.kawaii95.launcher.widgets.StepCounter
import app.kawaii95.launcher.widgets.WeatherRepo
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, KeyTester }

/**
 * Launcher pages, left to right (SPEC › Navigation); the taskbar dots, back/next buttons and slide direction follow this order.
 * [label] is the status strip's page label; [showTime] is off where a clock window shows it.
 */
enum class Page(val label: String, val showTime: Boolean) {
    Home("♥ kawaii95", showTime = false),
    Dial("☎ dial", showTime = true),
    Widgets("☁ widgets", showTime = true),
    Tools("$GEAR tools", showTime = true),
    Photos("✿ photos", showTime = true),
    Programs("⌂ programs", showTime = true),
}

const val APPS_PER_PAGE = 9
const val REQ_STEPS = 95
const val REQ_LOCATION = 96
private const val CREDITS_STEP = 90f

/** Widgets page focus stops: weather on top, steps and radio below it. */
const val W_WEATHER = 0
const val W_STEPS = 1
const val W_RADIO = 2
/** The photo frame on Widgets, when one was moved there. */
const val W_PHOTO = 3

/** Tools page focus stops: notes on top (0), then the 2×2 control panel (1..4 = [Control] + 1). */
const val T_NOTES = 0
/** The photo frame on Tools, when one was moved there. */
const val T_PHOTO = 5

/** Photos page focus stops. */
const val P_ADD = 0
const val P_WIDE = 1
const val P_SQ1 = 2
const val P_SQ2 = 3

/** Taskbar buttons, when D-pad down from a page's bottom row moves the focus there. */
const val TB_START = 0
const val TB_BACK = 1
const val TB_NEXT = 2

/** Start menu rows, top to bottom. */
/** Update only appears while a newer release is known (see [LauncherState.startItems]). */
enum class StartItem { Settings, Theme, Credits, HomeApp, Update }

/**
 * All launcher UI state, plus the keypad handling (see SPEC › Keymap).
 * Kept in one place so the D-pad / number-key rules are easy to read.
 */
class LauncherState(private val context: Context, private val scope: CoroutineScope) {
    val settings = Settings(context)
    // Widget services start the first time something needs them (not at launch: the camera
    // service lookup for the flashlight alone costs tens of ms on this phone).
    private val weatherLazy = lazy { WeatherRepo(context, settings) }
    private val stepsLazy = lazy { StepCounter(context) }
    private val notesLazy = lazy { NotesRepo(context, settings) }
    private val controlsLazy = lazy { ControlPanel(context) }
    val weather by weatherLazy
    val steps by stepsLazy
    val notes by notesLazy
    val controls by controlsLazy
    val photos by lazy { PhotoStore(context, settings) }
    val updates = app.kawaii95.launcher.update.UpdateChecker(context, settings)

    /** The Start menu rows now: Update is only there while a newer release is out. */
    val startItems: List<StartItem> get() = StartItem.entries.filter { it != StartItem.Update || updates.available != null }

    /** Android's photo picker for favourites, and the folder picker for photos (set by MainActivity). */
    var pickFavourites: () -> Unit = {}
    var pickPhotoFolder: () -> Unit = {}
    /** One picture from the photo picker, for your own icon or wallpaper (set by MainActivity). */
    var pickImage: (onPicked: (Uri) -> Unit) -> Unit = {}

    /** Opens the system folder picker for notes.exe (set by MainActivity). */
    var pickNotesFolder: () -> Unit = {}

    // ---- speed dial (set by MainActivity: they need the activity's result launchers) ----
    var callNumber: (String) -> Unit = {}
    var openDialer: (String) -> Unit = {}
    var pickContact: (slot: Int) -> Unit = {}
    var haptic: () -> Unit = {}

    val speedDial by lazy { SpeedDialStore(context) }
    /** Dial page: which grid page (0..10) and the focused slot on it (0..8). */
    var dialPage by mutableIntStateOf(0)
        private set
    var dialFocus by mutableIntStateOf(0)
        private set
    /** Menu over the Dial page (assigned slot, or "which number?"). */
    var dialMenu by mutableStateOf<DialMenu?>(null)
        private set
    /** Hold a digit on any page to call a slot. */
    val holdDial = HoldDial(
        scope,
        onHold = { pressed = -1; haptic() },
        onCall = ::callSlot,
        onPlus = { openDialer("+") },
    )

    val theme get() = K95Themes.byId(settings.themeId)
    var screen by mutableStateOf(Screen.Home)
    var page by mutableStateOf(Page.Home)
        private set
    var tiles by mutableStateOf(DefaultHomeTiles)
        private set

    /** Focused Home tile, 0..8. */
    var focus by mutableIntStateOf(0)
        private set
    /** Tile drawn pressed (key held), or -1. */
    var pressed by mutableIntStateOf(-1)
        private set

    val catalog = AppCatalog(context)
    /** All launchable apps, A–Z (kept fresh by [AppCatalog.watch], see MainActivity). */
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    /** Programs page: which page of 9 apps, and the focused slot on it (0..8). */
    var appPage by mutableIntStateOf(0)
        private set
    var appFocus by mutableIntStateOf(0)
        private set
    val appPageCount get() = maxOf(1, (apps.size + APPS_PER_PAGE - 1) / APPS_PER_PAGE)
    val appsOnPage get() = appsOn(appPage)
    fun appsOn(page: Int) = apps.drop(page * APPS_PER_PAGE).take(APPS_PER_PAGE)

    var startOpen by mutableStateOf(false)
        private set

    /** Focused taskbar button ([TB_START], [TB_BACK], [TB_NEXT]), or -1 while the page has the focus. */
    var taskbarFocus by mutableIntStateOf(-1)
        private set
    /** The page shows its focused item (never on touch-only phones). */
    val pageFocused get() = taskbarFocus < 0 && Keypad.present
    var startFocus by mutableIntStateOf(0)
        private set

    /** Widgets page: focused window ([W_WEATHER], [W_STEPS], [W_RADIO]). */
    var widgetFocus by mutableIntStateOf(W_WEATHER)
        private set
    /** Tools page: [T_NOTES] or a control-panel button 1..4. */
    var toolFocus by mutableIntStateOf(T_NOTES)
        private set
    /** Photos page: [P_ADD], [P_WIDE], [P_SQ1], [P_SQ2]. */
    var photoFocus by mutableIntStateOf(P_WIDE)
        private set
    /** `#` on a photo frame. */
    var frameMenu by mutableStateOf<FrameMenu?>(null)
        private set

    val wallpaperOn get() = settings.wallpaper
    /** The current theme's chosen wallpaper. */
    val wallpaperPath: String
        get() = settings.wallpaperOf(theme)

    /**
     * Sets the current theme's wallpaper; null = none. Replacing your own picture (with another one,
     * a theme wallpaper or none) deletes its file; with none, that theme goes back to its default.
     */
    fun setWallpaper(path: String?) {
        val girly = theme == K95Themes.Girly
        val old = if (girly) settings.wallpaperGirly else settings.wallpaperCamp
        val next = path ?: old.takeUnless { UserArt.isUser(it) }.orEmpty()
        settings.wallpaper = path != null
        if (girly) settings.wallpaperGirly = next else settings.wallpaperCamp = next
        val otherUses = (if (girly) settings.wallpaperCamp else settings.wallpaperGirly) == old
        if (old != next && !otherUses) UserArt.delete(context, old)
    }

    /** Settings › Wallpaper › My picture…: the photo picker, then the picture becomes the wallpaper. */
    fun pickWallpaper() = pickImage { uri ->
        scope.launch {
            val path = UserArt.importWallpaper(context, uri)
            if (path == null) Toast.makeText(context, "Can't read that picture", Toast.LENGTH_SHORT).show()
            else setWallpaper(path)
        }
    }
    val decorationsOn get() = settings.decorations
    val pet get() = settings.pet

    fun toggleTheme() {
        settings.themeId = if (theme == K95Themes.Camp) K95Themes.Girly.id else K95Themes.Camp.id
    }

    fun goHome() {
        screen = Screen.Home
        page = Page.Home
        appPage = 0
        appFocus = 0
        startOpen = false
        creditsOpen = false
        editor = null
        settingsPanel = null
        frameMenu = null
        dialMenu = null
        holdDial.reset()
        taskbarFocus = -1
        pressed = -1
    }

    /** The app a button opens: the picked one, else its default; null if not installed. */
    fun roleEntry(role: AppRole): AppEntry? {
        val pkg = settings.roleApp(role).ifEmpty { role.default }
        return apps.firstOrNull { it.component.packageName == pkg }
    }

    fun openRole(role: AppRole) = roleEntry(role)?.let { catalog.launch(it) } ?: openRolePicker(role)

    fun updateApps(list: List<AppEntry>) {
        apps = list
        // First run: preselect the radio and magnifier apps (once; never overrides a choice).
        if (list.isNotEmpty()) for (role in AppRole.entries) {
            if (settings.roleDetected(role)) continue
            settings.setRoleDetected(role)
            if (settings.roleApp(role).isEmpty()) {
                role.detect(list)?.let { settings.setRoleApp(role, it.component.packageName) }
            }
        }
        // After a rename the list re-sorts: keep focus on the app being edited.
        editor?.let { ed ->
            val i = list.indexOfFirst { it.component == ed.app.component }
            if (i >= 0) {
                ed.app = list[i]
                appPage = i / APPS_PER_PAGE
                appFocus = i % APPS_PER_PAGE
            } else {
                editor = null // its app was uninstalled
            }
        }
        forgetRemovedApps(list)
        appPage = appPage.coerceIn(0, appPageCount - 1)
        appFocus = appFocus.coerceIn(0, maxOf(0, appsOnPage.size - 1))
    }

    /**
     * Drops Home tiles and properties overrides of apps that are no longer installed. An app missing
     * from [list] is only forgotten once the package manager confirms its activity is gone, so an app
     * that is briefly unavailable (SD card, mid-update) or merely hidden keeps its settings.
     */
    private fun forgetRemovedApps(list: List<AppEntry>) {
        val listed = list.mapTo(HashSet()) { it.component }
        val pm = context.packageManager
        fun gone(c: ComponentName) = c !in listed && try {
            @Suppress("DEPRECATION") // = MATCH_DISABLED_COMPONENTS, which needs Android 7
            pm.getActivityInfo(c, PackageManager.GET_DISABLED_COMPONENTS)
            false
        } catch (_: PackageManager.NameNotFoundException) {
            true
        }
        for (slot in 0 until 9) {
            val c = settings.tileApp(slot) ?: continue
            if (gone(c)) settings.setTileApp(slot, null)
        }
        val overrides = catalog.overrides
        for (c in overrides.components()) {
            if (!gone(c)) continue
            val o = overrides.get(c)
            overrides.set(c, null)
            listOfNotNull(o?.camp, o?.girly).distinct().forEach { app.kawaii95.launcher.art.UserArt.delete(context, it) }
        }
    }

    /** Start › Settings…, or Home's tile picker. */
    var settingsPanel by mutableStateOf<SettingsPanel?>(null)
        private set

    private fun newPanel() = SettingsPanel(this, context, scope, onClose = { settingsPanel = null })

    fun openSettings() {
        startOpen = false
        pressed = -1
        settingsPanel = newPanel()
    }

    /** Home › `#` or long-press a tile: pick the app it opens. */
    fun openTilePicker(slot: Int) {
        focus = slot
        pressed = -1
        startOpen = false
        settingsPanel = newPanel().also { it.openTile(slot, direct = true) }
    }

    /** A button with no app to open: pick one right away. */
    fun openRolePicker(role: AppRole) {
        startOpen = false
        pressed = -1
        settingsPanel = newPanel().also { it.openRole(role, direct = true) }
    }

    /** After returning from the system settings: permission rows and widgets re-read their state. */
    fun onResumed() {
        if (stepsLazy.isInitialized()) steps.recheck()
        // A quick step reading each time home comes back keeps yesterday's last reading fresh,
        // so the count starts over at midnight (see StepCounter).
        if (stepsLazy.isInitialized() || StepCounter.inUse(context)) scope.launch { steps.sample() }
        if (controlsLazy.isInitialized()) controls.refresh()
        settingsPanel?.refresh()
        refreshDialNames()
        checkForUpdate()
    }

    /** Looks for a newer release (at most once a day, only while Settings › Updates is on). */
    fun checkForUpdate(force: Boolean = false) {
        scope.launch {
            if (updates.check(force)) {
                toast("Kawaii 95 ${updates.available?.version} is out: Start › Update")
                updates.markNotified()
            }
        }
    }

    /** After the location permission dialog: fetch the weather for here right away. */
    fun onLocationPermission() {
        settingsPanel?.refresh()
        scope.launch { weather.refresh(force = true) }
    }

    fun openKeyTester() {
        startOpen = false
        screen = Screen.KeyTester
    }

    fun openCredits() {
        startOpen = false
        creditsOpen = true
        creditsScroll.dispatchRawDelta(-creditsScroll.value.toFloat()) // start at the top
    }

    /** The app the user put on Home slot [slot], or null for the default tile (also if it was uninstalled). */
    fun tileApp(slot: Int): AppEntry? {
        val c = settings.tileApp(slot) ?: return null
        return apps.firstOrNull { it.component == c }
    }

    /** Programs › `#` or long-press: the properties window for one app. */
    var editor by mutableStateOf<AppEditor?>(null)
        private set

    fun editApp(slot: Int) {
        val app = appsOnPage.getOrNull(slot) ?: return
        appFocus = slot
        pressed = -1
        startOpen = false
        editor = AppEditor(app, context, catalog, theme = { theme }, onClose = { editor = null }, pickImage = pickImage, scope = scope)
    }

    /**
     * Programs page (always its first app page), keeping the focused row: the left slot when
     * arriving from Photos, the right one when wrapping round from Home ([fromRight]).
     */
    fun openPrograms(row: Int = 0, fromRight: Boolean = false) {
        page = Page.Programs
        pressed = -1
        appPage = 0
        appFocus = (row * 3 + if (fromRight) 2 else 0).coerceAtMost(maxOf(0, appsOnPage.size - 1))
    }

    /** Next app page; from the last one, round to Home. Focus lands on [row]'s left slot. */
    fun nextAppPage(row: Int = appFocus / 3) {
        if (appPage >= appPageCount - 1) {
            showPage(pageAfter(Page.Programs), fromRight = false, row = row)
            return
        }
        appPage++
        pressed = -1
        appFocus = (row * 3).coerceAtMost(maxOf(0, appsOnPage.size - 1))
    }

    /**
     * Previous app page; from the first one, back to the page before Programs (Photos, or the
     * nearest page left of it that is shown). Focus lands on [row]'s right slot.
     */
    fun prevAppPage(row: Int = appFocus / 3) {
        pressed = -1
        if (appPage == 0) {
            showPage(pageBefore(Page.Programs), fromRight = true, row = row)
            return
        }
        appPage--
        appFocus = row * 3 + 2 // earlier pages are always full
    }

    // ---- the page ring ---------------------------------------------------------------------------

    /**
     * The pages shown, left to right: [Page.entries] minus those hidden in Settings › Pages….
     * Every page-to-page move goes through this list (via [pageAfter] / [pageBefore]): D-pad
     * edges, swipes, taskbar arrows, Back and the taskbar dots.
     */
    fun visiblePages(): List<Page> {
        val hidden = settings.hiddenPages
        return Page.entries.filter { it !in hidden }
    }

    /** The shown page right of [p] in the ring (Programs → Home). Works for a hidden [p] too. */
    fun pageAfter(p: Page): Page = step(p, +1)

    /** The shown page left of [p] in the ring (Home → Programs). Works for a hidden [p] too. */
    fun pageBefore(p: Page): Page = step(p, -1)

    private fun step(p: Page, dir: Int): Page {
        val all = Page.entries
        val hidden = settings.hiddenPages
        var i = p.ordinal
        // Home and Programs can't be hidden, so this always stops.
        do { i = (i + dir + all.size) % all.size } while (all[i] in hidden)
        return all[i]
    }

    /** Settings › Pages…: show or hide [p]. Hiding the page you're on goes Home. */
    fun setPageHidden(p: Page, hide: Boolean) {
        val now = settings.hiddenPages
        settings.hiddenPages = if (hide) now + p else now - p
        if (page in settings.hiddenPages) {
            page = Page.Home
            focus = 0
            taskbarFocus = -1
            pressed = -1
        }
    }

    /**
     * Taskbar arrows: the neighbouring launcher page (not Programs' app pages). The pages form a
     * ring, so Home and Programs are next to each other: back on Home is Programs, next on
     * Programs is Home.
     */
    fun prevPage() {
        showPage(pageBefore(page), fromRight = true)
    }
    fun nextPage() {
        showPage(pageAfter(page), fromRight = false)
    }

    /** Goes to [p]; [fromRight] = arriving from the page on its right, [row] = 0 top … 2 bottom. */
    private fun showPage(p: Page, fromRight: Boolean, row: Int = 0) {
        startOpen = false
        when (p) {
            Page.Home -> { goHome(); focus = row * 3 + if (fromRight) 2 else 0 }
            Page.Dial -> openDial(fromRight, row)
            Page.Widgets -> openWidgets(fromRight, row)
            Page.Tools -> openTools(fromRight, row)
            Page.Photos -> openPhotos(fromRight, row)
            Page.Programs -> openPrograms(row, fromRight)
        }
    }

    private fun openPhotos(fromRight: Boolean, row: Int) {
        page = Page.Photos
        pressed = -1
        photoFocus = when {
            row == 0 -> P_WIDE
            fromRight -> P_SQ2
            else -> P_SQ1
        }
    }

    // ---- photo frames ----------------------------------------------------------------------------

    private fun stopOf(slot: Slot) = when (slot) {
        Slot.Wide -> P_WIDE
        Slot.Square1 -> P_SQ1
        Slot.Square2 -> P_SQ2
        Slot.WidgetsSpot -> W_PHOTO
        Slot.ToolsSpot -> T_PHOTO
    }

    /** Jumps to the page holding [slot] with that frame focused (after a move); never to a hidden page. */
    private fun showSlot(slot: Slot) {
        if (slot.page in settings.hiddenPages) return
        startOpen = false
        pressed = -1
        page = slot.page
        when (slot.page) {
            Page.Widgets -> widgetFocus = W_PHOTO
            Page.Tools -> toolFocus = T_PHOTO
            else -> photoFocus = stopOf(slot)
        }
    }

    /** `#` or long-press: the frame's menu, or a new frame on an empty slot. */
    fun frameAction(slot: Slot) {
        pressed = -1
        focusFrame(slot) // a long-press moves the focus too, so the next # or OK means this frame
        if (photos.hasFrame(slot)) {
            frameMenu = FrameMenu(slot, photos, onMoved = ::showSlot, onClose = { frameMenu = null })
        } else {
            photos.create(slot)
        }
    }

    private fun focusFrame(slot: Slot) {
        when (slot.page) {
            Page.Widgets -> widgetFocus = W_PHOTO
            Page.Tools -> toolFocus = T_PHOTO
            else -> photoFocus = stopOf(slot)
        }
    }

    /** OK or a tap on a frame: the wide frame and spots show the next photo; a square swaps into the wide one. */
    fun activateFrame(slot: Slot) {
        focusFrame(slot)
        when {
            !photos.hasFrame(slot) -> photos.create(slot)
            photos.feed.isEmpty() -> pickFavourites()
            slot == Slot.Square1 || slot == Slot.Square2 -> photos.swapWithWide(slot)
            else -> photos.next(slot)
        }
    }

    private fun openWidgets(fromRight: Boolean, row: Int) {
        page = Page.Widgets
        pressed = -1
        widgetFocus = when {
            row == 0 -> W_WEATHER
            fromRight -> W_RADIO
            else -> W_STEPS
        }
    }

    private fun openTools(fromRight: Boolean, row: Int) {
        page = Page.Tools
        pressed = -1
        toolFocus = when (row) {
            0 -> T_NOTES
            1 -> if (fromRight) 2 else 1
            else -> if (fromRight) 4 else 3
        }
    }

    /** Back key: one shown page toward Home (Photos, Tools, Widgets, Dial, Home). Programs is next to Home, so straight there. */
    private fun stepBack() {
        when (page) {
            Page.Home -> goHome()
            Page.Programs -> showPage(Page.Home, fromRight = false, row = appFocus / 3)
            else -> prevPage()
        }
    }

    /** A horizontal swipe: [forward] = finger moved right-to-left (towards the next page). */
    fun swipe(forward: Boolean) {
        when (page) {
            Page.Programs -> if (forward) nextAppPage() else prevAppPage()
            Page.Dial -> if (forward) nextDialPage() else prevDialPage()
            else -> if (forward) nextPage() else prevPage()
        }
    }

    // ---- speed dial ----------------------------------------------------------------------------

    /** Dial page, always its first grid page, keeping the focused row. */
    private fun openDial(fromRight: Boolean, row: Int) {
        page = Page.Dial
        pressed = -1
        dialPage = 0
        dialFocus = row * 3 + if (fromRight) 2 else 0
    }

    /** Next grid page; from the last one, on to the next shown page (Widgets). */
    fun nextDialPage(row: Int = dialFocus / 3) {
        pressed = -1
        if (dialPage >= DIAL_PAGES - 1) {
            showPage(pageAfter(Page.Dial), fromRight = false, row = row)
            return
        }
        dialPage++
        dialFocus = row * 3
    }

    /** Previous grid page; from the first one, back to Home. */
    fun prevDialPage(row: Int = dialFocus / 3) {
        pressed = -1
        if (dialPage == 0) {
            showPage(pageBefore(Page.Dial), fromRight = true, row = row)
            return
        }
        dialPage--
        dialFocus = row * 3 + 2
    }

    private fun slotAt(i: Int) = firstSlotOf(dialPage) + i

    /** OK or a tap: an empty slot opens the contact picker, an assigned one its menu. */
    fun activateDialSlot(i: Int) {
        dialFocus = i
        val slot = slotAt(i)
        val entry = speedDial[slot] ?: return pickContact(slot)
        dialMenu = DialMenu(
            title = "☎ slot %02d".format(slot),
            message = listOfNotNull(entry.name, listOfNotNull(entry.label, entry.number).joinToString("  ")).joinToString("\n"),
            rows = listOf("Call now", "Change contact…", "Clear slot"),
            onChoose = { choice ->
                when (choice) {
                    0 -> callSlot(slot)
                    1 -> pickContact(slot)
                    2 -> { speedDial.clear(slot); toast("Slot %02d cleared".format(slot)) }
                }
            },
            onClose = { dialMenu = null },
        )
    }

    /** `#` or a long-press: pick a contact for the slot straight away. */
    fun assignDialSlot(i: Int) {
        dialFocus = i
        pressed = -1
        pickContact(slotAt(i))
    }

    /** The contact picker's answer. */
    fun onContactPicked(slot: Int, picked: PickedNumber) {
        speedDial.set(SpeedDialEntry(slot, picked.name, picked.number, picked.lookupKey, picked.label))
        showDialSlot(slot)
    }

    /** The picker's fallback: a contact with several numbers. */
    fun chooseNumber(name: String, numbers: List<PickedNumber>, done: (PickedNumber?) -> Unit) {
        dialMenu = DialMenu(
            title = "☎ which number?",
            message = name,
            rows = numbers.map { listOfNotNull(it.label, it.number).joinToString("  ") },
            onChoose = { done(numbers[it]) },
            onClose = { dialMenu = null },
            onCancel = { done(null) },
        )
    }

    /**
     * Calls [slot] (from a hold or the menu); an empty slot shows it on the Dial page instead,
     * or, with the Dial page hidden, just says it's empty.
     */
    private fun callSlot(slot: Int) {
        val entry = speedDial[slot]
        if (entry == null && Page.Dial in settings.hiddenPages) {
            toast("Slot %02d is empty".format(slot))
            return
        }
        if (entry == null) {
            showDialSlot(slot)
            toast("Slot %02d is empty · %s adds a contact".format(slot, Keypad.hint("OK", "tap")))
            return
        }
        toast("Calling ${entry.name}…")
        callNumber(entry.number)
    }

    /** Jumps to the Dial page with [slot] focused. */
    private fun showDialSlot(slot: Int) {
        screen = Screen.Home
        startOpen = false
        pressed = -1
        page = Page.Dial
        dialPage = (slot - 1) / 9
        dialFocus = (slot - 1) % 9
    }

    /** Renamed contacts get their new name, but only if READ_CONTACTS was already granted. */
    private fun refreshDialNames() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        scope.launch {
            val names = withContext(Dispatchers.IO) { runCatching { speedDial.freshNames(context) }.getOrNull() }
            if (!names.isNullOrEmpty()) speedDial.applyNames(names)
        }
    }

    // ---- widgets -------------------------------------------------------------------------------

    fun activateWidget(stop: Int) {
        widgetFocus = stop
        when (stop) {
            W_WEATHER ->
                if (weather.enabled) scope.launch { weather.refresh(force = true) }
                else toast("Turn weather on in Settings › Weather")
            W_STEPS -> when {
                !steps.hasSensor -> toast("This phone has no step counter")
                !steps.permitted -> (context as? Activity)?.let {
                    ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), REQ_STEPS)
                }
                else -> toast("${steps.today()} steps today")
            }
            W_RADIO -> openRole(AppRole.Radio)
            W_PHOTO -> activateFrame(Slot.WidgetsSpot)
        }
    }

    fun activateTool(stop: Int) {
        toolFocus = stop
        if (stop == T_PHOTO) {
            activateFrame(Slot.ToolsSpot)
        } else if (stop == T_NOTES) {
            if (notes.hasFolder) notes.open() else pickNotesFolder()
        } else {
            val control = Control.entries[stop - 1]
            if (control == Control.Zoom) openRole(AppRole.Magnifier) else controls.activate(control)
        }
    }

    private fun toast(s: String) = Toast.makeText(context, s, Toast.LENGTH_SHORT).show()

    fun launchApp(slot: Int) {
        val app = appsOnPage.getOrNull(slot) ?: return
        appFocus = slot
        catalog.launch(app)
    }

    fun openStart() {
        startOpen = true
        startFocus = 0
    }

    fun closeStart() {
        startOpen = false
    }

    /** Start › Credits window, drawn over the current page. */
    var creditsOpen by mutableStateOf(false)
        private set
    val creditsScroll = ScrollState(0)

    fun closeCredits() {
        creditsOpen = false
    }

    fun activateTile(index: Int) {
        focus = index
        tileApp(index)?.let { catalog.launch(it); return }
        val spec: TileSpec = tiles.getOrNull(index) ?: return
        when (spec.target) {
            TileTarget.Programs -> openPrograms()
            is TileTarget.Intents -> launchTile(context, spec)
        }
    }

    fun activateStart(item: StartItem) {
        startFocus = item.ordinal
        when (item) {
            StartItem.Settings -> openSettings()
            StartItem.Theme -> toggleTheme()
            StartItem.Credits -> openCredits()
            StartItem.HomeApp -> {
                startOpen = false
                openHomeSettings(context)
            }
            StartItem.Update -> {
                startOpen = false
                updates.open()
            }
        }
    }

    /**
     * Returns true when the key was handled. Volume and unknown keys fall through to the system.
     * Tiles launch on key-UP so that holding a number can become speed dial later (M3).
     */
    fun onKey(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        val up = e.action == KeyEvent.ACTION_UP
        val first = down && e.repeatCount == 0
        val code = e.keyCode

        editor?.let { return it.onKey(e, down, up) }
        settingsPanel?.let { return it.onKey(e, down, up) }
        frameMenu?.let { return it.onKey(e, down, up) }
        dialMenu?.let { return it.onKey(e, down, up) }
        if (creditsOpen) return onCreditsKey(e, down, up)
        // Holding a digit calls a speed-dial slot; a quick tap goes on to the page as usual.
        if (!startOpen && holdDial.onKey(e)) return true
        // Back / clear: close the menu, otherwise step one page back toward Home. Never leave the launcher.
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DEL) {
            if (up && !e.isCanceled) {
                when {
                    startOpen -> closeStart()
                    taskbarFocus >= 0 -> taskbarFocus = -1
                    else -> stepBack()
                }
            }
            return true
        }
        if (code == KeyEvent.KEYCODE_STAR) {
            if (up) { if (startOpen) closeStart() else openStart() }
            return true
        }
        if (startOpen) return onStartKey(e, down, up)
        if (taskbarFocus >= 0 && onTaskbarKey(e, down, up)) return true
        return when (page) {
            Page.Home -> onHomeKey(e, down, up, first)
            Page.Dial -> onDialKey(e, down, up, first)
            Page.Widgets -> onWidgetsKey(e, down, up, first)
            Page.Tools -> onToolsKey(e, down, up, first)
            Page.Photos -> onPhotosKey(e, down, up, first)
            Page.Programs -> onProgramsKey(e, down, up, first)
        }
    }

    private fun onHomeKey(e: KeyEvent, down: Boolean, up: Boolean, first: Boolean): Boolean {
        val code = e.keyCode
        // 1-9 pick the matching tile.
        if (code in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
            val i = code - KeyEvent.KEYCODE_1
            if (first) { focus = i; pressed = i }
            if (up) {
                val was = pressed
                pressed = -1
                if (was == i && !e.isCanceled) activateTile(i)
            }
            return true
        }
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> { if (down && focus >= 3) focus -= 3; return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) { if (focus <= 5) focus += 3 else if (first) enterTaskbar() }; return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) { if (focus % 3 > 0) focus -= 1 else if (first) showPage(pageBefore(Page.Home), fromRight = true, row = focus / 3) }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) { if (focus % 3 < 2) focus += 1 else if (first) showPage(pageAfter(Page.Home), fromRight = false, row = focus / 3) }
                return true
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (first) pressed = focus
                if (up) {
                    val was = pressed
                    pressed = -1
                    if (was == focus && !e.isCanceled) activateTile(focus)
                }
                return true
            }
            KeyEvent.KEYCODE_POUND -> { if (up && !e.isCanceled) openTilePicker(focus); return true }
            KeyEvent.KEYCODE_0 -> return true // free for now
        }
        return false
    }

    /** OK on a widget page: pressed look on key-down, action on key-up. */
    private fun okKey(e: KeyEvent, first: Boolean, up: Boolean, stop: Int, activate: (Int) -> Unit) {
        if (first) pressed = stop
        if (up) {
            val was = pressed
            pressed = -1
            if (was == stop && !e.isCanceled) activate(stop)
        }
    }

    private fun isOk(code: Int) =
        code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER

    private fun onDialKey(e: KeyEvent, down: Boolean, up: Boolean, first: Boolean): Boolean {
        val code = e.keyCode
        if (code in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
            val i = code - KeyEvent.KEYCODE_1
            if (first) dialFocus = i
            okKey(e, first, up, i, ::activateDialSlot)
            return true
        }
        val col = dialFocus % 3
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> { if (down && dialFocus >= 3) dialFocus -= 3; return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) { if (dialFocus <= 5) dialFocus += 3 else if (first) enterTaskbar() }; return true }
            // Edges flip the grid page; past the first and last, on to the shown neighbours (Home, Widgets).
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) { if (col > 0) dialFocus -= 1 else if (first) prevDialPage() }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) { if (col < 2) dialFocus += 1 else if (first) nextDialPage() }
                return true
            }
            KeyEvent.KEYCODE_POUND -> { if (up && !e.isCanceled) assignDialSlot(dialFocus); return true }
            KeyEvent.KEYCODE_0 -> return true
        }
        if (isOk(code)) { okKey(e, first, up, dialFocus, ::activateDialSlot); return true }
        return false
    }

    private fun onWidgetsKey(e: KeyEvent, down: Boolean, up: Boolean, first: Boolean): Boolean {
        val code = e.keyCode
        val spot = photos.hasFrame(Slot.WidgetsSpot)
        if (widgetFocus == W_PHOTO && !spot) widgetFocus = W_WEATHER // the frame was moved away
        val f = widgetFocus
        val top = f == W_WEATHER || f == W_PHOTO
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (down) widgetFocus = if ((f == W_STEPS || f == W_RADIO) && spot) W_PHOTO else W_WEATHER
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down) when (f) {
                    W_WEATHER -> widgetFocus = if (spot) W_PHOTO else W_STEPS
                    W_PHOTO -> widgetFocus = W_STEPS
                    else -> if (first) enterTaskbar()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) { if (f == W_RADIO) widgetFocus = W_STEPS else if (first) showPage(pageBefore(Page.Widgets), fromRight = true, row = if (top) 0 else 1) }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) { if (f == W_STEPS) widgetFocus = W_RADIO else if (first) showPage(pageAfter(Page.Widgets), fromRight = false, row = if (top) 0 else 1) }
                return true
            }
            KeyEvent.KEYCODE_POUND -> { if (up && !e.isCanceled && f == W_PHOTO) frameAction(Slot.WidgetsSpot); return true }
            KeyEvent.KEYCODE_0 -> return true
        }
        if (isOk(code)) { okKey(e, first, up, f, ::activateWidget); return true }
        if (code in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) return true
        return false
    }

    private fun onToolsKey(e: KeyEvent, down: Boolean, up: Boolean, first: Boolean): Boolean {
        val code = e.keyCode
        val f = toolFocus
        // 1–4 press the control panel buttons directly.
        if (code in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_4) {
            val stop = code - KeyEvent.KEYCODE_1 + 1
            if (first) toolFocus = stop
            okKey(e, first, up, stop, ::activateTool)
            return true
        }
        val spot = photos.hasFrame(Slot.ToolsSpot)
        if (f == T_PHOTO && !spot) toolFocus = T_NOTES // the frame was moved away
        val g = toolFocus
        val top = g == T_NOTES || g == T_PHOTO
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (down) toolFocus = when (g) {
                    1, 2 -> if (spot) T_PHOTO else T_NOTES
                    3, 4 -> g - 2
                    else -> T_NOTES
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down) when (g) {
                    T_NOTES -> toolFocus = if (spot) T_PHOTO else 1
                    T_PHOTO -> toolFocus = 1
                    1, 2 -> toolFocus = g + 2
                    else -> if (first) enterTaskbar()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) {
                    if (g == 2 || g == 4) toolFocus = g - 1
                    else if (first) showPage(pageBefore(Page.Tools), fromRight = true, row = if (top) 0 else 1)
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) {
                    if (g == 1 || g == 3) toolFocus = g + 1
                    else if (first) showPage(pageAfter(Page.Tools), fromRight = false, row = if (top) 0 else 1)
                }
                return true
            }
            KeyEvent.KEYCODE_POUND -> { if (up && !e.isCanceled && g == T_PHOTO) frameAction(Slot.ToolsSpot); return true }
            KeyEvent.KEYCODE_0 -> return true
        }
        if (isOk(code)) { okKey(e, first, up, g, ::activateTool); return true }
        if (code in KeyEvent.KEYCODE_5..KeyEvent.KEYCODE_9) return true
        return false
    }

    private fun slotOf(stop: Int) = when (stop) {
        P_WIDE -> Slot.Wide
        P_SQ1 -> Slot.Square1
        P_SQ2 -> Slot.Square2
        else -> null
    }

    private fun onPhotosKey(e: KeyEvent, down: Boolean, up: Boolean, first: Boolean): Boolean {
        val code = e.keyCode
        val f = photoFocus
        val release = up && !e.isCanceled
        when (code) {
            // 4 / 6 flip the wide frame, like the ◀ ▶ arrows on the keypad.
            KeyEvent.KEYCODE_4 -> { if (release) photos.next(Slot.Wide, -1); return true }
            KeyEvent.KEYCODE_6 -> { if (release) photos.next(Slot.Wide, +1); return true }
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (down) photoFocus = when (f) { P_SQ1, P_SQ2 -> P_WIDE; else -> P_ADD }
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (down) when (f) { P_ADD -> photoFocus = P_WIDE; P_WIDE -> photoFocus = P_SQ1; else -> if (first) enterTaskbar() }
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) {
                    if (f == P_SQ2) photoFocus = P_SQ1
                    else if (first) showPage(pageBefore(Page.Photos), fromRight = true, row = if (f == P_SQ1) 1 else 0)
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) {
                    if (f == P_SQ1) photoFocus = P_SQ2
                    else if (first) showPage(pageAfter(Page.Photos), fromRight = false, row = if (f == P_SQ2) 1 else 0)
                }
                return true
            }
            KeyEvent.KEYCODE_POUND -> { if (release) slotOf(f)?.let(::frameAction); return true }
        }
        if (isOk(code)) {
            okKey(e, first, up, f) { stop ->
                val slot = slotOf(stop)
                if (slot == null) pickFavourites() else activateFrame(slot)
            }
            return true
        }
        if (code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) return true
        return false
    }

    private fun onProgramsKey(e: KeyEvent, down: Boolean, up: Boolean, first: Boolean): Boolean {
        val code = e.keyCode
        val count = appsOnPage.size
        if (code in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
            val i = code - KeyEvent.KEYCODE_1
            if (i >= count) return true
            if (first) { appFocus = i; pressed = i }
            if (up) {
                val was = pressed
                pressed = -1
                if (was == i && !e.isCanceled) launchApp(i)
            }
            return true
        }
        val col = appFocus % 3
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> { if (down && appFocus >= 3) appFocus -= 3; return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) { if (appFocus + 3 < count) appFocus += 3 else if (first) enterTaskbar() }; return true }
            // Edges flip the app page; left on the first page goes to the page before (Photos), right on the last round to Home.
            // Page flips only on the first key-down so a held key doesn't race through the pages.
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (down) { if (col > 0) appFocus -= 1 else if (first) prevAppPage() }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) { if (col < 2 && appFocus + 1 < count) appFocus += 1 else if (first) nextAppPage() }
                return true
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (first) pressed = appFocus
                if (up) {
                    val was = pressed
                    pressed = -1
                    if (was == appFocus && !e.isCanceled) launchApp(appFocus)
                }
                return true
            }
            KeyEvent.KEYCODE_POUND -> { if (up && !e.isCanceled) editApp(appFocus); return true }
            KeyEvent.KEYCODE_0 -> return true // free for now
        }
        return false
    }

    private fun onCreditsKey(e: KeyEvent, down: Boolean, up: Boolean): Boolean {
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (down) creditsScroll.dispatchRawDelta(-CREDITS_STEP)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) creditsScroll.dispatchRawDelta(CREDITS_STEP)
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_STAR ->
                if (up && !e.isCanceled) closeCredits()
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> return false
        }
        return true
    }

    /** D-pad down from a page's bottom row: the focus moves onto the taskbar's "next" button. */
    private fun enterTaskbar() {
        pressed = -1
        taskbarFocus = TB_NEXT
    }

    /**
     * Keys while a taskbar button has the focus: left/right pick Start · back · next, OK presses it
     * (the focus stays, so OK again keeps flipping pages), up goes back into the page. Any other
     * key hands the focus back to the page and does its usual thing there (returns false).
     */
    private fun onTaskbarKey(e: KeyEvent, down: Boolean, up: Boolean): Boolean {
        val release = up && !e.isCanceled
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down && taskbarFocus > TB_START) taskbarFocus--
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && taskbarFocus < TB_NEXT) taskbarFocus++
            KeyEvent.KEYCODE_DPAD_UP -> if (down) taskbarFocus = -1
            KeyEvent.KEYCODE_DPAD_DOWN -> {}
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (release) when (taskbarFocus) {
                    TB_START -> openStart()
                    TB_BACK -> prevPage()
                    TB_NEXT -> nextPage()
                }
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> return false
            else -> {
                taskbarFocus = -1
                return false
            }
        }
        return true
    }

    private fun onStartKey(e: KeyEvent, down: Boolean, up: Boolean): Boolean {
        val items = startItems
        val n = items.size
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (down) startFocus = (startFocus - 1 + n) % n
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) startFocus = (startFocus + 1) % n
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (up && !e.isCanceled) activateStart(items[startFocus])
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                val i = e.keyCode - KeyEvent.KEYCODE_1
                if (up && i < n) activateStart(items[i])
            }
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> return false
        }
        return true
    }
}
