# Kawaii95 outer screen (Magisk module)

Re-skins the Style Folder 2 outer screen (`com.hnlens.app.subdisplay`, 284×240) to match
`design/reference/SubScreen.dc.html`. It has two resource overlays, **Cozy Camp** and **Retro Girly**.

What each overlay replaces:
- **The whole outer-screen layout** (`activity_main`):
  - a frame with a beveled window and a title bar, with the date (DotGothic16) at its right;
  - a 96 px pixel pet in a box on its own line, with the VT323 clock centred under it;
  - a bottom strip with the status icons.
- **Every OEM mode screen** (incoming call, missed calls, SMS, music, radio, alarm, timer, steps,
  charging): kept, restyled with the theme colours and the pixel fonts (numbers bigger, labels smaller, so a
  count reads before its label).
- **App and status icons**: replaced with icon-pack pictures. Camp uses Cozy Bakery and PIXEL
  ICONS; girly uses Retro Girly at its native 16/24/32 px sizes. The battery, SIM and sound glyphs
  stay the OEM's vectors, recoloured.

All behaviour stays the OEM app's own code. The overlay changes resources only.

What it can't change: caller, song and sender names. They use the OEM's `SimpleMarqueeView`,
which always draws with the system font. Also, idle mode has no unread *count* or battery
*percentage* to show, so the bottom strip shows the OEM's unread-mail and battery icons.

## Build
```
source scripts/env.sh
python3 subdisplay/build.py        # needs Pillow; Android build-tools 34
```
Inputs. None of these are committed: they are OEM files and paid packs.
- `subdisplay/target/ls_app_subdisplay.apk`: pull it from the phone (`adb shell pm path
  com.hnlens.app.subdisplay`). `../ls_app_subdisplay.apk` also works.
- `../decompiled/`: jadx output of that APK (layout + vector drawables).
- `assets/`: the launcher's imported packs, plus the Retro Girly pack folders in `~/Documents`
  (or set `K95_RETRO`).

Output: `subdisplay/out/kawaii95-subdisplay-magisk.zip`. Don't publish it: it contains the
paid-pack icons and pets.

How it links (learned on the phone, see `targetres.py`): Android loads an overlay as its own
package and rewrites every reference inside it. A reference reaches the OEM's resource only when
the overlay's `android:resourcesMap` maps it **by reference**, so the build declares every OEM id
and attr the layout uses and lists it there. OEM strings are inlined (English). The ids R8
stripped from the OEM table become our own `k95_h7f......` ids (the code never looks them up).
`layout.py` turns the OEM layout into ours and checks that every bound view (tag or id) survives
with its class. Overlays only take effect when preinstalled, so testing = module install + reboot.

Keep `subdisplay/k95-overlay.jks` (git-ignored) so rebuilt overlays keep the same signature.

## Install
```
adb push subdisplay/out/kawaii95-subdisplay-magisk.zip /sdcard/Download/
```
In Magisk: Modules → Install from storage → pick the zip → Reboot.
- It starts on Cozy Camp. Magisk → Modules → **Action** on this module switches themes.
- Shell: `adb shell su -c "sh /data/adb/modules/kawaii95_subdisplay/apply.sh girly"`
- Check: `adb shell cmd overlay list com.hnlens.app.subdisplay`

## If something looks wrong
- Turn the overlay off: `adb shell su -c "cmd overlay disable com.kawaii95.subdisplay.camp"`
  (or `.girly`), then `am force-stop com.hnlens.app.subdisplay`.
- Remove the module in Magisk and reboot. The stock outer screen comes back.
- If the module is broken, it can only crash the outer-screen app, not the phone. Last resort:
  hold Vol-Down while booting for Magisk safe mode, which turns off all modules.
