package app.kawaii95.launcher.dial

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * A small keypad menu over the Dial page: rows picked with up/down + OK or their number key,
 * Back closes. Used for an assigned slot (Call now / Change / Clear) and for the picker's
 * "which number?" fallback. Built like photos/FrameMenu.
 */
class DialMenu(
    val title: String,
    val message: String?,
    val rows: List<String>,
    private val onChoose: (index: Int) -> Unit,
    private val onClose: () -> Unit,
    private val onCancel: () -> Unit = {},
) {
    var row by mutableIntStateOf(0)
        private set

    fun choose(i: Int) {
        row = i
        onClose()
        onChoose(i)
    }

    fun cancel() {
        onClose()
        onCancel()
    }

    fun onKey(e: KeyEvent, down: Boolean, up: Boolean): Boolean {
        val code = e.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return false
        val release = up && !e.isCanceled
        val n = rows.size
        when (code) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_POUND ->
                if (release) cancel()
            KeyEvent.KEYCODE_DPAD_UP -> if (down) row = (row - 1 + n) % n
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) row = (row + 1) % n
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (release) choose(row)
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                val i = code - KeyEvent.KEYCODE_1
                if (release && i < n) choose(i)
            }
        }
        return true
    }
}
