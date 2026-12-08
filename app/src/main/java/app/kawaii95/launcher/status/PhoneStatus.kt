@file:Suppress("DEPRECATION") // PhoneStateListener, only used below Android 12

package app.kawaii95.launcher.status

import app.kawaii95.launcher.util.atLeastM
import app.kawaii95.launcher.util.service
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation

/**
 * What the launcher's own status strip shows. Everything here is read locally from the phone;
 * none of it needs a runtime permission (only ACCESS_NETWORK_STATE, a normal permission).
 */
data class PhoneStatus(
    val batteryPct: Int = 0,
    val charging: Boolean = false,
    /** Wi-Fi bars 0..3, or null when not on Wi-Fi. */
    val wifiLevel: Int? = null,
    /** Mobile bars 0..4. */
    val cellLevel: Int = 0,
    val simPresent: Boolean = true,
    /** Registered on a mobile network. The modem can report signal bars without service. */
    val inService: Boolean = true,
    val airplane: Boolean = false,
    val dnd: Boolean = false,
    val alarmSet: Boolean = false,
    val now: Long = System.currentTimeMillis(),
)

/** Phone status, updated live while the launcher is visible (paused in the background). */
@Composable
fun rememberPhoneStatus(): State<PhoneStatus> {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(PhoneStatus()) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            StatusWatcher(context) { update -> state.value = update(state.value) }.watch()
        }
    }
    return state
}

private class StatusWatcher(
    private val context: Context,
    private val emit: ((PhoneStatus) -> PhoneStatus) -> Unit,
) {
    private val telephony = context.service<TelephonyManager>()
    private val connectivity = context.service<ConnectivityManager>()
    private val notifications = context.service<NotificationManager>()
    private val alarms = context.service<AlarmManager>()

    private fun readStatic(s: PhoneStatus) = s.copy(
        simPresent = runCatching { telephony.simState != TelephonyManager.SIM_STATE_ABSENT }.getOrDefault(true),
        airplane = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1,
        dnd = atLeastM && notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL,
        alarmSet = alarms.nextAlarmClock != null,
        now = System.currentTimeMillis(),
    )

    private fun readBattery(s: PhoneStatus, i: Intent?): PhoneStatus {
        i ?: return s
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return s.copy(
            batteryPct = if (level >= 0 && scale > 0) level * 100 / scale else s.batteryPct,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        )
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_BATTERY_CHANGED) emit { readBattery(it, i) } else emit { readStatic(it) }
        }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            // Android 10+ reports the strength here; older phones just show full bars while connected.
            val rssi = if (Build.VERSION.SDK_INT >= 29) caps.signalStrength else NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED
            emit { it.copy(wifiLevel = wifiBars(rssi)) }
        }
        override fun onLost(network: Network) {
            emit { it.copy(wifiLevel = null) }
        }
    }

    private fun wifiBars(rssi: Int) = when {
        rssi == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED -> 3
        rssi >= -55 -> 3
        rssi >= -67 -> 2
        rssi >= -78 -> 1
        else -> 0
    }

    private fun cellBars(s: SignalStrength?): Int {
        s ?: return 0
        if (atLeastM) return s.level.coerceIn(0, 4)
        // Android 5: only the raw GSM value (ASU 0–31, 99 = unknown), bucketed like AOSP does.
        @Suppress("DEPRECATION") val asu = s.gsmSignalStrength
        return when {
            asu == 99 || asu <= 2 -> 0
            asu >= 12 -> 4
            asu >= 8 -> 3
            asu >= 5 -> 2
            else -> 1
        }
    }

    suspend fun watch() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            addAction("android.intent.action.SIM_STATE_CHANGED")
        }
        // Battery is a sticky broadcast: registering returns the current value right away.
        val sticky = ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        emit { readBattery(readStatic(it), sticky).copy(cellLevel = cellBars(if (Build.VERSION.SDK_INT >= 28) runCatching { telephony.signalStrength }.getOrNull() else null)) }

        val wifiRequest = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connectivity.registerNetworkCallback(wifiRequest, wifiCallback)

        var telephonyCallback: TelephonyCallback? = null
        @Suppress("DEPRECATION") var phoneListener: PhoneStateListener? = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = object : TelephonyCallback(),
                    TelephonyCallback.SignalStrengthsListener,
                    TelephonyCallback.ServiceStateListener {
                    override fun onSignalStrengthsChanged(s: SignalStrength) {
                        emit { it.copy(cellLevel = cellBars(s)) }
                    }
                    override fun onServiceStateChanged(state: ServiceState) {
                        emit { it.copy(inService = state.state == ServiceState.STATE_IN_SERVICE) }
                    }
                }
                telephony.registerTelephonyCallback(context.mainExecutor, cb)
                telephonyCallback = cb
            } else {
                @Suppress("DEPRECATION")
                val l = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onSignalStrengthsChanged(s: SignalStrength) {
                        emit { it.copy(cellLevel = cellBars(s)) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onServiceStateChanged(state: ServiceState) {
                        emit { it.copy(inService = state.state == ServiceState.STATE_IN_SERVICE) }
                    }
                }
                @Suppress("DEPRECATION")
                telephony.listen(l, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS or PhoneStateListener.LISTEN_SERVICE_STATE)
                phoneListener = l
            }
        }

        try {
            awaitCancellation()
        } finally {
            context.unregisterReceiver(receiver)
            runCatching { connectivity.unregisterNetworkCallback(wifiCallback) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                telephonyCallback?.let { runCatching { telephony.unregisterTelephonyCallback(it) } }
            }
            @Suppress("DEPRECATION")
            phoneListener?.let { runCatching { telephony.listen(it, PhoneStateListener.LISTEN_NONE) } }
        }
    }
}
