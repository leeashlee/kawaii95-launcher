package app.kawaii95.launcher.lock

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.content.Intent
import android.graphics.Color
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.provider.MediaStore
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import app.kawaii95.launcher.R
import app.kawaii95.launcher.programs.AppCatalog
import app.kawaii95.launcher.settings.Settings
import app.kawaii95.launcher.theme.K95Theme
import app.kawaii95.launcher.theme.K95Themes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The lock screen: a themed skin shown *over* Android's own lock (keyguard), which keeps the PIN
 * and the encryption. OK asks Android to dismiss its lock, so the normal PIN pad comes next.
 * Started by [LockWatcher] when the screen goes off.
 */
class LockActivity : ComponentActivity() {

    enum class Focus { Flash, Unlock, Camera }

    var focus by mutableStateOf(Focus.Unlock)
        private set
    var torchOn by mutableStateOf(false)
        private set
    /** A PIN, pattern or password is set (otherwise OK just opens the phone). */
    var secure by mutableStateOf(true)
        private set
    var apps by mutableStateOf(AppListCache.apps)
        private set
    /** Bumped on each start so the clock and inbox are fresh after the screen comes back on. */
    var wake by mutableIntStateOf(0)
        private set

    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val cameras by lazy { getSystemService(CameraManager::class.java) }
    private val torchId: String? by lazy {
        runCatching {
            cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }
    private var torchCallback: CameraManager.TorchCallback? = null
    /**
     * Hold #: the torch switches once per hold. Not 0 as drawn in the mockup: with a PIN set,
     * Android opens its PIN pad on any digit or `*` and takes the key (measured on the AT-M140).
     */
    private var poundDone = false
    /** We opened the camera ourselves: being stopped is expected, stay up. */
    private var leftForCamera = false

    /**
     * Android's own lock went away without our OK: the user typed the PIN straight into the PIN
     * pad (any digit opens it). Then the skin must go too, or the PIN lands back on it.
     * Only with a PIN set: with "Screen lock: None" this arrives on every screen-on.
     */
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.i("K95Lock", "USER_PRESENT secure=${keyguard.isDeviceSecure}")
            if (keyguard.isDeviceSecure && !isFinishing) lift()
        }
    }

    /**
     * Close when Android's PIN lock is open and the screen is on. Not while the screen is off:
     * the skin is started then, maybe a moment before Android locks.
     */
    private fun closeIfUnlocked(why: String) {
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        val locked = keyguard.isKeyguardLocked
        Log.i("K95Lock", "check($why) interactive=$interactive locked=$locked secure=${keyguard.isDeviceSecure}")
        if (interactive && !locked && keyguard.isDeviceSecure && !isFinishing) lift()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        alive = true
        setShowWhenLocked(true)
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.lock_none, R.anim.lock_exit)
        }
        ContextCompat.registerReceiver(
            this, unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_EXPORTED,
        )
        val settings = Settings(this)
        val theme = K95Themes.byId(settings.themeId)
        val wallpaper = if (settings.wallpaper) settings.wallpaperOf(theme) else null

        if (apps.isEmpty()) {
            // The launcher hasn't listed the apps in this process yet (it was restarted).
            lifecycleScope.launch {
                val list = withContext(Dispatchers.IO) { runCatching { AppCatalog(this@LockActivity).load() }.getOrNull() }
                if (list != null) { AppListCache.apps = list; apps = list }
            }
        }

        setContent {
            K95Theme(theme) {
                LockScreen(this, settings.pet, wallpaper)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        focus = Focus.Unlock
    }

    override fun onStart() {
        super.onStart()
        Log.i("K95Lock", "onStart")
        secure = keyguard.isDeviceSecure
        leftForCamera = false
        wake++
    }

    override fun onStop() {
        super.onStop()
        // Screen on and no Android lock: the user left another way (Home with "Screen lock: None").
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        if (interactive && !keyguard.isKeyguardLocked && !leftForCamera && !isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        alive = false
        unregisterReceiver(unlocked)
        torchCallback?.let { cameras.unregisterTorchCallback(it) }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Back from Android's PIN pad: if the PIN was right, the lock is open and we go too.
        if (hasFocus) closeIfUnlocked("focus")
        if (hasFocus) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    // ---- keys --------------------------------------------------------------------------------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val up = event.action == KeyEvent.ACTION_UP && !event.isCanceled
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_CALL, KeyEvent.KEYCODE_POWER,
            -> return super.dispatchKeyEvent(event)
            KeyEvent.KEYCODE_POUND -> {
                if (down && event.repeatCount == 0) poundDone = false
                if (down && event.repeatCount > 0 && event.isLongPress && !poundDone) {
                    poundDone = true
                    toggleTorch()
                }
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) focus = Focus.entries[(focus.ordinal - 1).coerceAtLeast(0)]
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) focus = Focus.entries[(focus.ordinal + 1).coerceAtMost(2)]
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (up) activate(focus)
        }
        // Everything else (Back, a short #) is swallowed: the lock stays put.
        return true
    }

    fun activate(f: Focus) {
        focus = f
        when (f) {
            Focus.Unlock -> unlock()
            Focus.Flash -> toggleTorch()
            Focus.Camera -> openCamera()
        }
    }

    // ---- actions -----------------------------------------------------------------------------------

    private fun unlock(then: (() -> Unit)? = null) {
        if (!keyguard.isKeyguardLocked) {
            then?.invoke()
            lift()
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                then?.invoke()
                lift()
            }
        })
    }

    private fun toggleTorch() {
        val id = torchId ?: return toast("No flashlight")
        if (torchCallback == null) {
            val cb = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == id) torchOn = enabled
                }
            }
            cameras.registerTorchCallback(cb, Handler(Looper.getMainLooper()))
            torchCallback = cb
        }
        runCatching { cameras.setTorchMode(id, !torchOn) }.onFailure { toast("Flashlight is busy") }
    }

    /** With a PIN set, the camera's locked mode opens without unlocking; otherwise unlock first. */
    private fun openCamera() {
        if (torchOn) torchId?.let { id -> runCatching { cameras.setTorchMode(id, false) } }
        val start = { intent: Intent ->
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
        if (keyguard.isKeyguardLocked && keyguard.isKeyguardSecure) {
            leftForCamera = true
            if (start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE))) return
            leftForCamera = false
        }
        unlock { if (!start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) toast("No camera app") }
    }

    /** Unlocked: the skin slides up and away, showing Home (or the app you were in) underneath. */
    @Suppress("DEPRECATION") // overridePendingTransition: still the one that works across tasks
    private fun lift() {
        finish()
        overridePendingTransition(R.anim.lock_none, R.anim.lock_exit)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    companion object {
        /** True while a lock screen exists, so SCREEN_ON doesn't start a second one. */
        @Volatile
        var alive = false
            private set
    }
}
