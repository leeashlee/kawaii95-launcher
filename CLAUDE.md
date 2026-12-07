# Kawaii 95 Launcher: brief for Claude Code

A custom Android **home screen (launcher) app** for a keypad flip phone, styled like
Windows 95 crossed with a Nintendo DS menu: pixel fonts, beveled windows and kawaii art.
It comes in two themes: **Cozy Camp** (sage and peach) and **Retro Girly** (pink and lilac).

The owner (AshLee) is a game developer and designer. She works in Godot normally, so
explain Android-specific steps briefly when you hit them. She values **open source,
privacy and user freedom**: no analytics, no Google Play Services, no network calls
except where a feature clearly needs one (weather), and that one has to be easy to turn off.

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
| Root | **Not rooted.** The launcher must work without root. |

Consequences:
- Build for `armeabi-v7a` if you add native code (avoid native code if you can).
- Keep it light: 3 GB RAM, slow SoC. No heavy animation libraries.
- **The designs are in real screen pixels (480×800).** Convert px→dp with the device
  density (`px / 1.375`), or use a small helper such as `Int.px: Dp`, so the pixel art lands
  on whole pixels. Pixel art must use nearest-neighbour scaling (`FilterQuality.None`
  in Compose).

## Tech choices (suggested, open to discussion)
- Kotlin + Jetpack Compose, single-activity, `minSdk 29`, `targetSdk 34`.
- Declare the HOME intent filter so it can be set as the default launcher.
- Store settings with DataStore. Store speed dial with Room or a JSON file.
- Animated GIF pets: `ImageDecoder` + `AnimatedImageDrawable` (API 28+), no Glide/Coil needed.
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
