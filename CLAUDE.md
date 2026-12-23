# Kawaii 95 Launcher: brief for Claude Code

A custom Android **home screen (launcher) app** for a keypad flip phone, styled like
Windows 95 crossed with a Nintendo DS menu: pixel fonts, beveled windows and kawaii art.
It comes in two themes: **Cozy Camp** (sage and peach) and **Retro Girly** (pink and lilac).

The owner (AshLee) is a game developer and designer. She works in Godot normally, so
explain Android-specific steps briefly when you hit them. She values **open source,
privacy and user freedom**: no analytics, no Google Play Services, no network calls
except where a feature clearly needs one (weather, the update notice), and each one has to be easy to turn off.

Read `SPEC.md` for the full feature spec, and `design/tokens.json` for colors and fonts.
The visual reference is in `design/reference/*.dc.html` (HTML mockups; read them as a
visual spec, not as code to port). The live canvas is here:
https://claude.ai/artifact/KZ9jUSvYNqZaSmAfapsoPa

## Target device (verified with adb)
| | |
|---|---|
| Phone | ALT MIVE Style Folder 2 (model `AT-M140`) |
| SoC | MediaTek Helio G36 (MT6765), 64-bit kernel (GKI 5.10) |
| Android | **14** (API 34), **32-bit userspace only** (`armeabi-v7a`) |
| RAM | 3 GB |
| Inner screen | **480 × 800 px, density 220** (1 dp = 1.375 px) |
| Outer screen | 284 × 240, a *private* system display, **not reachable by this app** |
| Input | Physical T9 keypad + D-pad + call/end keys, plus a touchscreen |
| Root | Rooted with Magisk + Zygisk + Vector (LSPosed fork), for the optional modules in `subdisplay/` (outer screen) and `systembar/` (status bar). **The launcher itself must still work without root.** |

Consequences:
- Build for `armeabi-v7a` if you add native code (avoid native code if you can).
- Keep it light: 3 GB RAM, slow SoC. No heavy animation libraries.
- **The designs are in real screen pixels (480×800).** Size everything with the helpers in
  `util/Px.kt`, never raw `.dp`:
  - `Int.px` for layout and `Int.pxSp` for text. Both scale smoothly by `ScreenScale.ui` (screen width ÷ 480).
  - `Int.dpx` inside Canvas/drawBehind. It rounds thin lines (≤ 4 px) to whole pixels.
  - Pixel art (`PixelAssetImage`, `PixelGif`, `PixelGrid`, `artPx`) scales only by whole
    numbers (`ScreenScale.artScale`) and sits centred in its box.
  - On the AT-M140, ui = 1, so 1 design px = 1 screen px.
  - Pixel art must use nearest-neighbour scaling (`FilterQuality.None` in Compose).
- **Short screens** (`ScreenScale.compact`, under 720 design px tall, e.g. 480×640) use
  `K95Size.Compact`. Check 480×640 and 540×960 too after layout changes: `adb shell wm size 540x960`
  on the K95_480x800 emulator, then `wm size reset`.
- **Long screens** (`ScreenScale.tall`, 900+ design px after Top space, e.g. 540×1168): Programs
  draws icons at 2× and Dial's boxes at 1.5×. Check 540×1168 too. `components/SafeArea.kt` keeps pages clear of a camera hole;
  with Top space 56+ the status strip wraps around a camera pill (`ScreenScale.pillBar`).
- **Touch-only phones** (`Keypad.present` false): no focus highlight; write hints with `Keypad.hint(keys, touch)`.

### Other phones (Android 5.0+, minSdk 21)
The app also targets older flip phones and Japanese keitai (see README › Other phones). One APK for all:
- Code that needs a newer Android goes behind `Build.VERSION.SDK_INT` checks or the helpers in
  `util/Compat.kt` (`service<T>()`, `atLeastM`, `canWriteSettings()`…), so the AT-M140 keeps its paths.
- Run `./gradlew :app:lintFullDebug` and keep **NewApi** at zero.
- **Don't bump Compose/AndroidX to a release whose minSdk is above 21.** Many 2025+ releases need 23.

## Tech choices (suggested, open to discussion)
- Kotlin + Jetpack Compose, single-activity, `minSdk 21`, `targetSdk 34`.
- Declare the HOME intent filter so it can be set as the default launcher.
- Settings and speed dial live in SharedPreferences.
- Animated GIF pets: decoded once with `android.graphics.Movie` into frames (`AssetGifs`);
  `AnimatedImageDrawable` stalled in the background. No Glide/Coil.
- Fonts (all SIL OFL, from Google Fonts): **Pixelify Sans** (titles), **DotGothic16**
  (body, has Japanese glyphs), **VT323** (every number: clocks, counts, keypad digits).
  Download them into `app/src/main/res/font/`.

## Work in milestones and test on the device after each one
Build with Gradle from the command line, install with `adb install -r`.
The phone is connected over USB with debugging enabled.

1. **M0, scaffold + key tester.** An empty Compose app with the HOME intent filter, plus a
   debug screen that prints `keyCode` and `scanCode` for every key press. **Do this
   first**: the keypad's exact keycodes are unknown (soft keys, call/end, `*`, `#`,
   the flip lid). Record what you find in `SPEC.md` › Keymap.
2. **M1, Home page.** Clock window with pet, 9-tile grid, taskbar, keys 1–9 launch tiles,
   D-pad focus, both themes.
3. **M2, Programs page.** All installed launchable apps, 9 per page, icon mapping
   from `design/icon-map.json` with a generic fallback.
4. **M3, Dial page.** 99 speed-dial slots.
5. **M4, Widgets page.**
6. **M5, Photos page.**
7. **M6, Settings + theme switcher + polish.**

## Asset licensing: read before any git push
Some assets are paid packs that **must not be redistributed**. Keep `assets/` out of any
public repo (`.gitignore` already does this). See `ASSET-LICENSES.md`.
