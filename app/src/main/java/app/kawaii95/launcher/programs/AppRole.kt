package app.kawaii95.launcher.programs

/**
 * Launcher buttons that open another app, which differs from phone to phone. Each is picked in
 * Settings and preselected once by [detect]. [default] is the AT-M140's own app, used while nothing
 * is picked.
 */
enum class AppRole(
    val label: String,
    val default: String,
    /** Well-known packages, best first. */
    private val known: List<String>,
    /** Otherwise: a package name or app name matching this. */
    private val pattern: Regex,
) {
    Radio(
        "Radio app",
        "com.hnlens.fmradio",
        listOf(
            "com.android.fmradio", "com.mediatek.fmradio", "com.hnlens.fmradio",
            "com.sprd.fmradio", "com.unisoc.fmradio", "com.caf.fmradio", "com.qualcomm.fmradio",
        ),
        Regex("""radio|\.fm(\.|$)|(^|[^a-z])fm([^a-z]|$)""", RegexOption.IGNORE_CASE),
    ),

    // Not "zoom": that would pick the video-call app.
    Magnifier(
        "Magnifier app",
        "com.hnlens.magnifying",
        listOf("com.hnlens.magnifying"),
        Regex("""magnif|loupe|돋보기|拡大鏡|ルーペ""", RegexOption.IGNORE_CASE),
    );

    /** The most likely app for this button among the installed ones, or null. Runs on the phone only. */
    fun detect(apps: List<AppEntry>): AppEntry? =
        known.firstNotNullOfOrNull { k -> apps.firstOrNull { it.component.packageName == k } }
            ?: apps.firstOrNull { pattern.containsMatchIn(it.component.packageName) || pattern.containsMatchIn(it.sysLabel) }
}
