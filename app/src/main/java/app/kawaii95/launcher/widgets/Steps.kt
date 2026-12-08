package app.kawaii95.launcher.widgets

import app.kawaii95.launcher.util.service
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.awaitCancellation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * steps.exe: today's steps from the phone's hardware step counter.
 *
 * The sensor reports the total since the phone booted, counting all the time even while nobody
 * listens. So the launcher only reads it while the widget is visible and keeps a baseline:
 * steps today = counter − baseline. On a new day the baseline becomes the last reading from the day
 * before (steps walked between that reading and midnight count for today). If the counter goes
 * down, the phone rebooted, and the steps counted before the reboot are carried over.
 */
class StepCounter(private val context: Context) {
    private val store = context.getSharedPreferences("k95_steps", Context.MODE_PRIVATE)
    private val sensors = context.service<SensorManager>()
    private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    val hasSensor get() = sensor != null
    var permitted by mutableStateOf(check())
        private set
    var steps by mutableStateOf<Int?>(null)
        private set

    /** The step counter only needs a permission from Android 10 (before that it doesn't exist). */
    private fun check() = android.os.Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** After the permission dialog. */
    fun recheck() { permitted = check() }

    /** Listens while the caller's coroutine runs (the widget, while visible). */
    suspend fun watch() {
        val s = sensor ?: return
        if (!permitted) return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { steps = update(e.values[0].toLong()) }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensors.registerListener(listener, s, SensorManager.SENSOR_DELAY_UI)
        try {
            awaitCancellation()
        } finally {
            sensors.unregisterListener(listener)
        }
    }

    private fun update(counter: Long): Int {
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val day = store.getString("day", null)
        var baseline = store.getLong("baseline", counter)
        val last = store.getLong("last", -1)
        when {
            day == null -> baseline = counter // first reading ever: start from zero
            day != today -> baseline = if (last in 0..counter) last else 0 // new day (0 = rebooted)
            last in 0 until counter + 1 -> Unit // same day, counting up
            else -> baseline -= last // same day, rebooted: keep what was counted before
        }
        store.edit().putString("day", today).putLong("baseline", baseline).putLong("last", counter).apply()
        return (counter - baseline).coerceAtLeast(0).toInt()
    }
}
