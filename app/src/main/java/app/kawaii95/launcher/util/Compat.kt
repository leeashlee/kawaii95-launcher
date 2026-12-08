package app.kawaii95.launcher.util

import app.kawaii95.launcher.util.service
import android.content.Context
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.core.content.ContextCompat

/*
 * Small helpers for running on Android 5.0+ (minSdk 21). Keep old-Android code paths here or behind
 * `Build.VERSION.SDK_INT` checks, so newer phones (the AT-M140 on Android 14) take the same paths
 * they always did.
 */

/** A system service by class. `Context.getSystemService(Class)` itself needs Android 6. */
inline fun <reified T : Any> Context.service(): T =
    requireNotNull(ContextCompat.getSystemService(this, T::class.java)) { "no ${T::class.java.simpleName}" }

/** Android 6+ (API 23): runtime permissions, torch, Do Not Disturb, "special access" toggles. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.M)
val atLeastM: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M

/** "Modify system settings". Before Android 6 the manifest permission is enough. */
fun Context.canWriteSettings(): Boolean = !atLeastM || android.provider.Settings.System.canWrite(this)

/** "Display over other apps". Before Android 6 the manifest permission is enough. */
fun Context.canDrawOverlays(): Boolean = !atLeastM || android.provider.Settings.canDrawOverlays(this)

/** Do Not Disturb access, needed to switch to silent. Before Android 6 there's no such gate. */
fun Context.hasDndAccess(): Boolean =
    !atLeastM || service<android.app.NotificationManager>().isNotificationPolicyAccessGranted

/** A PIN, pattern or password is set. `isDeviceSecure` needs Android 6; before that, ask the keyguard. */
val android.app.KeyguardManager.secure: Boolean
    get() = if (atLeastM) isDeviceSecure else isKeyguardSecure

/**
 * ⚙ for window titles. Android 5's fonts have no gear, so older phones get ✻ (a Dingbat, like ✿)
 * instead of an empty box. From Android 6 the font is asked whether it has the gear.
 */
val GEAR: String by lazy {
    if (atLeastM && android.graphics.Paint().hasGlyph("⚙")) "⚙" else "✻"
}
