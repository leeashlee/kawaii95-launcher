# Asset licenses

The in-app credits (Start › Credits) come from `app/src/main/java/app/kawaii95/launcher/credits/Credits.kt`;
update both when an asset pack is added or removed.

| Folder | Source | License | Public repo? |
|---|---|---|---|
| `assets/icons/cozy`, `assets/icons/cozy-all` (whole pack, for the icon picker), `assets/wallpapers/wall-cozy.jpg`, `assets/photos-sample/cozy` (the pack's widget pictures, as theme pictures in the photo frames) | *Sweet Pixel Cozy Bakery* by MelouraStudio (purchased) | Purchased pack, assume personal use, no redistribution | **No** |
| `assets/icons/retro`, `assets/icons/retro-all` (whole pack, for the icon picker), `assets/icons/retro-24/mail.png`, `assets/app-icon` (app icon, built by `scripts/MakeAppIcon.java` from `001-computer.png`), `assets/wallpapers/wall-girly.jpg`, `assets/photos-sample/girly` (sample photos + wallpapers, as theme pictures in the photo frames) | *Retro Girly* icons + wallpapers (purchased) | Purchased pack, check the seller's terms | **No** |
| `assets/pets` | *Pixel Art Pets* by Kibyra | Personal + commercial use allowed; **no redistributing the files as-is** | **No** |
| `assets/deco` | *PIXEL ICONS set* (purchased) | Purchased pack, check the seller's terms | **No** |
| `assets/weather/camp` | *Skyward Forecast* by GG Studio (Goral Game Studios), purchased | Use in apps allowed; **no redistributing the icons on their own** | **No** |
| `assets/weather/girly` | *Cute Weather Icons (Illustrated)* by LUCCO2912, purchased | Use in apps allowed; **no redistributing the icons on their own** | **No** |
| `assets/icons/lucid` | *Lucid Icons* by Midhil M | **CC0** (public domain), recolored | Yes |
| Fonts: Pixelify Sans, DotGothic16, VT323 | Google Fonts | SIL Open Font License | Yes (include OFL.txt) |

If the launcher is ever published as open source, ship it with the CC0 Lucid icons and the
generic letter tiles, and let users drop their own icon packs into a folder.

Without `assets/app-icon`, the build falls back to a plain pixel-heart icon in
`app/src/main/res-icon-public` (drawn for this project, safe to publish).

`assets/wallpapers/cozy` and `girly` (each with a `thumb/` folder for the picker) are made by
`scripts/ImportWallpapers.java` from the two packs' wallpaper folders, cropped to 480×800. They fall
under the same rows as the packs above.

`assets/deco` holds all 24 stickers of the PIXEL ICONS set, made by `scripts/ImportStickers.java`
(the pack's 256 px PNGs halved to 128 px).

`assets/weather/*` is made by `scripts/ImportWeatherIcons.java` from the two weather packs (one
128 px PNG per weather state; the tables at the top of the script say which icon is used where).
The pack folder `PNG_256` (scenes and moods) was not used: it has no license file.

`assets/icons/cozy-all` and `retro-all` are made by `scripts/ImportIconPacks.java` from the purchased
pack folders (Cozy Bakery's 1024 px icons scaled to 96 px; Retro Girly's 48 px PNGs as they are).
