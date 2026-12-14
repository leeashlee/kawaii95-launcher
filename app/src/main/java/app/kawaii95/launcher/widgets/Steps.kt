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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * steps.exe: today's steps from the phone's hardware step counter.
 *
 * The sensor reports the total since the phone booted, counting all the time even while nobody
 * listens. The launcher reads it while the widget is visible and once each time the home screen
 * comes back (`sample()`), and keeps a baseline: steps today = counter − baseline.
 * On a new day the baseline becomes the last reading from yesterday (usually late evening, so only
 * the steps between that reading and midnight land on the wrong day). If the last reading is older
 * than yesterday, today starts from zero instead of adding up several days. If the counter goes
 * down, the phone rebooted, and the steps counted before the reboot are carried over.
 */
class StepCounter(private val context: Context) {
    private val store = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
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

    /** Steps today from the stored readings, without waiting for the sensor: 0 after midnight. */
    fun today(): Int {
        if (store.getString("day", null) != dayKey(0)) return 0
        val last = store.getLong("last", -1)
        if (last < 0) return 0
        return (last - store.getLong("baseline", last)).coerceAtLeast(0).toInt()
    }

    /** Listens while the caller's coroutine runs (the widget, while visible). */
    suspend fun watch() {
        val s = sensor ?: return
        if (!permitted) return
        steps = today()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { steps = update(e.values[0].toLong()) }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensors.registerListener(listener, s, SensorManager.SENSOR_DELAY_UI)
        try {
            coroutineScope {
                // Flip to 0 at midnight even if no step arrives.
                launch { while (true) { delay(msToMidnight() + 1000); steps = today() } }
                awaitCancellation()
            }
        } finally {
            sensors.unregisterListener(listener)
        }
    }

    /** One quick reading (when the home screen comes back), so yesterday's last reading stays fresh. */
    suspend fun sample() {
        val s = sensor ?: return
        if (!permitted) return
        val got = CompletableDeferred<Long>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { got.complete(e.values[0].toLong()) }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensors.registerListener(listener, s, SensorManager.SENSOR_DELAY_UI)
        try {
            val counter = withTimeoutOrNull(2000) { got.await() }
            steps = if (counter != null) update(counter) else today()
        } finally {
            sensors.unregisterListener(listener)
        }
    }

    private fun update(counter: Long): Int {
        val today = dayKey(0)
        val day = store.getString("day", null)
        var baseline = store.getLong("baseline", counter)
        val last = store.getLong("last", -1)
        when {
            day == null -> baseline = counter // first reading ever: start from zero
            day != today -> baseline = when {
                day != dayKey(-1) -> counter // last reading is older than yesterday: start from zero
                last in 0..counter -> last // carry on from yesterday's last reading
                else -> 0 // rebooted since
            }
            last in 0 until counter + 1 -> Unit // same day, counting up
            else -> baseline -= last // same day, rebooted: keep what was counted before
        }
        store.edit().putString("day", today).putLong("baseline", baseline).putLong("last", counter).apply()
        return (counter - baseline).coerceAtLeast(0).toInt()
    }

    companion object {
        private const val PREFS = "k95_steps"

        /** True once steps have been counted on this phone (so sampling on resume is worth it). */
        fun inUse(context: Context) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains("day")

        private fun dayKey(offset: Int): String {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, offset)
            return SimpleDateFormat("yyyyMMdd", Locale.US).format(c.time)
        }

        private fun msToMidnight(): Long {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, 1)
            c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
            c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            return (c.timeInMillis - System.currentTimeMillis()).coerceAtLeast(0)
        }
    }
}
