# ✿ Kawaii 95 Launcher

An Android home screen for keypad flip phones. It looks like Windows 95 crossed with a
Nintendo DS menu, with pixel fonts, beveled windows, little pets and stickers.

There are two themes, **Cozy Camp** (sage and peach) and **Retro Girly** (pink and lilac).
Everything works from the keypad and D-pad, and touch works as well.

It was built for the ALT MIVE Style Folder 2 (`AT-M140`, Android 14, 480 × 800), and runs on
**Android 5.0 and newer**, so older flip phones and Japanese keitai work too.

## Other phones

The layout scales with the screen width, and the pixel art grows only in whole steps so it
stays crisp. Short screens such as 480 × 640 get a compact Home. Only the AT-M140 has been
tested on real hardware; the other sizes were checked on an emulator.

| Phones (examples) | Android | Screen | Status |
|---|---|---|---|
| ALT MIVE AT-M140 / AT-M120, Aroot A1 Pro | 12–14 | 480 × 800 | AT-M140 tested |
| Kyocera Digno Keitai 3/4, KYF42/44; Sharp Aquos Keitai 3/4, SH-02L; Fujitsu Arrows F-03L | 8.1–10 | 480 × 854 | should work |
| CAT S22 | 11 | 480 × 640 | should work (compact layout) |
| Samsung Galaxy Folder 2, LG X100S | 6–7.1 | 480 × 800 | should work |
| Sharp Aquos 501SH / 601SH / SH-01J, Kyocera KYF35/39, Samsung Galaxy Folder 1 | 5.1 | 540 × 960, 480 × 854 | should work |
| LG Wine Smart, LG Ice Cream Smart | 4.4 | | **not supported** (too old for Jetpack Compose) |

On Android 5:
- The flashlight button says "No flashlight" (the torch API needs Android 6).
- There's no Do Not Disturb icon.
- Phones without Google Play need the APK installed by `adb install` or a file manager.

If you try it on another phone, please send a key log: `Start › Settings… › Key tester`, press
every key once, then **hold BACK** (or tap **Share**). It shares the phone model, Android
version, screen size and the key codes through an app you pick.

## Screenshots

**Cozy Camp**

<p>
  <img src="docs/screenshots/camp-home.png" width="200" alt="Cozy Camp: Home page with the clock, pet and app tiles">
  <img src="docs/screenshots/camp-widgets.png" width="200" alt="Cozy Camp: Widgets page with weather, steps and radio">
  <img src="docs/screenshots/camp-photos.png" width="200" alt="Cozy Camp: Photos page with three photo frames">
  <img src="docs/screenshots/camp-programs.png" width="200" alt="Cozy Camp: Programs page listing apps">
</p>

**Retro Girly**

<p>
  <img src="docs/screenshots/girly-home.png" width="200" alt="Retro Girly: Home page">
  <img src="docs/screenshots/girly-widgets.png" width="200" alt="Retro Girly: Widgets page">
  <img src="docs/screenshots/girly-photos.png" width="200" alt="Retro Girly: Photos page">
  <img src="docs/screenshots/girly-programs.png" width="200" alt="Retro Girly: Programs page">
</p>

**Lock Screen and Other Screens**
<p>
  <img src="docs/screenshots/camp-start.png" width="200" alt="The Start menu with Settings, theme switch, Credits and Home app">
  <img src="docs/screenshots/camp-lock.png" width="200" alt="The lock screen skin: lock.exe clock with the pet, inbox, and the welcome log-on box">
  <img src="docs/screenshots/girly-lock.png" width="200" alt="The lock screen skin in Retro Girly">
</p>

Screenshots are from the phone itself (480 × 800), running the **full build** with every
purchased pack. That art is not part of this repo (see below).

### The downloadable APK (public build)

