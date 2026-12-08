package app.kawaii95.launcher.lock

import app.kawaii95.launcher.util.canDrawOverlays
import app.kawaii95.launcher.util.service
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Puts the lock skin up when the screen goes off (closing the lid sends SCREEN_OFF), so it is
 * already there when the lid opens. SCREEN_ON is a fallback in case the first start was missed.
 *
 * Registered once for the whole process (see K95App). The process stays alive while we are the
 * Home app, and more reliably while Notification access is on ([LockInbox] keeps it bound).
 *
 * Android 10+ only lets an app start a screen from the background if it may "Display over other
 * apps", so without that permission this does nothing.
 */
object LockWatcher {
    private const val PREFS = "k95"
    const val KEY_ENABLED = "lock_screen"

    private var registered = false

    fun register(context: Context) {
        if (registered) return
        registered = true
        val app = context.applicationContext
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(app, Receiver(), filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun enabled(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun canShow(context: Context) = context.canDrawOverlays()

    private class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val on = enabled(context)
            val allowed = canShow(context)
            val call = inCall(context)
            Log.i("K95Lock", "${intent.action?.substringAfterLast('.')} enabled=$on overlay=$allowed inCall=$call alive=${LockActivity.alive}")
            if (!on || !allowed || call) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> show(context)
                Intent.ACTION_SCREEN_ON -> {
                    val km = context.service<KeyguardManager>()
                    if (!LockActivity.alive && km.isKeyguardLocked) show(context)
                }
            }
        }

        private fun show(context: Context) {
            val i = Intent(context, LockActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
            runCatching { context.startActivity(i) }
        }

        /**
         * During a call the proximity sensor turns the screen off; never cover the call screen.
         * The audio mode needs no permission (unlike the phone state).
         */
        private fun inCall(context: Context): Boolean {
            val mode = context.service<AudioManager>().mode
            return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION ||
                mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_CALL_SCREENING
        }
    }
}
