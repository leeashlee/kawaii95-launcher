package app.kawaii95.launcher

import app.kawaii95.launcher.util.Keypad
import android.annotation.SuppressLint
import android.view.WindowManager
import android.os.Build
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import android.view.HapticFeedbackConstants
import app.kawaii95.launcher.util.ScreenScale
import app.kawaii95.launcher.dial.Caller
import app.kawaii95.launcher.dial.ContactPicker
import app.kawaii95.launcher.home.openHomeSettings
import app.kawaii95.launcher.theme.K95Theme
import app.kawaii95.launcher.ui.KeyLog
import app.kawaii95.launcher.ui.KeyTesterScreen

/**
 * The launcher's only activity. Key presses go to [LauncherState.onKey]; while the key tester
 * is open, every key is logged instead (Logcat tag "K95Keys").
 */
class MainActivity : ComponentActivity() {

    private lateinit var state: LauncherState

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            KeyLog.event("broadcast ${intent.action?.substringAfterLast('.')}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        ScreenScale.init(this)
        Keypad.init(this)
        super.onCreate(savedInstanceState)
        state = LauncherState(this, lifecycleScope)
        // Known before the first frame; "auto" follows with the window insets (see SafeArea).
        ScreenScale.setTop(state.settings.topSpace, cutout = 0)
        // notes.exe: the system folder picker (the launcher has no storage permission of its own).
        val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) state.notes.setFolder(uri)
        }
        // Photos: Android's photo picker (no permission; only the picked photos are shared with us)
        // and the folder picker for an optional photo folder.
        val pickPhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
            lifecycleScope.launch { state.photos.addFavourites(uris) }
        }
        // Your own icon or wallpaper: one picture from the same photo picker, handed to whoever asked.
        var onImage: ((android.net.Uri) -> Unit)? = null
        val pickOne = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val cb = onImage
            onImage = null
            if (uri != null) cb?.invoke(uri)
        }
        val pickPhotoFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) state.photos.setFolder(uri)
        }
        state.pickFavourites = {
            try {
                pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "No photo picker on this phone", Toast.LENGTH_SHORT).show()
            }
        }
        state.pickImage = { cb ->
            try {
                onImage = cb
                pickOne.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: ActivityNotFoundException) {
                onImage = null
                Toast.makeText(this, "No photo picker on this phone", Toast.LENGTH_SHORT).show()
            }
        }
        state.pickPhotoFolder = {
            try {
                pickPhotoFolder.launch(null)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "No file picker on this phone", Toast.LENGTH_SHORT).show()
            }
        }
        state.pickNotesFolder = {
            try {
                pickFolder.launch(null)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "No file picker on this phone", Toast.LENGTH_SHORT).show()
            }
        }
        // Speed dial: calling (asks CALL_PHONE once) and the contact picker.
        val caller = Caller(this)
        val picker = ContactPicker(
            this,
            onPicked = state::onContactPicked,
            onFailed = { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() },
            chooseNumber = state::chooseNumber,
        )
        state.callNumber = caller::call
        state.openDialer = caller::openDialer
        state.pickContact = picker::pick
        state.haptic = { window.decorView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
        KeyLog.event("onCreate")
        logConfig("start", resources.configuration)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        // Keep the Programs list current (installs, removals) while the launcher is visible.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { state.catalog.watch(state::updateApps) }
        }

        setContent {
            K95Theme(state.theme) {
                when (state.screen) {
                    Screen.Home -> LauncherRoot(state)
                    Screen.KeyTester -> KeyTesterScreen(
                        onOpenHomeSettings = { openHomeSettings(this) },
                        onClear = KeyLog::clear,
                        onShare = ::shareKeyLog,
                        onClose = { state.goHome() },
                    )
                }
            }
        }
    }

    /**
     * Hide the system status bar while the launcher is in front; we draw our own StatusStrip.
     * A swipe down from the top edge still shows it (and the notification shade) for a moment.
     * Other apps keep the normal status bar.
     */
    private fun hideSystemStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
        // Android 5–10: "hidden" is forgotten when the keyboard closes; the window flag sticks.
        // The shade still pulls down from the top edge.
        if (Build.VERSION.SDK_INT < 30) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    /** Hands the key log to an app the user picks (SMS, mail…). Nothing is sent by the launcher. */
    private fun shareKeyLog() {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Kawaii 95 key log")
            .putExtra(Intent.EXTRA_TEXT, KeyLog.report(this))
        runCatching { startActivity(Intent.createChooser(send, "Share key log")) }
    }

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        super.onDestroy()
    }

    // Lint's RestrictedApi flags this because androidx's ComponentActivity re-declares
    // dispatchKeyEvent as library-internal; we override the public android.app.Activity method.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (state.screen == Screen.KeyTester) {
            KeyLog.key(event)
            // Hold BACK (CLR): share the log, for phones without a touchscreen.
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.isLongPress) shareKeyLog()
            return true
        }
        Keypad.onKey(event)
        return state.onKey(event) || super.dispatchKeyEvent(event)
    }

    /** Home key while we are the default launcher: back to Home, menus closed. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val home = intent.hasCategory(Intent.CATEGORY_HOME)
        KeyLog.event("onNewIntent${if (home) " (HOME)" else ""} ${intent.action ?: ""}")
        if (home) state.goHome() // also the way out of the key tester
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_STEPS) state.steps.recheck()
        if (requestCode == REQ_LOCATION) state.onLocationPermission()
    }

    override fun onResume() {
        super.onResume()
        // Permissions can change in the system settings while we're away.
        state.onResumed()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        logConfig("configChanged", newConfig)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemStatusBar() // the system can bring it back after another app
    }

    override fun onStop() {
        // Leaving the launcher (an app opened, screen off): drop any half-pressed tile.
        state.closeStart()
        state.holdDial.reset()
        super.onStop()
    }

    private fun logConfig(label: String, c: Configuration) {
        KeyLog.event(
            "$label kbd=${c.keyboard} kbdHidden=${c.keyboardHidden} " +
                "hardKbdHidden=${c.hardKeyboardHidden} nav=${c.navigation} navHidden=${c.navigationHidden}"
        )
    }
}
