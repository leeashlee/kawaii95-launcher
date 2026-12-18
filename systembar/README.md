# Kawaii95 status bar (LSPosed + Magisk module)

Gives the phone's own status bar (SystemUI, on every app and the lock screen) the look of the
launcher's status strip (`app/.../status/StatusStrip.kt`):

- **The bar:** a raised Win95 strip in the theme colours (border 2, bevel 2).
- **The clock:** VT323.
- **The tray:** a sunken box on the right, drawn by our own code (`TrayView.java`):
  - headphones, vibrate or mute;
  - alarm, do-not-disturb, airplane;
  - signal bars, with an x when there's no SIM or no service;
  - Wi-Fi;
  - the pixel battery (charging and low colours) and the VT323 percentage.
- **Bluetooth, location, hotspot, cast, screen recording, data saver, FM radio:** our pixel
  glyphs (`Glyphs.java`), drawn by the tray like the rest. SystemUI still decides when each one
  shows; the hook passes its answer to the tray.
- **Rare status icons** (rotate, camera/mic in use, sensors off, `embms`, `screentouch`) and
  **notification icons:** SystemUI's own shapes, inside the box, always tinted in the theme ink,
  because the bar is light whatever app is in front.

The tray's glyphs come from the launcher (`StatusStrip.kt`) and the outer screen
(`subdisplay/glyphs.py`). Headphones is new, in the same style.

Themes: **Cozy Camp** and **Retro Girly**, switched live; **off** gives the stock bar.
Nothing comes from a paid pack (the art is code, VT323 is SIL OFL), so the zip can be shared.

## How it works
Only an LSPosed hook (`hook/src/`): no resource overlay, so testing needs no reboot.
Inside `com.android.systemui` it:
- waits for SystemUI's `Application`, then hooks with its class loader. On this OEM build
  SystemUI's classes are not on `lp.classLoader` at load time.
- `PhoneStatusBarView.onFinishInflate`: sets the bar background, styles the clock, and adds the tray
  to `system_icons`;
- `KeyguardStatusBarView.onFinishInflate`: adds the tray on the lock screen too;
- hides the stock battery view. It stays in the layout, because Dagger looks it up by id later:
  removing it crashed SystemUI. A `View.setVisibility` hook keeps it hidden, because
  `BatteryMeterViewController` shows it again;
- `isIconVisible` on the status icon views returns false for the slots the tray draws
  (`alarm_clock zen volume mute headset airplane wifi mobile` and the `Glyphs` slots), but only
  inside containers next to a tray, so the pulled-down shade keeps its icons. For the `Glyphs`
  slots it first hands SystemUI's real answer to the tray. Swapping the drawable inside
  SystemUI's own icon view didn't work: its drawing and animations sometimes left our glyph
  invisible;
- the `system_icons` row gets the sunken `TrayBox` background, so stock and pixel icons share one tray;
- `DarkIconDispatcherImpl`: the icon tint is always the theme ink.

Every hook is wrapped, so a failure logs `k95bar:` and leaves that part stock.
**Crash-loop guard:** if SystemUI starts 4 times in a minute, the hook sets the theme to `off` by
itself, so a bad build can't leave the phone without a status bar.

The theme is stored in `Settings.Global` `kawaii95_systembar` (`camp`, `girly` or `off`).

## Build
```
source scripts/env.sh
python3 systembar/build.py
```
Out: `systembar/out/Kawaii95Bar.apk` (the LSPosed module) and
`systembar/out/kawaii95-systembar-magisk.zip` (installs that APK as a system app, plus the Action
button). It uses javac + d8 with the Xposed API stubs in `subdisplay/hook/stubs`, so it needs no
Gradle. Keep `systembar/k95-systembar.jks` (git-ignored) so updates install over the old APK.

## Install
Needs Magisk with Zygisk and LSPosed (Vector), the same as the outer-screen hook.
1. Magisk → Modules → Install from storage → `kawaii95-systembar-magisk.zip` → reboot.
2. LSPosed → Modules → **Kawaii95 status bar** → enable, tick **System UI** (turn on
   "show system apps" if it isn't listed) → restart SystemUI or reboot.
3. Magisk → Modules → **Action** cycles Camp → Girly → off.

From the computer:
```
adb shell settings put global kawaii95_systembar girly   # camp | girly: live
adb shell settings put global kawaii95_systembar off     # then restart SystemUI:
adb shell "su -c 'kill \$(pidof com.android.systemui)'"
```

### Quick test loop (no reboot)
```
adb install --no-incremental -r systembar/out/Kawaii95Bar.apk
adb shell "su -c 'kill \$(pidof com.android.systemui)'"
```
- Use `--no-incremental`. With an incremental install LSPosed can't find the APK's path
  ("Failed to find path" in its log) and the module never loads.
- Don't use `pkill -f com.android.systemui` inside `su -c`: it matches its own shell and
  kills that instead.
- Logs: `adb logcat | grep k95bar`.

## If something looks wrong
- `adb shell settings put global kawaii95_systembar off`, then restart SystemUI. You get the
  stock bar.
- Or untick System UI in LSPosed, or remove the module in Magisk.
- Last resort: hold Vol-Down while booting for Magisk safe mode, which turns off all modules.