This is what the APK on the [Releases](https://github.com/leeashlee/kawaii95-launcher/releases) page
looks like. Cozy Camp has pixel tiles made from the CC0 Lucid icons and a gingham wallpaper, and
there are no stickers. Retro Girly, the pets and the weather icons are the same as above.

<p>
  <img src="docs/screenshots/public-camp-home.png" width="200" alt="Public build, Cozy Camp: Home with Lucid pixel tiles on a sage gingham wallpaper">
  <img src="docs/screenshots/public-camp-widgets.png" width="200" alt="Public build, Cozy Camp: Widgets with the weather">
  <img src="docs/screenshots/public-camp-programs.png" width="200" alt="Public build, Cozy Camp: Programs">
</p>

These were taken on an emulated 480 × 800 phone with nothing set up but a weather city, so the
step counter is empty and the photo frames show the theme pictures.

## Pages

`Home · Widgets · Tools · Photos · Programs`. Move between them with the D-pad on the edges,
or by swiping. The pages go round in a ring, so Programs is one press left of Home.

| Page | What's on it |
|---|---|
| **Home** | Clock window with an animated pet, a 3 × 3 grid of app tiles (keys **1–9** launch them), and a taskbar with a Start menu |
| **Widgets** | Weather (a typed city or your own location, and it can be turned off), a step counter with a walking cat, and a radio |
| **Tools** | Notes (a folder of text files you pick) and a control panel with flashlight, magnifier, sound mode and brightness buttons |
| **Photos** | Photo frames that flip through your favourites, a photo folder, and theme pictures. Frames can be moved onto Widgets or Tools |
| **Programs** | Every installed app, 9 per page, drawn with pixel icons. You can rename apps and change their icons |

**Settings** (`✿ Start › Settings…`) covers the theme, wallpaper, stickers, pet, Home tiles,
weather, units, step goal, notes folder, photos and permissions. It also has a key tester.

## Privacy

- No analytics, no ads, no Google Play Services.
- The only network call is the weather, and you can turn it off in Settings.
- Photos are read only when you pick them yourself, through Android's photo picker or a folder
  you choose. Notes work the same way.

## Building

You need JDK 21 and the Android SDK (API 34).

```bash
source scripts/env.sh        # sets JAVA_HOME / ANDROID_HOME (edit the paths for your machine)
./gradlew :app:assembleFullRelease
adb install -r app/build/outputs/apk/full/release/app-full-release.apk
```

Then press the Home key and pick **Kawaii 95** as the default home app. You can also do this
later from `Start › Home app…`.

The release build is signed with the debug key, so it installs over a debug build.
Measure performance on the release build, using `scripts/measure.sh`.

### Two builds: full and public

The two builds differ only in which art they pack in:

| Build | Command | What's in it |
|---|---|---|
| **full** | `./gradlew :app:assembleFullRelease` | Everything in `assets/`. For your own phone only: never share this APK |
| **public** | `./gradlew :app:assemblePublicRelease` | Only art whose license allows shipping it in an app. This is the one to release |

In the public build, Cozy Camp uses pixel tiles made from the CC0 *Lucid Icons* and gingham
wallpapers, instead of the personal-use Cozy Bakery pack, and it has no stickers. Retro Girly,
the pets and both weather packs are the same as in the full build. Retro Girly's full icon set (for
the icon picker) is packed encrypted, so it works in the app but can't simply be unzipped from the
APK. The key is made on the first build in `art-key.properties` (gitignored, never commit it).
`app/build.gradle.kts` (`publicArt`) lists what is left out or encrypted, and why.

### Signing

Android only installs an update if it is signed with the same key as the version already on
the phone. The public build therefore needs its own release key, kept safe forever. The full
build stays on the debug key.

1. Make the key once, outside the repo. `keytool` asks for a password; pick a strong one and
   save it in your password manager. The certificate inside every APK shows the `-dname` text,
   so it uses the app's name and not yours.
   ```bash
   mkdir -p ~/keys && keytool -genkeypair -v -keystore ~/keys/kawaii95-release.jks -storetype PKCS12 -alias kawaii95 -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Kawaii 95"
   ```
2. Create `keystore.properties` at the repo root. It is gitignored: never commit it.
   ```properties
   storeFile=~/keys/kawaii95-release.jks
   keyAlias=kawaii95
   storePassword=<your password>
   ```
3. Back up `kawaii95-release.jks` and the password somewhere other than this computer. If either
   is lost, people with the app can't update it without uninstalling it first.

`./gradlew :app:assemblePublicRelease` then signs with that key. Without `keystore.properties`,
the public build falls back to the debug key.

Because the two builds use different keys, the public APK won't install over the full one.
To try the public build on your own phone, uninstall the full build first. Uninstalling removes
the launcher's settings and speed dial.

### The art isn't in this repo

The icons, wallpapers, pets, stickers and weather icons come from purchased packs that can't be
redistributed, so `assets/` is listed in `.gitignore`. Both builds need it. Before building, put
your own copy at the repo root. The `scripts/Import*.java` and `scripts/import-theme-pictures.sh`
scripts rebuild it from the original pack folders.

