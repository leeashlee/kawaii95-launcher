# Kawaii95 outer screen (Magisk module)

Re-skins the Style Folder 2 outer screen (`com.hnlens.app.subdisplay`, 284×240) to match
`design/reference/SubScreen.dc.html`. It has two resource overlays, **Cozy Camp** and **Retro Girly**.

What each overlay replaces:
- **The whole outer-screen layout** (`activity_main`):
  - a frame with a beveled window and a mini Win95 title bar on every screen: heart icon, the date
    (DotGothic16) as the title, and pixel minimise/maximise/close buttons;
  - a 96 px pixel pet in a box on its own line, with the VT323 clock centred under it;
  - a bottom strip with the status icons.
- **Every OEM mode screen** (incoming call, missed calls, SMS, music, radio, alarm, timer, steps,
  charging): kept, restyled with the theme colours and the pixel fonts (numbers bigger, labels smaller, so a
  count reads before its label).
- **Music, iPod style**: an art box (the player's icon, or the cover with the hook) beside title and artist. The
  time row (`1:23 [=====   ] -2:10`) stays hidden unless the hook below is on.
- **App and status icons**: replaced with icon-pack pictures. Camp uses Cozy Bakery and the
  Lucid heart; girly uses Retro Girly at its native 16/24/32 px sizes.
- **Status glyphs** (battery and charging levels, SIM bars, mute, vibrate, airplane, recorder,
  charging, emergency message): our own pixel art in the style of the launcher's status bar
  (`glyphs.py`), not the OEM's vectors.

All behaviour stays the OEM app's own code. The overlay changes resources only.

What the overlay alone can't change: caller, song and sender names. They use the OEM's
`SimpleMarqueeView`, which always draws with the system font. Song position and length: the OEM
app never reads them. The optional hook fixes both. Also, idle mode has no unread *count* or battery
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

Output: `subdisplay/out/kawaii95-subdisplay-magisk.zip`. Don't publish it: its Camp icons are
from the personal-use Cozy Bakery pack.

### Public build
```
python3 subdisplay/build.py --public
```
Output: `subdisplay/out/public/kawaii95-subdisplay-magisk-public.zip`, the one to share. Its
only difference from the full build: **Camp icons** come from `art-public/` (the launcher's public
tiles, made from the CC0 Lucid glyphs), not from Cozy Bakery, which is personal use only (see
`ASSET-LICENSES.md`). Retro Girly, the status glyphs, the pet and the fonts are the same in both. The layout is still generated from
the OEM's `activity_main`: it must keep every bound view's id, tag and class for the OEM code to
work, and it carries the OEM's short English labels ("Missed Call", "Low battery"…). Building
still needs the OEM APK and its jadx output, as above.

How it links (learned on the phone, see `targetres.py`): Android loads an overlay as its own
package and rewrites every reference inside it. A reference reaches the OEM's resource only when
the overlay's `android:resourcesMap` maps it **by reference**, so the build declares every OEM id
and attr the layout uses and lists it there. OEM strings are inlined (English). The ids R8
stripped from the OEM table become our own `k95_h7f......` ids (the code never looks them up).
`layout.py` turns the OEM layout into ours and checks that every bound view (tag or id) survives
with its class. Overlays only take effect when preinstalled, so testing = module install + reboot.

Keep `subdisplay/k95-overlay.jks` (git-ignored) so rebuilt overlays keep the same signature.

## Optional hook: song time, album art, pixel font (`hook/`)
A small LSPosed module, `com.kawaii95.subdisplay.hook`, which the Magisk zip installs as a system app.
It does nothing until LSPosed enables it. Inside the outer-screen app it:
- follows the media session the OEM code already reads, and fills the time row and progress bar
  once a second while a song plays;
- swaps the player icon for the song's album art, cut to 32 px and doubled so it looks like pixel art;
- gives every `SimpleMarqueeView` (song, caller and sender names) the overlay's DotGothic16.

It hooks by type, not by the OEM's obfuscated names, and wraps every hook, so if an OEM update
changes things it logs `k95:` in the LSPosed log and leaves the screen stock.
`build.py` compiles it with javac + d8 against `hook/stubs/` (compile-only copies of the Xposed API
82 signatures), so it needs no Gradle and no download.

Setup, once:
1. Magisk → Settings → turn on **Zygisk** → reboot.
2. Install LSPosed (the Zygisk build) as a Magisk module → reboot.
3. LSPosed → Modules → **Kawaii95 outer screen music** → enable it, tick *outer screen app*
   (`com.hnlens.app.subdisplay`, listed as "Aux Screen"), Apply. Then reboot, or restart the app:
   it is persistent, so `am force-stop` leaves it running; kill it instead:
   `adb shell "su -c 'kill \$(pidof com.hnlens.app.subdisplay)'"`. A song that was already playing
   shows up once you pause and resume it.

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
