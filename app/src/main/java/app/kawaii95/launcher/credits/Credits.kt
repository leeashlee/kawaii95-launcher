package app.kawaii95.launcher.credits

/**
 * Everything shown in Start › Credits. Keep this in step with ASSET-LICENSES.md
 * (that file is for the repo; this list is what people see in the app).
 */
data class Credit(
    val what: String,
    val name: String,
    val by: String?,
    val terms: String,
    /** An asset folder or file the pack provides; the credit is shown only if the build has it. */
    val asset: String? = null,
)

val Credits = listOf(
    Credit(
        what = "Cozy Camp icons, wallpaper and widgets",
        name = "Sweet Pixel Collection: Cozy Bakery",
        by = "Meloura Studio",
        terms = "Purchased pack, personal use",
        asset = "photos-sample/cozy",
    ),
    Credit(
        what = "Retro Girly icons, wallpaper and app icon",
        name = "Retro Girly icons + wallpapers",
        by = null, // creator name not in the pack's READ-ME
        terms = "Purchased pack, use in finished projects",
        asset = "icons/retro",
    ),
    Credit(
        what = "Pets",
        name = "Pixel Art Pets & Animations Pack",
        by = "Kibyra",
        terms = "Purchased pack, not redistributed as-is",
        asset = "pets",
    ),
    Credit(
        what = "Little critters (decorations)",
        name = "PIXEL ICONS set",
        by = null, // creator name not in the pack
        terms = "Purchased pack, personal use",
        asset = "deco",
    ),
    Credit(
        what = "Cozy Camp weather icons",
        name = "Skyward Forecast",
        by = "GG Studio (Goral Game Studios)",
        terms = "Purchased pack, not redistributed on its own",
        asset = "weather/camp",
    ),
    Credit(
        what = "Retro Girly weather icons",
        name = "Cute Weather Icons (Illustrated)",
        by = "LUCCO2912",
        terms = "Purchased pack, not redistributed on its own",
        asset = "weather/girly",
    ),
    Credit(
        what = "Cozy Camp icons (public build)",
        name = "Lucid Icons",
        by = "Midhil M",
        terms = "CC0 1.0, recolored into tiles",
        asset = "icons/cozy-all/lucid-gear.png",
    ),
    Credit(
        what = "Weather data",
        name = "Open-Meteo",
        by = "open-meteo.com",
        terms = "CC BY 4.0",
    ),
    Credit(
        what = "Title font",
        name = "Pixelify Sans",
        by = "Stefie Justprince",
        terms = "SIL Open Font License 1.1",
    ),
    Credit(
        what = "Body font",
        name = "DotGothic16",
        by = "Fontworks Inc.",
        terms = "SIL Open Font License 1.1",
    ),
    Credit(
        what = "Number font",
        name = "VT323",
        by = "Peter Hull",
        terms = "SIL Open Font License 1.1",
    ),
)
