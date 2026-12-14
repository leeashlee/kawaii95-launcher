# Kawaii 95 Launcher: specification

This document describes what the launcher does and how it behaves. For build and install
steps see the README; for colors and fonts see `design/tokens.json`; for the visual reference
see `design/reference/*.dc.html`.

## Contents
1. [Visual language](#visual-language)
2. [Navigation](#navigation)
3. [Pages](#pages): Home, Dial, Widgets and Tools, Photos, Programs
4. [Lock screen](#lock-screen)
5. [Settings](#settings)
6. [Keymap](#keymap)
7. [Out of scope](#out-of-scope)
8. [Outer screen](#outer-screen)

---

## Visual language

- **Background:** a theme wallpaper, or a cream dotted pattern.
- **Windows:** Win95-style. 2 px ink border, a bevel (light top-left, shade bottom-right) and a
  4 px hard drop shadow.
- **Title bars:** colored strips with a pixel-font label (`♥ clock.exe`) and optional `_` `x` boxes.
- **Buttons** have three states:
  - *Normal:* raised bevel.
  - *Focused* (D-pad focus): lighter fill and a dotted ring.
  - *Pressed:* inverted bevel, label nudged 1 px down-right.
- **Tiles:** key number top-left (VT323), icon centered, label below. A focused tile gets the
  selection fill and a dotted ring.
- **Numbers always use VT323.** The other pixel fonts make digits hard to read.
- **Colors** are defined in `design/tokens.json`.

### Taskbar
Pinned to the bottom edge of every page, even when the content is shorter:
`✿ Start` button · page dots · `back` `next`.

- `back` and `next` always show, because the pages form a ring (see Navigation). They move
  between launcher pages, not between Programs' app pages.
- One pixel dot per shown page; the filled dot is the current page.
- The phone's Back key steps back one page in the same way.

### Status strip
Replaces the system status bar while the launcher is in front. The system bar is hidden; a swipe
from the top edge still reveals it.

- Left: the page label.
- Right: a sunken Win95 tray with alarm, Do Not Disturb, mobile signal (dimmed with an X when
  there is no SIM or no service), Wi-Fi, battery and percentage. The time is shown too, except on
  Home, where the clock window already shows it.
- Needs no runtime permissions.
- Planned: a notification list (`notify.exe`) with the Widgets page. It needs Notification
  access and will be off by default.

---

## Navigation

### Pages
`Home (default) · Dial · Widgets · Tools · Photos · Programs`

The pages form a **ring**, so every app is one press from Home:

- Left on Home goes to Programs (its first app page).
- Right on Programs' last app page goes back to Home.
- Swipes and the taskbar wrap the same way, and the slide animation takes the short way round.

The widgets are split over two pages (Widgets and Tools) because they don't fit one screen at
full size.

### Moving between pages
- **D-pad left/right on a page's edge** (or a swipe) changes page. The row is kept: right on
  Home's right column lands on the window in the same row of the next page, and so on in both
  directions.
- **Page change** slides the windows sideways (~220 ms). The status strip and taskbar stay put.
  Flipping Programs' app pages and Dial's grid pages slides the same way.
  The next and previous pages are built ahead while idle (not drawn, no animations or sensors), and
  the slide starts once the incoming page is ready (`components/PageCarousel.kt`).
- **Keys 1–9** activate the matching tile or slot on pages with a 3×3 grid.
- **D-pad up/down/left/right** moves focus. **OK** activates.

### Taskbar focus
Pressing **down from a page's bottom row** moves focus onto the taskbar, landing on `next`.

- Left/right pick `✿ Start`, `back` or `next`.
- OK presses the focused button and focus stays there, so pressing OK repeatedly keeps flipping pages.
- Up returns to the page. Back leaves the taskbar.
- Any other key hands focus back to the page and performs its usual action.
- The page hides its own focus ring while the taskbar has focus.

### Back and Home keys
- **Back** closes the open window or menu. Otherwise it goes one shown page back toward Home
  (Photos, Tools, Widgets, Dial, Home; hidden pages are skipped). Programs is next to Home, so
  from any app page Back goes straight Home.
- Long-press Back does nothing; it never exits the launcher.
- **Home** always jumps straight to the Home page.
- `#` and `*` are free for page-specific actions (see Dial and the other pages).

### Hiding pages
Settings › Pages… has a checkbox for Dial, Widgets, Tools and Photos. Home and Programs can't be
hidden: Home is the base, and Programs is the way to every app.

A hidden page is skipped by every way of changing page: D-pad edges (including past Dial's and
Programs' last sub-page), swipes, taskbar arrows and dots, and Back. The ring keeps its order, so
Programs stays one press left of Home. All of it goes through one list,
`LauncherState.visiblePages()` (with `pageAfter` / `pageBefore`). Hiding the page you are on
goes Home.

Side effects of hiding a page:
- **Dial hidden:** holding a number still calls a saved slot. Holding an empty slot shows a short
  "Slot NN is empty" toast instead of opening Dial.
- **Widgets or Tools hidden:** a photo frame moved there stays saved (`k95_photos` › `slot_*`)
  and returns when the page is shown again. A frame's "Move to…" lists only shown pages.
- **Photos hidden:** frames on Widgets and Tools keep working.

---

## Pages

### Home
- **`♥ clock.exe`:** a large VT323 clock, the date, and the **pixel pet** (an animated GIF,
  chosen in Settings, default `cat1`, the cream cat) in a sky-blue box.
- **`✿ menu`:** a 3×3 grid of nine **user-chosen** apps. Defaults: Phone, Messages, Contacts,
  Camera, Photos, Music, Notes, Settings, Store.
  - Long-press a tile, or press `#` on it, to change it. This opens the app list for that tile.
  - "Store" opens the app store: Aurora, else Obtainium, else Play Store.
- **Decorations:** three small pixel critters at fixed corners, toggled in Settings.

### Dial (`☎ dial.exe`, `dial/`; right of Home)
A 99-slot speed dial.

**Layout**
- LCD-style header: "Speed dial · 01–09 of 99".
- A 3×3 grid, nine slots per page, 11 pages (slots 01–99). ◀ prev / next ▶, the D-pad edges or
  a swipe flip pages. Before page 1 is Home; after page 11 is Widgets.
- Slot 01 is a normal contact (there is no voicemail slot).
- An empty slot shows a dashed "+" box. An assigned slot shows the contact's name and its
  initial in a pixel box.

**Assigning a contact**
- OK, a tap, `#` or a long-press on an empty slot opens the system picker for **one phone number**
  (`ACTION_PICK` on `Phone.CONTENT_URI`). This needs no permission, so the manifest has no
  `READ_CONTACTS`.
- Saved in SharedPreferences `quick_dial` (name, number, lookup key, label). The name is the one at
  pick time; renaming the contact later doesn't update the slot. "Change contact…" does.
- `dial/ContactPicker.kt` contains a fallback for phones whose picker can't hand over a number
  (pick a contact, request `READ_CONTACTS`, choose among its numbers). It works only if the
  permission is added back to the manifest; without it the request is refused at once and a toast
  explains.
- OK on an assigned slot opens a menu: 1 Call now · 2 Change contact… · 3 Clear slot.

**Hold-to-call (`HoldDial`, works on any page)**
A quick tap still does the page's own action immediately, so Home tiles stay instant.
- Hold a digit (500 ms) to show a `☎ 4_` chip. Within 1.5 s, **tap a second digit** to call that
  two-digit slot (hold 4, tap 2 → slot 42; hold 2, tap 0 → slot 20). **OK**, or waiting, calls
  the single-digit slot (slot 04). **Back/Clear** cancels. Any other key cancels and does its
  own action.
- Hold `0` opens the dialer with "+".
- If the slot is empty, the launcher jumps to it on the Dial page ("OK adds a contact").
- Calls use `ACTION_CALL` with `CALL_PHONE` (requested the first time). If that is denied, it falls
  back to `ACTION_DIAL` with the number filled in.

**Not included**
- The green Call key can't be used (the OEM always opens its dialer; see Keymap).
- There is no emergency button.

### Widgets (`☁ widgets`) and Tools (`⚙ tools`)
Widgets holds weather, steps and radio. Tools holds notes and the control panel.

- Each window is one focus stop (the control panel has four), shown with the dotted focus ring.
  OK activates the focused one. On Tools, keys 1–4 press the control panel buttons directly.
- Data sources run only while their page is shown and the launcher is in front.

#### `☁ weather.exe`
Temperature (VT323), condition and air quality, from **Open-Meteo** (no API key, no account).

- **Location** is one of:
  - a **city** typed in Settings › Weather, looked up once with Open-Meteo's geocoding; or
  - **my location:** Android's own coarse position (`ACCESS_COARSE_LOCATION`, requested when
    chosen; no Play Services). It is read only when the weather refreshes and rounded to two
    decimals (~1 km) before being sent. The widget then shows "my location" instead of a city name.
- **Off by default. While off, the launcher makes no network calls at all.**
- Refreshes at most every 30 minutes. The last result is cached so it shows at once. OK refreshes
  immediately.
- °C by default; °F in Settings.
- Icons: `assets/weather/<camp|girly>/<state>.png`, 13 states (clear-day, clear-night,
  partly-day, partly-night, cloudy, fog, drizzle, rain, heavy-rain, sleet, snow, thunder, hail).
  Generated by `scripts/ImportWeatherIcons.java` (Camp: Skyward Forecast; Girly: Cute Weather Icons).

#### `♥ steps.exe`
Today's step count with a progress bar toward a goal (a setting). The pet walks here
(`pets/<pet>-walking.gif`).

- Source: `Sensor.TYPE_STEP_COUNTER`, which needs `ACTIVITY_RECOGNITION`. The permission is
  requested the first time OK is pressed on the widget.
- The sensor counts since boot, so the launcher stores a baseline at midnight and after reboots.

#### `♪ radio.exe`
Launches the app chosen in Settings › Radio app… (saved as `radio_app`). On first run the launcher
preselects an installed FM radio app (known packages such as `com.android.fmradio`,
`com.mediatek.fmradio`, then anything with "fm" or "radio" in its name), once, and never overrides a
choice. With nothing set it falls back to `com.hnlens.fmradio` if installed; otherwise the widget
reads "pick a radio app" and OK opens the picker.

Planned: prev/play/next buttons through a media session (needs notification-listener access).

#### `✎ notes.exe`
Shows the most recently modified `.md` file from a folder the user picks once through the Storage
Access Framework (for example an Obsidian vault).

- Markdown is stripped and the first ~4 lines are shown.
- OK opens Obsidian (`md.obsidian`) at that note (`obsidian://open?vault=<folder name>&file=…`).
- With no folder chosen yet, OK opens the folder picker.

#### `⚙ control panel`
A **2×2 grid** of large toggle buttons. Each has a **pixel icon** (drawn on a 12×12 grid, scaled
4×) to the left of its label, in the theme's ink color. The on/pressed state uses the inverted
bevel and the theme's main color.

| Button | Action |
|---|---|
| Flash | `CameraManager.setTorchMode` |
| Zoom | Launches the app chosen in Settings › Magnifier app… (default `com.hnlens.magnifying`, else preselected once by name; with none, OK opens the picker) |
| Sound | Cycles ring → vibrate (→ silent, only with Do Not Disturb access) via `AudioManager` |
| Brightness | Cycles 25 / 50 / 77 / 100 % via `Settings.System.SCREEN_BRIGHTNESS`. Needs "Modify system settings"; without it the button opens that system page |

### Photos (`✿ my pictures`)

#### Frames
The page holds three frames: one **wide** frame (2.1:1) on top and two **square** frames below
(each half the wide frame's width minus the gap). Photos fill a frame edge to edge (center-crop)
inside the ink border and bevel shadow. Frames show still images, kept as one texture each, so
they use no CPU while idle.

#### Where photos come from
- **Favourites:** picked with Android's photo picker ("+ add photo" in the menu bar, or
  Settings › Photos…). The launcher keeps a copy of just those (upright, ≤ 1024 px, in its own
  files), so it needs no storage permission.
- **Photo folder (optional):** chosen with the system folder picker. Its pictures, and those one
  folder down, follow the favourites, newest first (up to 60).
- **Theme pictures:** the current theme's artwork follows the user's own photos, so frames are
  never empty. Switching theme switches them. Pictures keep to their shape: **wide** pictures go
  in the wide frame and the Widgets/Tools strips, **square** pictures in the square frames. Your own
  photos fit any frame (center-cropped).
  - Cozy Camp: 10 wide and 10 square Cozy Bakery widget pictures.
  - Retro Girly: 4 sample photos and 5 wallpapers, all wide. The pack has no square art, so its
    square frames crop the wide ones.
  - Files: `assets/photos-sample/<cozy|girly>/<wide|square>/`, generated by
    `scripts/import-theme-pictures.sh`.
  - Settings › Photos › Theme pictures turns them off (they still show while there are no photos
    of your own).

#### Keys and menus
- Focus stops: "+ add photo", wide frame, square frame, square frame.
- **4 / 6** flip the wide frame (◀ ▶ also work by touch).
- **OK** on the wide frame shows the next photo. **OK** on a square frame swaps it into the wide
  frame (only when both photos are the user's own).
- **`#`, or a long-press on a frame,** opens `✿ frame`: 1 Next photo · 2 Pick photo… (thumbnail
  grid) · 3 Delete/Hide this photo · 4 Move to… · 5 Remove frame.
  - Delete/Hide: a favourite's copy is deleted; a folder photo or theme picture is hidden.
- On an empty spot, `#` or OK creates a new frame.

#### Moving frames between pages
A frame can move into a free spot on the Photos page, or onto **Widgets** (between weather and
steps/radio) or **Tools** (between notes and the control panel). On those pages it appears as a
140 px strip and is one more focus stop (OK = next photo, `#` = its menu). The launcher jumps to
where the frame went. With a frame on Widgets, steps and radio use a smaller pet and icon to fit.

#### Settings › Photos…
Add favourites… · Photo folder… (pick again to clear) · Theme pictures on/off · Remove photos…
(every photo in a grid, same delete/hide rule) · Bring back hidden (shows the count; OK unhides
all).

Stored in `k95_photos` (favourites order, which photo each frame shows, hidden photos) and
`filesDir/photos/`.

### Programs (`⌂ program manager`)

#### The app list
- Every launchable installed app (`queryIntentActivities` for MAIN/LAUNCHER), sorted A–Z, nine per
  page in the same tiles as Home, with ◀ ▶ paging and a "page 1 / 3" label.
- Other launchers' home screens and Kawaii 95 itself are left out.
- The list refreshes by itself when apps are installed or removed (`LauncherApps.Callback`).
- When an app is uninstalled, its Home tile reverts to the default, its properties override is
  dropped (along with its custom icon file under `filesDir`, if any), and an open properties window
  for it closes. Only apps the package manager confirms are gone are forgotten, so an app that is
  briefly unavailable keeps its settings.

#### Keys
- 1–9 open the app in that slot. OK opens the focused app.
- D-pad left/right on the edges flips the app page. Left on the first app page goes to Photos;
  right on the last one wraps to Home. Swipes do the same.
- Left on Home's left column lands here (first app page, right column, same row).

#### Icons and names
The first match wins:
1. The user's own choice (properties window, below), saved on the phone.
2. `design/icon-map.json`, matched by `activity`, then package, then label. An entry with only
   `activity` matches just that activity (for example Simple settings inside
   `com.android.settings`). The build copies the map into the APK; edit it only in `design/`.
   A matched app shows the map's short label.
3. A guess from the app's role, which works on any phone: the default dialer and SMS app, camera
   (`STILL_IMAGE_CAMERA`), clock (`SHOW_ALARMS`), settings, and the `CATEGORY_APP_*` apps
   (calculator, contacts, messaging, gallery, music, maps, files, market, email, calendar,
   browser, weather, fitness); finally the developer's declared app category (audio, image, maps).
4. A generic pixel tile: the app's first letter in VT323 on a theme color.

Stock adaptive icons are never used, because they clash with the style.

#### Properties window (`✎ properties`)
Open it with `#` on the focused app, or by long-pressing a tile.

1. **Rename.** Empty means the app's own name. The keypad's OK or the keyboard's ✓ saves.
2. **Change icon.** A grid of the theme's icons: its hand-picked set, then the whole purchased
   pack from `assets/icons/<theme>-all`. If the other theme's pack has a file of the same name,
   that theme follows along.
3. **Reset to default.**
4. **App info** (Android's own app page).
5. **Uninstall** (the system's uninstall dialog, which asks first; needs
   `REQUEST_DELETE_PACKAGES`). It is greyed out, skipped by the D-pad and ignored by its number
   key for system apps that can't be removed (`FLAG_SYSTEM` without `FLAG_UPDATED_SYSTEM_APP`).

Back steps out. Overrides are saved in SharedPreferences (`k95_app_overrides`, keyed by activity).

**"+ My picture…"** is the first tile of the icon grid. It opens Android's photo picker (the same
one Photos uses; no permission needed).
- The picture is copied to private storage (`files/user-art/icon-<id>.png`), so it never depends
  on a URI that can expire.
- EXIF rotation is applied and the image is center-cropped to a square. It is shrunk with
  nearest-neighbour only when its short side is over 144 px. Small pixel art keeps its own size and
  is drawn without smoothing, so it stays crisp.
- It becomes the icon in **both** themes.
- The override stores it as `file:user-art/<name>.png` (`art/UserArt.kt`). `ArtAssets.open` reads
  that prefix from private storage, so every image composable accepts it like a bundled asset.
- Reset to default, or picking another picture, deletes the file.
- Works in the public build, since it doesn't use the paid asset packs.

### Stickers
Small pixel decorations on the windows and taskbar. They follow the Settings "Stickers" toggle and
slide with the page. Each theme has its own set, defined in `theme/K95Theme.kt`; all 24 stickers of
the pack are in `assets/deco`.

| Page | Cozy Camp | Retro Girly |
|---|---|---|
| Photos | goldfish folder, duck folder | sakura branch folder, bottle |
| Programs | stars folder (title bar), duck (right edge), plant (taskbar) | strawberry folder, cloud, butterfly folder |
| Widgets and Tools (top window, taskbar) | fox + carrot; frog folder + bee folder | clouds folder + bear folder; sakura folder + roses folder |

---

## Lock screen
See `design/reference/Lock.dc.html`. Off by default; enabled in Settings › **Lock screen**.

**The launcher does not replace Android's secure keyguard.** It draws a themed skin *over* the
keyguard, so the PIN and encryption remain Android's responsibility. The code lives in `lock/`.

### How it starts
- `LockActivity` (`showWhenLocked`, its own task, `singleInstance`) is started by `LockWatcher` on
  **`SCREEN_OFF`**, so it is already up when the lid opens (the lid only arrives as
  `SCREEN_OFF`/`SCREEN_ON`; see Keymap). `SCREEN_ON` also starts it if it is missing and Android is
  locked. It does not use `setTurnScreenOn`, which would wake the screen that was just turned off.
- Android 10+ blocks starting an activity from the background, so the feature needs **"Display over
  other apps"** (`SYSTEM_ALERT_WINDOW`). Turning the setting on opens that system page.
- The receiver is registered in `K95App` (the whole process). Notification access (below) keeps the
  process bound and restarts it after it is killed or updated.
- **Never over a call:** skipped while `AudioManager.mode` is in-call or ringtone (the proximity
  sensor turns the screen off during calls).

### Unlocking
- **OK · unlock** calls `requestDismissKeyguard()`. Android's own PIN pad appears, and the skin
  closes when it succeeds.
- **Any digit or `*`** opens Android's PIN pad directly and is consumed by it, so the PIN can simply
  be typed.
- The skin closes on `USER_PRESENT` (only when a PIN is set; with "Screen lock: None" that
  broadcast fires on every screen-on). It also closes when it regains focus while Android is
  unlocked, which is the signal that fires first on the AT-M140 once the PIN pad closes.
  (`addKeyguardLockedStateListener` is not usable: it needs a system-only permission.)
- Closing slides the skin up and away over Home (`res/anim/lock_exit.xml`, 240 ms).

### Layout
- Status strip (`♥ kawaii95`).
- `♥ lock.exe`: the Home clock window with the pet.
- `✉ inbox`: **per-app counts only, never message text.** `LockInbox` is a notification listener
  that counts only clearable, non-ongoing notifications per app, ignoring group summaries. Up to
  three rows, then "+ N more apps".
- A "welcome to kawaii95" log-on box.
- Flash and Camera squares.

### Keys
- OK activates the focused button (OK · unlock by default). ◀ ▶ move between Flash, OK and Camera.
- **Hold `#`** toggles the flashlight. (Hold `0` isn't used because digits go to the PIN pad.)
- Back and a short `#` do nothing.
- The physical Camera key still belongs to the OEM.
- The Camera square opens the camera's locked mode when a PIN is set (`STILL_IMAGE_CAMERA_SECURE`);
  without a PIN, the phone must be unlocked first.

### Permissions
Settings › Permissions lists **Lock screen** (draw over other apps) and **Lock inbox**
(Notification access).

---

## Settings

### Start menu (`✿ Start`)
1 Settings… · 2 Theme: *name* (quick switch) · 3 Credits · 4 Home app… · 5 ⬆ Update *x.y.z*
(only while a newer release is known; opens the release page in the browser)

**Credits** (`♥ credits.txt`) lists every asset pack and font with its creator and license terms,
from `credits/Credits.kt`. D-pad scrolls; Back or OK closes.

### `⚙ settings.exe`
One row per setting with its value on the right. Up/down moves, OK (or the row's number) changes
the setting or opens its pane, Back steps out. Changes apply immediately and are saved in
SharedPreferences (`k95`; see `settings/Settings.kt`).

| Setting | Behavior |
|---|---|
| Theme | Cozy Camp or Retro Girly |
| Wallpaper… | Thumbnails of the current theme's wallpapers, or "none" for dotted paper. Each theme remembers its own pick. See below for **My picture…** |
| Pages… | Checklist of Dial, Widgets, Tools and Photos. OK or 1–4 shows/hides one. Saved as `hidden_pages`. See Navigation › Hiding pages |
| Stickers | Decorations on/off |
| Pet… | Grid of the pets; only the focused one animates |
| Home tiles… | Pick a slot, then an app from the Programs list, or "default tile" |
| Lock screen | On/off. See Lock screen |
| Weather… | Off, a typed city, or my location |
| Units | °C / °F |
| Step goal | 3000–15000; ◀ ▶ or OK |
| Notes folder… | The folder the notes widget reads |
| Radio app… | The app the radio widget opens |
| Magnifier app… | The app the control panel's Zoom button opens |
| Permissions… | Step counter, brightness, silent mode, lock screen, lock inbox: shows each one's state; OK opens the system page |
| Key tester | Prints `keyCode` and `scanCode` for every key |
| Home app… | Set Kawaii 95 as the default Home app |
| Credits | See above |
| Updates | On/off, **on by default**. See below |

**Updates.** While on, the launcher asks GitHub for the latest release
(`api.github.com/repos/leeashlee/kawaii95-launcher/releases/latest`) when it comes to the front, at
most once a day. Nothing about the phone or the user is sent, and pre-releases are ignored. If the
release is newer than the installed version, a toast says so once and Start gets a `⬆ Update x.y.z`
row that opens the release page in the browser. Nothing is downloaded or installed by the launcher.
Off means no request at all and no row. Code: `update/UpdateChecker.kt`.

**Wallpaper › My picture…** (right after "none") opens the photo picker.
- The picture is copied to `files/user-art/wall-<id>.png`, center-cropped to the screen's shape
  (480×800 on the AT-M140, scaled by `ScreenScale` on other screens) without stretching, and
  shrunk to the screen size if larger. Smaller pixel art is kept and scaled up without smoothing.
- Saved as `file:user-art/<name>.png` in `wallpaper_camp` / `wallpaper_girly`. Home and the lock
  screen both use it.
- Choosing a theme wallpaper, another picture or "none" deletes the old file. After "none", the
  theme falls back to its default wallpaper.

---

## Keymap

Key codes recorded with the Settings › Key tester on the reference phone (ALT MIVE AT-M140).
The phone has **no soft keys**. The top row has Recents · Home · Back, and four shortcut keys
(Contacts, Messages, Camera, Star) sit around the round D-pad.

"Reaches app" means `dispatchKeyEvent` sees the key while the launcher is in front. Results were
the same with the stock launcher (`com.hnlens.simplemode`) and with Kawaii 95 as the default Home app.

| Physical key | keyCode | scanCode | Reaches app? | Notes / action |
|---|---|---|---|---|
| 1–9 | 8–16 (`KEYCODE_1`–`9`) | 2–10 | yes | Tile / slot |
| 0 | 7 (`KEYCODE_0`) | 11 | yes | |
| `*` | 17 (`STAR`) | 522 | yes | Free |
| `#` | 18 (`POUND`) | 523 | yes | Add / assign / menu |
| D-pad up/down/left/right | 19 / 20 / 21 / 22 | 103 / 108 / 105 / 106 | yes | Focus; left/right on edges changes page |
| OK (D-pad center) | 66 (`ENTER`) | 28 | yes | Activate. Sent as `ENTER`, not `DPAD_CENTER` |
| 지움\|취소 (clear/cancel) | 67 (`DEL`) | 14 | yes | Free |
| Back (top right) | 4 (`BACK`) | 158 | yes | See Navigation. A long press arrives as repeats with `FLAG_LONG_PRESS` at ~400 ms |
| Home (top center) | 3 (`HOME`) | 172 | **no** (system) | Arrives as `onNewIntent` with `CATEGORY_HOME` once Kawaii 95 is the default launcher |
| Recents (top left) | 187 (`APP_SWITCH`) | 580 | **no** (system) | Opens `com.hnlens.launcher3` Recents |
| Contacts (person) | 131 (`F1`) | 59 | yes, **but** | OEM policy also opens `com.hnlens.contacts` on key-up |
| Messages (envelope) | 132 (`F2`) | 60 | yes, **but** | OEM policy also opens `com.android.mms` |
| Camera | 27 (`CAMERA`) | 212 | yes, **but** | OEM policy also opens `com.hnlens.camera` |
| Star | 133 (`F3`) | 61 | yes, **but** | OEM opens its shortcut-key editor (`simplemode/.ui.shortcutbutton.ShortcutEditActivity`) |
| Call (green) | 5 (`CALL`) | 169 | DOWN only | OEM policy (`LsApiSys.callKeyProcessing`) opens the dialer from `interceptKeyBeforeQueueing`, always; the app's key-up arrives `CANCELED` |
| End (red) | not seen (kernel `KEY_POWER`, so `POWER` = 26) | 116 | **no** (system) | A short press goes to the default Home app (screen stays on) |
| Side key | 134 (`F4`) | 62 | yes, **but** | OEM opens `simplemode/.ui.home.SwitchModeActivity`; the mode switch **resets the default Home app to `com.hnlens.simplemode`** |
| Volume up / down | 24 / 25 | 115 / 114 | yes | Left to the system (not consumed) |
| Lid close / open | `KEY_SLEEP` / `KEY_WAKEUP` in the kernel | n/a | **no** | System only. The app sees just `SCREEN_OFF`/`SCREEN_ON` and `onStop`/`onStart`. No configuration change |

Consequences:
- OK is **ENTER (66)**; `DPAD_CENTER` is accepted too.
- Contacts, Messages, Camera, Star, Call and the side key are effectively **system shortcuts**. The
  OEM window manager (`HLS_LsPhoneWindowManager`) launches its app even if the launcher consumes the
  key, so the launcher binds no actions to them.
- The side key takes the Home role away from Kawaii 95. Avoid it while testing, or pick Kawaii 95 as
  the Home app again afterwards.
- The phone also ships `com.android.fmradio` / `com.hnlens.fmradio` (used by the radio widget) and
  `com.hnlens.magnifying` (used by the Zoom toggle).

### Other phones
The launcher runs on Android 5.0 and newer (see README › Other phones). Testers can send a key log
from Settings › Key tester (hold Back or tap Share): it contains the phone model, Android version,
screen and every key pressed. Each reported phone is recorded below with any key that isn't a
standard keycode. Per-model handling is added only when a report shows a gap.

| Phone | Android | Screen | Notes |
|---|---|---|---|
| ALT MIVE AT-M140 | 14 | 480 × 800 | Reference phone; see above |

---

## Out of scope
- Anything in the launcher itself that needs root.
- Android 4.4 and older (for example LG Wine Smart, Ice Cream Smart): Jetpack Compose requires 5.0.

---

## Outer screen
The outer screen belongs to the system app `com.hnlens.app.subdisplay` (Aux Screen) and is drawn on
a **virtual display** (id 2, 284×240, 220 dpi). The launcher app can't reach it.

On a rooted phone, a Magisk module in `subdisplay/` provides the design. It contains two resource
overlays (Cozy Camp and Retro Girly) that replace the app's whole `activity_main` layout, while the
OEM code keeps handling all behavior. The theme can be switched with Magisk's Action button and is
re-applied after reboot. Build, install and linking instructions are in `subdisplay/README.md`.

Status:
- **Done:** idle screen (clock at 86 px plus pet), charging screen and music screen, in both themes.
- **Not yet styled:** call, missed call, SMS, radio and alarm/timer screens.