`art-public/` *is* in the repo. It holds the public build's Cozy Camp tiles and wallpapers, all
made from CC0 art by `scripts/MakePublicArt.java`.

[ASSET-LICENSES.md](ASSET-LICENSES.md) lists every pack, its license, and which folder it
goes in. If there is no app icon, the build uses a plain pixel-heart icon instead.

The fonts are included. They are Pixelify Sans, DotGothic16 and VT323, all under the SIL Open
Font License (see `licenses/fonts`).

## Project layout

```
app/src/main/java/app/kawaii95/launcher/
  LauncherState.kt   pages, focus and keys
  home/  widgets/  photos/  programs/  settings/  status/  credits/
  components/        Win95 windows, bevels, pixel images
  theme/             the two themes (colors, fonts, art)
design/              tokens.json, icon-map.json, HTML mockups in reference/
scripts/             asset importers, env.sh, measure.sh
SPEC.md              full feature spec and the measured keymap
```

## How it was made (AI disclosure)

Most of the code in this repo was written by **Claude** (Anthropic's AI model), working
through Claude Code. I directed the work, made every design decision, and tested each change
on the phone. Read the code knowing that an AI wrote it: it was reviewed and used daily on a
real phone, but it was not written by hand line by line.

**What I did**

- Came up with the idea, the look and the feature list (`SPEC.md`).
- Designed both themes: colors and fonts (`design/tokens.json`), the HTML mockups in
  `design/reference/`, and the icon mapping (`design/icon-map.json`).
- Picked and bought the art packs, and chose which art goes where.
- Tested every milestone on the AT-M140, reported bugs, and asked for changes until it felt right.
- Took the screenshots and decided what goes in the repo and under which license.

**What Claude did**

- Wrote the Kotlin / Jetpack Compose app from the spec and mockups: pages, keypad and D-pad
  handling, widgets, settings, the lock screen skin.
- Wrote the asset import scripts in `scripts/` and the build and measuring scripts.
- Wrote the outer-screen Magisk module and LSPosed hook in `subdisplay/`.
- Built and installed it over `adb`, measured the keypad's keycodes, and fixed what came up.
- Drafted docs such as this README, which I edited.

Claude made none of the art, apart from the plain pixel-heart fallback icon (a small vector
file written as code). Everything else comes from the packs credited below. Some sellers say
their packs were made with AI tools: *Skyward Forecast* is AI-generated, *Cute Weather Icons* is
marked AI-assisted, and the *Retro Girly* wallpapers are upscaled from generated originals.

## Credits

The art comes from these packs, which I bought. If you like the look, please support the artists
and buy your own copy:

| Pack | Used for |
|---|---|
| [Cozy Bakery pixel app icon pack](https://www.etsy.com/uk/listing/4621324550/cozy-bakery-pixel-app-icon-pack-300) (Meloura Studio) | Cozy Camp icons, wallpaper and theme pictures |
| [Retro Girly desktop icons](https://www.etsy.com/uk/listing/4599571159/retro-girly-desktop-icons-150-png) | Retro Girly icons, wallpaper, theme pictures and the app icon |
| [Pixel icon set: cute kawaii pixel art](https://www.etsy.com/uk/listing/4445796244/pixel-icon-set-cute-kawaii-pixel-art) | Stickers (decorations) |
| [Pixel Art Pets & Animations Pack](https://kibyra.itch.io/pixel-art-pets-animations-pack) (Kibyra) | The animated pets |
| [Skyward Forecast](https://rexial.itch.io/skyward-forecast) | Cozy Camp weather icons |
| [Cute Weather Icons](https://lucco-2912.itch.io/cute-weather-icons) (LUCCO2912) | Retro Girly weather icons |

Everything else is free: the *Lucid Icons* by Midhil M (CC0), the fonts (SIL Open Font
License), and weather data from [Open-Meteo](https://open-meteo.com) (CC BY 4.0).

The packs and fonts are also credited in the app (`Start › Credits`), and
[ASSET-LICENSES.md](ASSET-LICENSES.md) has each license and the folder each pack goes in.

## License

The launcher's code is free software under the [GNU General Public License v3.0](LICENSE).
You can use, change and share it. If you share a changed version, you must share its source
under the same license.

The fonts keep their own SIL Open Font License. The art packs are not part of this repo and
are not covered by this license.
