package app.kawaii95.launcher.util

import android.content.Context
import android.content.res.Configuration
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether this phone has keys to steer the launcher with. Touch-only phones (the Servo S16 Mini)
 * get no focus highlight, and hints that say "tap" instead of "OK" or "#".
 */
object Keypad {
    var present by mutableStateOf(true)
        private set

    /** Checked in each activity's onCreate. Once keys were seen it stays true. */
    fun init(context: Context) {
        val c = context.resources.configuration
        present = seen || c.keyboard != Configuration.KEYBOARD_NOKEYS && c.keyboard != Configuration.KEYBOARD_UNDEFINED ||
            c.navigation == Configuration.NAVIGATION_DPAD || anyDevice()
    }

    private var seen = false

    private fun anyDevice() = InputDevice.getDeviceIds().any { id ->
        val d = InputDevice.getDevice(id)
        d != null && !d.isVirtual && d.hasKeys(KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_DPAD_CENTER).any { it }
    }

    /** Any digit or D-pad press proves there are keys, in case the check above missed them. */
    fun onKey(e: KeyEvent) {
        if (present || e.flags and KeyEvent.FLAG_SOFT_KEYBOARD != 0) return
        if (e.keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_DPAD_CENTER) {
            seen = true
            present = true
        }
    }

    /** The hint for this phone: [keys] with a keypad, [touch] without. */
    fun hint(keys: String, touch: String) = if (present) keys else touch
}
