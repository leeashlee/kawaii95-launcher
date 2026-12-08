package app.kawaii95.launcher.widgets

import app.kawaii95.launcher.util.atLeastM
import app.kawaii95.launcher.util.canWriteSettings
import app.kawaii95.launcher.util.hasDndAccess
import app.kawaii95.launcher.util.service
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.awaitCancellation

/** The four control-panel buttons, left to right, top to bottom (keys 1–4 on the Tools page). */
enum class Control { Flash, Zoom, Sound, Brightness }

/**
 * ⚙ control panel: flashlight, magnifier app, ringer mode, screen brightness.
 * Flashlight and ringer need no permission. Silent mode needs Do Not Disturb access, and
 * brightness needs "Modify system settings"; without them the button opens the system page.
 * The flashlight needs Android 6+ (camera2 torch mode); older phones get "No flashlight".
 */
class ControlPanel(private val context: Context) {
    private val cameras = context.service<CameraManager>()
    private val audio = context.service<AudioManager>()

    private val torchId: String? = if (!atLeastM) null else runCatching {
        cameras.cameraIdList.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    var torchOn by mutableStateOf(false)
        private set
    var ringer by mutableIntStateOf(audio.ringerMode)
        private set
    var brightnessPct by mutableIntStateOf(readBrightness())
        private set

    /** Keeps the torch state in step (another app or the quick settings can switch it too). */
    suspend fun watch() {
        if (!atLeastM) {
            refresh()
            return awaitCancellation()
        }
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == torchId) torchOn = enabled
            }
        }
        cameras.registerTorchCallback(cb, Handler(Looper.getMainLooper()))
        refresh()
        try {
            awaitCancellation()
        } finally {
            cameras.unregisterTorchCallback(cb)
        }
    }

    fun refresh() {
        ringer = audio.ringerMode
        brightnessPct = readBrightness()
    }

    fun isOn(c: Control) = when (c) {
        Control.Flash -> torchOn
        Control.Sound -> ringer == AudioManager.RINGER_MODE_NORMAL
        else -> false
    }

    fun label(c: Control) = when (c) {
        Control.Flash -> "Flash"
        Control.Zoom -> "Zoom"
        Control.Sound -> when (ringer) {
            AudioManager.RINGER_MODE_NORMAL -> "Ring"
            AudioManager.RINGER_MODE_VIBRATE -> "Buzz"
            else -> "Silent"
        }
        Control.Brightness -> "Lite $brightnessPct%"
    }

    fun activate(c: Control) {
        when (c) {
            Control.Flash -> {
                val id = torchId ?: return toast("No flashlight")
                if (!atLeastM) return
                runCatching { cameras.setTorchMode(id, !torchOn) }.onFailure { toast("Flashlight is busy") }
            }
            Control.Zoom -> launch(
                context.packageManager.getLaunchIntentForPackage("com.hnlens.magnifying"),
                "No magnifier app",
            )
            Control.Sound -> cycleRinger()
            Control.Brightness -> cycleBrightness()
        }
    }

    /** Ring → vibrate → silent (only with Do Not Disturb access) → ring. */
    private fun cycleRinger() {
        val canSilence = context.hasDndAccess()
        val next = when (audio.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> if (canSilence) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        runCatching { audio.ringerMode = next }.onFailure { toast("Can't change the ringer") }
        ringer = audio.ringerMode
    }

    private fun cycleBrightness() {
        if (!context.canWriteSettings()) {
            toast("Allow \"Modify system settings\" for Kawaii 95")
            launch(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")),
                "Can't open settings",
            )
            return
        }
        val next = LEVELS.firstOrNull { it > brightnessPct } ?: LEVELS.first()
        runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next * 255 / 100)
        }
        brightnessPct = readBrightness()
    }

    private fun readBrightness(): Int {
        val v = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
        // Snap to the nearest level so the label stays tidy.
        val pct = v * 100 / 255
        return LEVELS.minBy { kotlin.math.abs(it - pct) }
    }

    private fun launch(intent: Intent?, fail: String) {
        if (intent == null) return toast(fail)
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            toast(fail)
        }
    }

    private fun toast(s: String) = Toast.makeText(context, s, Toast.LENGTH_SHORT).show()

    companion object {
        val LEVELS = listOf(25, 50, 77, 100)
    }
}
