# ✿ Kawaii 95 Launcher

An Android home screen for keypad flip phones: Windows 95 crossed with a Nintendo DS menu,
with pixel fonts, beveled windows, little pets and stickers. Two themes, **Cozy Camp** (sage and
peach) and **Retro Girly** (pink and lilac). Works from the keypad and D-pad, and by touch.

Built for the ALT MIVE Style Folder 2 (`AT-M140`), and runs on **Android 5.0+**.
Download the APK from [Releases](https://github.com/leeashlee/kawaii95-launcher/releases).

## Screenshots

<p>
  <img src="docs/screenshots/camp-home.png" width="200" alt="Cozy Camp: Home page with the clock, pet and app tiles">
  <img src="docs/screenshots/camp-widgets.png" width="200" alt="Cozy Camp: Widgets page with weather, steps and radio">
  <img src="docs/screenshots/camp-photos.png" width="200" alt="Cozy Camp: Photos page with three photo frames">
  <img src="docs/screenshots/camp-programs.png" width="200" alt="Cozy Camp: Programs page listing apps">
</p>
<p>
  <img src="docs/screenshots/girly-home.png" width="200" alt="Retro Girly: Home page">
  <img src="docs/screenshots/girly-widgets.png" width="200" alt="Retro Girly: Widgets page">
  <img src="docs/screenshots/girly-photos.png" width="200" alt="Retro Girly: Photos page">
  <img src="docs/screenshots/girly-programs.png" width="200" alt="Retro Girly: Programs page">
</p>
<p>
  <img src="docs/screenshots/camp-start.png" width="200" alt="The Start menu with Settings, theme switch, Credits and Home app">
  <img src="docs/screenshots/camp-lock.png" width="200" alt="The lock screen skin: lock.exe clock with the pet, inbox, and the welcome log-on box">
  <img src="docs/screenshots/girly-lock.png" width="200" alt="The lock screen skin in Retro Girly">
</p>

These show the **full build**, with purchased art that isn't in this repo. The downloadable APK
(the **public build**) looks like this instead: Cozy Camp gets free CC0 pixel tiles and a gingham
wallpaper, with no stickers. Everything else is the same.

<p>
  <img src="docs/screenshots/public-camp-home.png" width="200" alt="Public build, Cozy Camp: Home with Lucid pixel tiles on a sage gingham wallpaper">
  <img src="docs/screenshots/public-camp-widgets.png" width="200" alt="Public build, Cozy Camp: Widgets with the weather">
  <img src="docs/screenshots/public-camp-programs.png" width="200" alt="Public build, Cozy Camp: Programs">
</p>

## Pages

`Home · Dial · Widgets · Tools · Photos · Programs`, in a ring. Move with the D-pad or by swiping.

- **Home**: clock with an animated pet, 9 app tiles (keys **1–9**), and a Start menu
- **Dial**: 99 speed-dial slots; hold a number key anywhere to call one
- **Widgets**: weather, step counter, radio
- **Tools**: notes, flashlight, magnifier, sound mode, brightness
- **Photos**: frames that flip through your favourite photos
- **Programs**: all your apps, 9 per page. Press `#` on one for its properties: rename it, give it
  a pixel icon or your own picture, open its App info, or uninstall it

Everything else is in `✿ Start › Settings…`: theme, wallpaper (a theme one, none, or your own
picture), which pages to show (Dial, Widgets, Tools and Photos can be hidden; Home and Programs
always stay), stickers, pet, Home tiles, lock screen, weather and more.

## Privacy

No analytics, no ads, no Google Play Services. Two network calls, both easy to turn off: the
weather, and a once-a-day check for a newer release (Settings › Updates; it only tells you, it
never downloads or installs anything). Photos and notes are read only from what you pick yourself.

## Other phones

The layout scales to the screen, and short screens get a compact Home. The AT-M140 and
the Servo S16 Mini have been tested on real phones; the rest were checked on an emulator.

| Phones (examples) | Android | Screen | Status |
|---|---|---|---|
| ALT MIVE AT-M140 / AT-M120, Aroot A1 Pro | 12–14 | 480 × 800 | AT-M140 tested |
| Kyocera Digno Keitai 3/4, KYF42/44; Sharp Aquos Keitai 3/4, SH-02L; Fujitsu Arrows F-03L | 8.1–10 | 480 × 854 | should work |
| CAT S22 | 11 | 480 × 640 | should work (compact) |
| Samsung Galaxy Folder 2, LG X100S | 6–7.1 | 480 × 800 | should work |
| Sharp Aquos 501SH / 601SH / SH-01J, Kyocera KYF35/39, Samsung Galaxy Folder 1 | 5.1 | 540 × 960, 480 × 854 | should work |
| Servo S16 Mini (touch only, LineageOS 21 GSI) | 14 | 540 × 1168 | tested; set Top space |
| LG Wine Smart, LG Ice Cream Smart | 4.4 | | **not supported** |

If a camera hole covers the top, raise `Start › Settings… › Top space` until everything is clear of
it (*auto* uses what Android reports; some custom ROMs don't know about the hole). From 56 up,
the status bar wraps around a camera pill in the middle. Phones without a
keypad get touch hints.

On Android 5 there's no flashlight or Do Not Disturb icon.

Tried it on another phone? Please send a key log: `Start › Settings… › Key tester`, press every
key once, then **hold BACK** to share it.

## Building

See [docs/BUILDING.md](docs/BUILDING.md).

## How it was made

Most of the code was written by **Claude** (Anthropic's AI), through Claude Code. I came up with
the idea, designed both themes and the mockups, picked the art, and tested every change on the
phone. Claude wrote the app, the scripts and drafts of the docs. Claude made none of the art
except the fallback pixel-heart icon. Some art packs were made with AI tools: *Skyward Forecast*,
*Cute Weather Icons* (AI-assisted) and the *Retro Girly* wallpapers (upscaled).

## Credits

The art comes from these packs. If you like the look, please support the artists:

| Pack | Used for |
|---|---|
| [Cozy Bakery pixel app icon pack](https://www.etsy.com/uk/listing/4621324550/cozy-bakery-pixel-app-icon-pack-300) (Meloura Studio) | Cozy Camp icons, wallpaper and pictures |
| [Retro Girly desktop icons](https://www.etsy.com/uk/listing/4599571159/retro-girly-desktop-icons-150-png) | Retro Girly icons, wallpaper, pictures and app icon |
| [Pixel icon set: cute kawaii pixel art](https://www.etsy.com/uk/listing/4445796244/pixel-icon-set-cute-kawaii-pixel-art) | Stickers |
| [Pixel Art Pets & Animations Pack](https://kibyra.itch.io/pixel-art-pets-animations-pack) (Kibyra) | Pets |
| [Skyward Forecast](https://rexial.itch.io/skyward-forecast) | Cozy Camp weather icons |
| [Cute Weather Icons](https://lucco-2912.itch.io/cute-weather-icons) (LUCCO2912) | Retro Girly weather icons |

Also: *Lucid Icons* by Midhil M (CC0), the fonts Pixelify Sans, DotGothic16 and VT323 (SIL Open
Font License), and weather from [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
Full details in [ASSET-LICENSES.md](ASSET-LICENSES.md).

## License

The code is [GPL v3](LICENSE): use it, change it, share it, and share your changes under the same
license. The fonts keep their own license; the art packs aren't in this repo.
