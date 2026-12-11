package app.kawaii95.launcher.widgets

import app.kawaii95.launcher.programs.AppEntry

/** Well-known FM radio apps, best first. */
private val KNOWN = listOf(
    "com.android.fmradio", "com.mediatek.fmradio", "com.hnlens.fmradio",
    "com.sprd.fmradio", "com.unisoc.fmradio", "com.caf.fmradio", "com.qualcomm.fmradio",
)

private val FM_LABEL = Regex("""(^|\W)fm(\W|$)""", RegexOption.IGNORE_CASE)

/** Picks the most likely FM radio app from the installed launchable apps, or null. Runs on-device only. */
fun detectRadioApp(apps: List<AppEntry>): AppEntry? {
    for (k in KNOWN) apps.firstOrNull { it.component.packageName == k }?.let { return it }
    apps.firstOrNull { it.component.packageName.contains("fmradio", true) }?.let { return it }
    return apps.firstOrNull {
        val pkg = it.component.packageName
        pkg.contains("radio", true) || pkg.contains(".fm", true) || FM_LABEL.containsMatchIn(it.sysLabel) ||
            it.sysLabel.contains("radio", true)
    }
}
