package app.kawaii95.launcher.ui

import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

/** One line in the key tester. */
data class LogEntry(
    val time: Long,
    /** Short line for the on-screen list; the full detail goes to Logcat. */
    val text: String,
    val isKey: Boolean,
)

/** Last key press, shown big at the top of the tester. */
data class LastKey(
    val name: String,
    val keyCode: Int,
    val scanCode: Int,
    val action: String,
)

object KeyLog {
    const val TAG = "K95Keys"
    private const val MAX = 40

    val entries = mutableStateListOf<LogEntry>()
    val lastKey = mutableStateOf<LastKey?>(null)

    fun key(e: KeyEvent) {
        val action = when (e.action) {
            KeyEvent.ACTION_DOWN -> "DOWN"
            KeyEvent.ACTION_UP -> "UP"
            else -> "MULTI"
        }
        val name = KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_")
        val flags = buildList {
            if (e.isLongPress) add("LONG")
            if (e.isCanceled) add("CANCELED")
            if (e.flags and KeyEvent.FLAG_FROM_SYSTEM != 0) add("SYS")
        }.joinToString(",")
        val line = "KEY $action $name key=${e.keyCode} scan=${e.scanCode} rep=${e.repeatCount}" +
            (if (flags.isNotEmpty()) " [$flags]" else "") +
            " dev=${e.deviceId} src=0x${Integer.toHexString(e.source)}"
        Log.i(TAG, line)
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 || e.isLongPress) {
            lastKey.value = LastKey(name, e.keyCode, e.scanCode, if (e.isLongPress) "LONG" else action)
        }
        val arrow = when {
            e.isLongPress -> "LONG"
            e.action == KeyEvent.ACTION_DOWN -> "dn"
            else -> "up"
        }
        // Skip auto-repeats on screen (they flood the list); Logcat still has them.
        if (e.repeatCount == 0 || e.isLongPress) {
            add(LogEntry(System.currentTimeMillis(), "$arrow $name ${e.keyCode}/${e.scanCode}", isKey = true))
        }
    }

    fun event(text: String) {
        Log.i(TAG, "EVT $text")
        add(LogEntry(System.currentTimeMillis(), text, isKey = false))
    }

    fun clear() {
        entries.clear()
        lastKey.value = null
    }

    private fun add(entry: LogEntry) {
        entries.add(0, entry)
        while (entries.size > MAX) entries.removeAt(entries.lastIndex)
    }
}
