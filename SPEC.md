# Kawaii 95 Launcher: spec

## Visual language
- The background is a wallpaper (theme-dependent) or a cream dotted pattern.
- Content sits in **Win95 windows**: 2px ink border, a bevel (inset light top-left, shade
  bottom-right) and a 4px hard drop shadow.
- **Title bars** are colored strips with a pixel-font label (`♥ clock.exe`) and optional
  `_` `x` boxes.
- **Buttons have three states.** *Normal* is a raised bevel. *Hover/focus* (D-pad
  focus) is a lighter fill plus a dotted ring. *Pressed* is an inverted bevel with the
  label nudged 1px down-right.
- **Tiles** show the key number top-left (VT323), the icon centered and the label
  below. *Selected/focused* tiles get the selection fill plus a dotted ring.
- A **taskbar** is always pinned to the bottom edge, on every page, even when the content is shorter. Layout: `✿ Start` button | page dots | `back` `next`.
  Both buttons always show, because the pages form a ring (Home: `back` goes to Programs). They move
  between launcher pages, not Programs' app pages.
  The phone's Back key steps back one page the same way.
- A **status strip** replaces the system status bar while the launcher is in front (the
  system bar is hidden; a swipe from the top edge still shows it). Left: page label. Right: a
  sunken Win95 tray with alarm, Do Not Disturb, mobile bars (dim with an X when there is no
  SIM or no service), Wi-Fi, battery and percent; the time too, except on Home where the clock
  window already shows it. No runtime permissions. A notification list (`notify.exe`, needs
  Notification access, off by default) is planned with the Widgets page.
- **Numbers always use VT323.** The owner asked for this because the other pixel fonts
  made numbers unreadable.
- All colors are in `design/tokens.json`.

## Navigation
- **Pages,** switched with D-pad left/right on the edges (or swipe):
  `Home (default) · Dial · Widgets · Tools · Photos · Programs`
  (Dial moved right of Home on 2026-12-08, so Programs stays one press left of Home.)
  **The pages form a ring** (owner's request, 2026-12-07: apps must be one press from Home): left
  on Home goes to Programs (its first app page), right on Programs' last app page goes back to Home,
  and the slide goes the short way round. Swipes and the taskbar wrap the same way.
  The widgets fill two pages (Widgets and Tools), because they don't fit one screen at full size.
  The taskbar shows one pixel dot per page that is shown (filled = current).
- **Pages can be hidden** (Settings › Pages…, 2026-12-09): Dial, Widgets, Tools and Photos each
  have a checkbox; Home and Programs always stay (Home is the base, Programs the way to every app).
  A hidden page is skipped by everything that moves between pages: D-pad edges (also past Dial's
  and Programs' last sub-page), swipes, the taskbar arrows and dots, and Back. The ring keeps its
  order, so Programs stays one press left of Home. All of it goes through one list,
  `LauncherState.visiblePages()` (with `pageAfter` / `pageBefore`). Hiding the page you're on
  goes Home.
  - **Dial hidden:** holding a number still calls a saved slot; holding an empty slot only shows
    a short "Slot NN is empty" toast instead of opening the Dial page.
  - **Widgets or Tools hidden:** a photo frame moved there stays saved (`k95_photos` › `slot_*`)
    and is back when the page is shown again. Frames' "Move to…" lists only shown pages.
  - **Photos hidden:** frames on Widgets/Tools keep working.
- Edges keep the row: D-pad right on Home's right column lands on the window in that row of the
  next page, and so on in both directions.
- Changing page slides the windows sideways (~220 ms); the status strip and taskbar stay put.
  Flipping Programs' app pages and Dial's grid pages slides the same way.
- Keys **1–9** activate the matching tile/slot on pages that have a 3×3 grid.
- D-pad up/down/left/right moves focus. **OK** activates.
- **Down from a page's bottom row moves onto the taskbar** (owner's request, 2026-12-08), landing on
  **next**. Left/right pick ✿ Start · back · next, OK presses it and the focus stays there (so OK
  again keeps flipping pages), up goes back into the page, Back leaves the taskbar. Any other key
  hands the focus back to the page and does its usual thing. The page hides its own focus ring
  meanwhile.
- **Back** closes the open window or menu; otherwise it goes one shown page back toward Home (Photos,
  Tools, Widgets, Dial, Home, skipping hidden ones; Programs is next to Home, so from any app page it goes straight Home). The Home key always jumps straight to Home.
  Long-press Back does nothing (never exits the launcher).
- `#` and `*` are free for actions (see Dial). Confirm them with the M0 key tester.

## Pages

### 1. Dial (`☎ dial.exe`, `dial/`; right of Home)
Built from the Quick Dial starter's logic (store, caller, picker, hold timing), drawn in Compose.
- An LCD-style header: "Speed dial · 01–09 of 99".
- A 3×3 grid showing 9 slots per page, 11 pages, slots 01–99. ◀ prev / next ▶ (or the D-pad
  edges, or a swipe) page through; past page 1 is Home, past page 11 is Widgets.
- **Slot 01 is a normal contact** (owner's choice, 2026-12-08: no voicemail slot).
- An empty slot shows a dashed "+" box. OK, a tap, `#` or a long-press opens the system picker
  for **one phone number** (`ACTION_PICK` on `Phone.CONTENT_URI`, no permission needed; verified
  on the AT-M140 2026-12-08, so the manifest has **no `READ_CONTACTS`**). Saved in SharedPreferences
  `quick_dial` (name, number, lookup key, label). The name is the one at pick time: renaming the
  contact doesn't update the slot (Change contact… does).
  `dial/ContactPicker.kt` keeps a fallback for phones whose picker can't hand over a number (pick a
  contact, ask `READ_CONTACTS`, choose among its numbers); it only works if the permission is added
  back to the manifest. Without it the request is refused at once and a toast explains.
- An assigned slot shows the contact's name and its initial in a pixel box. OK opens
  1 Call now · 2 Change contact… · 3 Clear slot.
- **Hold a number key on any page to call a slot** (`HoldDial`). A quick tap still does the page's
  own thing at once (Home tiles stay instant):
  - hold 4 (500 ms) → a "☎ 4_" chip; within 1.5 s **tap 2** → call slot 42 (hold 2, tap 0 → 20);
    **OK** or waiting → call slot 04; **Back/Clear** → cancel; any other key cancels and acts.
  - hold 0 → the dialer with "+".
  - an empty slot jumps to it on the Dial page ("OK adds a contact").
  Calls use `ACTION_CALL` with `CALL_PHONE` (asked the first time); if it's denied, `ACTION_DIAL`
  with the number filled in.
- The green Call key can't be used: the OEM always opens its dialer (see Keymap).
- No emergency button (the owner doesn't want one).
- To check on the phone: tune the 1.5 s second-digit window.

### 2. Home
- `♥ clock.exe` window: a big VT323 clock, the date, and the **pixel pet** (animated GIF,
  choosable in settings, default `cat1` = cream cat) in a sky-blue box.
- `✿ menu` window: a 3×3 grid of 9 **user-chosen** apps (default: Phone, Messages,
  Contacts, Camera, Photos, Music, Notes, Settings, Store). Long-press a tile to change it.
  "Store" opens the app store (Aurora, else Obtainium, else Play Store); the app list is the
  Programs page (D-pad left/right on the edges).
- Optional decorations (3 small pixel critters at fixed corners), toggled in settings.

### 3. Widgets (`☁ widgets`: weather, steps, radio) and Tools (`⚙ tools`: notes, control panel)
- Each window is one focus stop (the control panel has four), with the dotted focus ring. OK
  activates the focused one; on Tools, keys 1–4 press the control panel buttons directly.
  Data sources only run while their page is shown and the launcher is in front.
- **`☁ weather.exe`:** temperature (VT323), condition and air quality, from
  **Open-Meteo** (no API key, no account). The location is a **manually entered city**
  (Settings › Weather; looked up once with Open-Meteo's geocoding), or **my location**: Android's
  own rough position (`ACCESS_COARSE_LOCATION`, asked when picked; no Play Services), read only
  when the weather refreshes and rounded to 2 decimals (~1 km) before it is sent; the widget then
  shows "my location" instead of a city name. **Off by default: no network calls at all while off.** Refreshes at most every 30 minutes; the last
  result is cached so it shows at once. OK refreshes now. °C by default, °F in Settings.
  Icons: `assets/weather/<camp|girly>/<state>.png`, 13 states (clear-day, clear-night,
  partly-day, partly-night, cloudy, fog, drizzle, rain, heavy-rain, sleet, snow, thunder, hail),
  made by `scripts/ImportWeatherIcons.java` (Camp: Skyward Forecast; Girly: Cute Weather Icons).
- **`♥ steps.exe`:** (the pet walks here: `pets/<pet>-walking.gif`) today's steps from `Sensor.TYPE_STEP_COUNTER` (needs
  `ACTIVITY_RECOGNITION`). That sensor counts since boot, so store a baseline at midnight
  and after reboots. Show the pet GIF and a progress bar toward a goal (setting).
  The permission is asked the first time OK is pressed on the widget.
- **`♪ radio.exe`:** v1 just launches the phone's FM Radio app; find its package with
  `pm list packages | grep -i -E "fm|radio"`. Prev/play/next buttons can come later
  through a media session (needs notification-listener access).
- **`✎ notes.exe`:** shows the most recently modified `.md` file from a folder the user
  picks once through the Storage Access Framework (the owner's Obsidian vault). Strip
  Markdown and show the first ~4 lines. OK opens Obsidian (`md.obsidian`) at that note
  (`obsidian://open?vault=<folder name>&file=…`). With no folder yet, OK opens the picker.
- **`⚙ control panel`:** a **2×2 grid** of big toggle buttons, each with a **pixel icon** (drawn on a 12×12 grid, scaled 4×) left of its label, using the theme ink color. The pressed/on state uses the inverted bevel plus the theme main color:
  - Flash: `CameraManager.setTorchMode`
  - Zoom: launch the phone's Magnifier app
  - Sound: cycle ring → vibrate (→ silent, only with Do Not Disturb access) with `AudioManager`
  - Brightness: cycle 25 / 50 / 77 / 100 % with `Settings.System.SCREEN_BRIGHTNESS` (needs
    "Modify system settings"; without it the button opens that system page)

### 4. Photos (`✿ my pictures`)
- **Photo frames.** The Photos page holds three: one **wide** frame (2.1:1) on top and two
  **square** frames below (each half the wide one's width minus the gap). Photos fill each frame
  edge to edge (centre-crop) inside the ink border and bevel shadow. Frames are still images, kept
  as one texture each (0% CPU while idle).
- **Where photos come from:** favourites picked with Android's photo picker ("+ add photo" in the
  menu bar, or Settings › Photos…): the launcher keeps a copy of just those (upright, ≤ 1024 px, in
  its own files), so it needs no storage permission. Plus an optional **photo folder** (system
  folder picker, like notes): its pictures, and those one folder down, follow the favourites,
  newest first (up to 60).
- **Keys:** focus stops "+ add photo", wide, square, square. **4 / 6** flip the wide frame
  (◀ ▶ also work by touch). OK on the wide frame = next photo; OK on a square swaps it into the
  wide frame. **`#` or a long-press on a frame** opens `✿ frame`: 1 Next photo, 2 Pick photo… (a
  thumbnail grid), 3 Delete/Hide this photo (a favourite's copy is deleted; a folder photo or
  theme picture is hidden), 4 Move to…, 5 Remove frame. On an empty spot `#`/OK makes a new frame.
- **Moving frames between pages:** a frame can be moved into a free spot on the Photos page, or
  onto **Widgets** (between weather and steps/radio) or **Tools** (between notes and the control
  panel), where it shows as a 140 px strip and is one more focus stop (OK = next photo, `#` = its
  menu). The launcher jumps to where the frame went. With a frame on Widgets, steps and radio use a
  smaller pet and icon to fit.
- **Theme pictures:** the current theme's art follows your own photos, so the frames are never
  empty; switching theme switches them. They keep to their shape: **wide** pictures go in the wide
  frame and the Widgets/Tools strips, **square** ones in the square frames (OK on a square only
  swaps with the wide frame when both are your own photos). Cozy Camp: the 10 wide + 10 square
  Cozy Bakery widget pictures. Retro Girly: its 4 sample photos and 5 wallpapers, all wide (the
  pack has no square art, so its square frames crop the wide ones). Files in
  `assets/photos-sample/<cozy|girly>/<wide|square>/`, made by `scripts/import-theme-pictures.sh`.
  Your own photos fit any frame (centre-cropped). Settings › Photos › Theme pictures turns them off
  (they still show while you have no photos of your own).
- Settings › Photos…: Add favourites…, Photo folder… (pick again to clear), Theme pictures on/off, Remove photos… (every photo in a grid; same delete/hide rule),
  Bring back hidden (shows the count; OK unhides them all)
  Saved in `k95_photos` (favourites order, which photo each frame shows, hidden photos) and
  `filesDir/photos/`.
- Stickers: Camp goldfish folder + duck folder, Girly sakura branch folder + bottle.

### 5. Programs (`⌂ program manager`)
- **Every launchable installed app** (`queryIntentActivities` for MAIN/LAUNCHER), sorted
  A–Z, 9 per page in the same tiles as Home. ◀ ▶ paging and the "page 1 / 3" label. Other
  launchers' home screens and Kawaii 95 itself are left out. The list refreshes on its own when
  apps are installed or removed (`LauncherApps.Callback`). When an app is uninstalled, its Home
  tile goes back to the default, its properties override is dropped (with its custom icon file,
  if any, under `filesDir`), and an open properties window for it closes. Only apps the package
  manager confirms are gone are forgotten, so one that is briefly unavailable keeps its settings.
- Keys: 1–9 open the app in that slot, OK opens the focused one. D-pad left/right on the edges
  flips the app page; left on the first app page goes back to Photos, right on the last one wraps
  round to Home. Swipes do the same. Left on Home's left column lands here (first app page, right
  column, same row).
- **Icons and names, first match wins:**
  1. The user's own choice (properties window, below), saved on the phone.
  2. `design/icon-map.json` (by `activity`, then package, then label; an entry with
  `activity` only matches that one activity, e.g. Simple settings inside `com.android.settings`).
  3. A guess from the app's job, which works on any phone: default dialer and SMS app, camera
     (`STILL_IMAGE_CAMERA`), clock (`SHOW_ALARMS`), settings, and the `CATEGORY_APP_*` apps
     (calculator, contacts, messaging, gallery, music, maps, files, market, email, calendar,
     browser, weather, fitness); last, the developer's app category (audio, image, maps).
  4. A letter tile.
  The build copies the map into the APK; edit it only in `design/`. A matched app shows the map's
  short label. If an app isn't
  mapped, draw a **generic pixel tile**: the app's first letter in VT323 on a theme color.
  Don't use the stock adaptive icons; they'd clash with the style.
- **Properties window** (`✎ properties`): `#` on the focused app, or long-press a tile.
  1 Rename (empty = the app's own name; the keypad's OK or the keyboard's ✓ saves),
  2 Change icon (a grid of the theme's icons: its hand-picked set, then the whole purchased pack
  from `assets/icons/<theme>-all`; if the other theme's pack has the same file name, that theme
  follows along), 3 Reset to default, 4 App info (Android's own app page), 5 Uninstall (the
  system's uninstall dialog, which asks first; needs `REQUEST_DELETE_PACKAGES`). Uninstall is
  greyed out, skipped by the D-pad and ignored by its number key for system apps that can't be
  removed (`FLAG_SYSTEM` without `FLAG_UPDATED_SYSTEM_APP`). Back steps out. Saved in
  SharedPreferences (`k95_app_overrides`, keyed by activity).
  - **"+ My picture…"**, the first tile of the icon grid, opens Android's photo picker (the same
    one Photos uses; no permission). The picture is copied into private storage
    (`files/user-art/icon-<id>.png`, so it never depends on a URI that can expire): EXIF rotation
    applied, centre-cropped to a square, and shrunk with nearest-neighbour only when its short
    side is over 144 px. Small pixel art is kept at its own size and drawn without smoothing, so
    it stays crisp. It becomes the icon in **both** themes; the tile shows it once set.
    The override stores it as `file:user-art/<name>.png` (`art/UserArt.kt`); `ArtAssets.open`
    reads that prefix from private storage, so every image composable takes it like an asset.
    Reset to default (or picking another picture) deletes the file. Works in the public build.
- Stickers like Home's, with their own set per theme (Camp: stars folder on the title bar, duck on
  the right edge, plant on the taskbar; Girly: strawberry folder, cloud, butterfly folder). They follow
  the decorations on/off setting and slide with the page.
- Widgets and Tools have their own stickers too, one on the top window and one on the taskbar
  (Camp: fox + carrot, frog folder + bee folder; Girly: clouds folder + bear folder, sakura folder +
  roses folder). Set in `theme/K95Theme.kt`; all 24 stickers of the pack are in `assets/deco`.

## Lock screen (M7): see `design/reference/Lock.dc.html`
**Don't replace Android's secure keyguard.** Draw a themed "skin" *over* it, so the PIN
and encryption stay Android's job. Built in the launcher app (`lock/`), off by default:
Settings › **Lock screen**.
- `LockActivity` (`showWhenLocked`, own task, `singleInstance`) is started by `LockWatcher` on
  **`SCREEN_OFF`**, so it is already up when the lid opens (the lid only arrives as SCREEN_OFF/ON,
  see Keymap). `SCREEN_ON` starts it too if it is missing and Android is locked. Not
  `setTurnScreenOn`: that would wake the screen we were just told went off.
- Android 10+ blocks starting a screen from the background, so this needs **"Display over other
  apps"** (`SYSTEM_ALERT_WINDOW`). Turning the setting on opens that system page.
- The receiver is registered in `K95App` (the whole process). Notification access (below) keeps
  the process bound and restarts it after it is killed or updated (measured: it came back on its own
  after `adb install -r`).
- Never over a call: skipped while `AudioManager.mode` is in-call/ringtone (the proximity sensor
  turns the screen off during calls).
- **OK · unlock** calls `requestDismissKeyguard()`: Android's own PIN pad comes next, and the skin
  closes when it succeeds. **Any digit or `*` opens Android's PIN pad directly** and takes the key
  (measured), so you can just type the PIN. The skin then closes on `USER_PRESENT` (only when a PIN
  is set; with "Screen lock: None" that broadcast comes on every screen-on).
  It also closes when it gets focus back with Android unlocked (the PIN pad just closed); that
  is what fires first on the AT-M140. (`addKeyguardLockedStateListener` needs a system-only
  permission: crashes.) Closing slides the skin up and away over Home (`res/anim/lock_exit.xml`, 240 ms).
- Layout: our status strip (`♥ kawaii95`); `♥ lock.exe` (the Home clock window with the pet);
  `✉ inbox` with **per-app counts only, never message text** (`LockInbox`, a notification
  listener that only counts clearable, non-ongoing notifications per app, no group summaries; up
  to 3 rows, then "+ N more apps"); the "welcome to kawaii95" log-on box; Flash and Camera squares.
- Keys: OK activates the focused button (OK · unlock by default), ◀ ▶ move between Flash, OK and
  Camera. **Hold `#` = flashlight** (not hold 0 as in the mockup: digits go to the PIN pad).
  Back and short `#` do nothing. The physical Camera key is still the OEM's.
- Camera square: with a PIN, the camera's locked mode (`STILL_IMAGE_CAMERA_SECURE`); without,
  unlock first.
- Settings › Permissions has **Lock screen** (draw over apps) and **Lock inbox** (Notification access).

## Settings (reached from `✿ Start`)
Start menu: **1 Settings…, 2 Theme: <name>** (quick switch), **3 Credits, 4 Home app…**.
**Credits** (`♥ credits.txt`): every asset pack and font with its creator and terms, from
`credits/Credits.kt`. D-pad scrolls; Back or OK closes.

**`⚙ settings.exe`**: one row per setting with its value on the right. Up/down moves, OK (or the
row's number) changes it or opens its pane, Back steps out. Everything applies at once and is saved
in SharedPreferences (`k95`, see `settings/Settings.kt`).
Theme, Wallpaper… (thumbnails of the current theme's wallpapers, or "none" for dotted paper;
each theme remembers its own pick; **"My picture…"**, right after "none", opens the photo picker:
the picture is copied to `files/user-art/wall-<id>.png`, centre-cropped to the screen's shape
(480×800 on the AT-M140, scaled by `ScreenScale` elsewhere) with no stretching and shrunk to the
screen if bigger; smaller pixel art is kept and scaled up without smoothing. Saved as
`file:user-art/<name>.png` in `wallpaper_camp`/`wallpaper_girly`, used by Home and the lock screen.
Picking a theme wallpaper, another picture or "none" deletes the old file; after "none" that
theme falls back to its default wallpaper), Pages… (a checklist of Dial, Widgets, Tools and Photos; OK or
1–4 shows/hides one, saved as `hidden_pages`; see Navigation), Stickers (decorations), Pet… (grid of the pets, only the focused one moves),
Home tiles… (pick a slot, then an app from the Programs list, or "default tile"), Lock screen (on/off), Weather… (off,
a typed city, or my location), Units (°C/°F), Step goal (3000–15000; ◀ ▶ or OK), Notes folder…, Permissions…
(step counter, brightness, silent mode: shows each one's state, OK opens the system page),
Key tester, Home app…, Credits.
Home: `#` or a long-press on a tile opens the app list for that tile directly.

## Keymap (measured with the M0 key tester, 2026-12-07)
The phone has **no soft keys**. The top row has Recents · Home · Back, and four shortcut keys
(Contacts, Messages, Camera, Star) sit around the round D-pad.
"Reaches app" means `dispatchKeyEvent` sees it while the launcher is in front.
**Tested while the stock launcher `com.hnlens.simplemode` was still the default Home app.**

| Physical key | keyCode | scanCode | Reaches app? | Notes / planned action |
|---|---|---|---|---|
| 1–9 | 8–16 (`KEYCODE_1`–`9`) | 2–10 | yes | tile / slot |
| 0 | 7 (`KEYCODE_0`) | 11 | yes | |
| `*` | 17 (`STAR`) | 522 | yes | free |
| `#` | 18 (`POUND`) | 523 | yes | add/assign |
| D-pad up/down/left/right | 19 / 20 / 21 / 22 | 103 / 108 / 105 / 106 | yes | focus; left/right on edges = page |
| OK (D-pad center) | 66 (`ENTER`) | 28 | yes | activate (not `DPAD_CENTER`!) |
| 지움\|취소 (clear/cancel) | 67 (`DEL`) | 14 | yes | free; good "back to Home" alternative |
| Back (top right) | 4 (`BACK`) | 158 | yes | back to Home; long press arrives as repeats with `FLAG_LONG_PRESS` at ~400 ms |
| Home (top center) | 3 (`HOME`) | 172 | **no** (system) | arrives as `onNewIntent` with `CATEGORY_HOME` once we are the default launcher |
| Recents (top left) | 187 (`APP_SWITCH`) | 580 | **no** (system) | opens `com.hnlens.launcher3` Recents |
| Contacts (person) | 131 (`F1`) | 59 | yes, **but** | OEM policy also opens `com.hnlens.contacts` on key-up |
| Messages (envelope) | 132 (`F2`) | 60 | yes, **but** | OEM policy also opens `com.android.mms` |
| Camera | 27 (`CAMERA`) | 212 | yes, **but** | OEM policy also opens `com.hnlens.camera` |
| Star | 133 (`F3`) | 61 | yes, **but** | OEM opens its shortcut-key editor (`simplemode/.ui.shortcutbutton.ShortcutEditActivity`) |
| Call (green) | 5 (`CALL`) | 169 | DOWN only | OEM policy (`LsApiSys.callKeyProcessing`) opens the dialer from `interceptKeyBeforeQueueing`, always; our key-up arrives `CANCELED` |
| End (red) | not seen (kernel `KEY_POWER`, so `POWER` = 26) | 116 | **no** (system) | short press goes to the default Home app (screen stays on) |
| Side key | 134 (`F4`) | 62 | yes, **but** | OEM opens `simplemode/.ui.home.SwitchModeActivity`, and the mode switch **sets the default Home app back to `com.hnlens.simplemode`** |
| Volume up / down | 24 / 25 | 115 / 114 | yes | leave to the system (don't consume) |
| Lid close / open | (`KEY_SLEEP` / `KEY_WAKEUP` in the kernel) | — | **no** | system only; the app just sees `SCREEN_OFF`/`SCREEN_ON` + onStop/onStart. No config change. |

Consequences for M1:
- Use **ENTER (66)** as OK, and also accept `DPAD_CENTER` to be safe.
- Contacts/Messages/Camera/Star/Call/Side are effectively **system shortcuts**: the OEM's
  window manager (`HLS_LsPhoneWindowManager`) launches its app even when we consume the key.
  **Re-tested with Kawaii 95 as the default Home app (12:45): Contacts, Camera, Messages and
  Star still open their OEM apps.** Treat them as system keys and don't bind actions to them.
  Call and the side key were re-tested too (12:47): Call always opens the dialer, and the side key
  takes the Home role away from Kawaii 95. Avoid the side key while testing, or re-pick Kawaii 95
  as Home afterwards.
- The phone also has `com.android.fmradio` / `com.hnlens.fmradio` (radio widget) and
  `com.hnlens.magnifying` (Zoom toggle), and `md.obsidian` is installed.

### Other phones
The launcher runs on Android 5.0+ (see README › Other phones). Testers send a key log from
`Settings › Key tester` (hold BACK or tap Share): phone, Android version, screen and every key.
Record each phone here: model, Android, screen, and any key that isn't a standard keycode.
Add per-model handling only after a real report shows a gap.

| Phone | Android | Screen | Notes |
|---|---|---|---|
| ALT MIVE AT-M140 | 14 | 480 × 800 | Reference phone, see above |

## Out of scope (for now)
- Anything in the launcher itself that needs root.
- Android 4.4 and older (LG Wine Smart, Ice Cream Smart): Jetpack Compose needs 5.0.

## Outer screen (Magisk module, `subdisplay/`)
The outer screen belongs to the system app `com.hnlens.app.subdisplay` (Aux Screen), drawn on a
**virtual display** (id 2, 284×240, 220 dpi). A rooted phone gets the design through a Magisk
module with two resource overlays (Cozy Camp / Retro Girly) that replace the app's whole
`activity_main` layout; the OEM code still does all the behaviour. Build, install and the
linking rules: `subdisplay/README.md`. Verified on the phone 2026-12-07: idle (clock 86 px +
pet) and charging in both themes, theme switch via Magisk's Action button, theme re-applied
after reboot. Not yet seen: call, missed call, SMS, music, radio, alarm/timer screens.
