package app.kawaii95.launcher.dial

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a digit must be held to count as a hold. */
const val HOLD_MS = 500L
/** After a hold, how long the second digit may take. Tune on the real keypad. */
const val SECOND_DIGIT_MS = 1500L

/**
 * Speed dial from any page (SPEC › Dial), adapted from the starter's HomeKeyDialHandler but
 * the other way round, so a quick tap still opens a tile at once:
 *
 *   tap a digit           -> the page's own action (this class lets it through)
 *   hold 4                -> [pending] = "4", the "4_" chip shows; then within [SECOND_DIGIT_MS]:
 *       tap 2             -> call slot 42 (hold 2, tap 0 = slot 20)
 *       OK / time runs out-> call slot 4
 *       Back / Clear      -> cancel
 *       any other key     -> cancel, and that key does its usual thing
 *   hold 0                -> [onPlus] ("+" in the dialer)
 *
 * The hold is timed here, so it fires while the key is still down. Once a hold fires, the
 * page never sees that key's up, so the tile doesn't open as well.
 */
class HoldDial(
    private val scope: CoroutineScope,
    /** A hold just fired: drop the page's pressed look, give haptic feedback. */
    private val onHold: () -> Unit,
    private val onCall: (slot: Int) -> Unit,
    private val onPlus: () -> Unit,
) {
    /** The held first digit while waiting for a second one, or "". */
    var pending by mutableStateOf("")
        private set

    private var heldCode = KeyEvent.KEYCODE_UNKNOWN
    private var holdFired = false
    private var swallowUp = KeyEvent.KEYCODE_UNKNOWN
    private var holdJob: Job? = null
    private var windowJob: Job? = null

    /** True when the key was used here and the page must not see it. */
    fun onKey(e: KeyEvent): Boolean {
        val code = e.keyCode
        val digit = digitOf(code)
        if (e.action == KeyEvent.ACTION_UP) {
            if (code == swallowUp) {
                swallowUp = KeyEvent.KEYCODE_UNKNOWN
                return true
            }
            if (code == heldCode) {
                holdJob?.cancel()
                heldCode = KeyEvent.KEYCODE_UNKNOWN
                val fired = holdFired
                holdFired = false
                return fired
            }
            return false
        }
        if (e.action != KeyEvent.ACTION_DOWN) return false
        // Auto-repeats of a key we already used.
        if (e.repeatCount > 0) return code == swallowUp || (code == heldCode && holdFired)

        if (pending.isNotEmpty()) {
            val first = pending.toInt()
            when {
                digit != null -> { finish(); swallowUp = code; onCall(first * 10 + digit) }
                isOk(code) -> { finish(); swallowUp = code; onCall(first) }
                code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DEL -> { finish(); swallowUp = code }
                code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN -> return false
                else -> { finish(); return false }
            }
            return true
        }

        if (digit == null || heldCode != KeyEvent.KEYCODE_UNKNOWN) return false
        heldCode = code
        holdFired = false
        holdJob?.cancel()
        holdJob = scope.launch {
            delay(HOLD_MS)
            held(digit)
        }
        return false // the page shows its pressed look meanwhile
    }

    /** Drops any half-made gesture (leaving the launcher, Home key, a window opening). */
    fun reset() {
        holdJob?.cancel()
        finish()
        heldCode = KeyEvent.KEYCODE_UNKNOWN
        holdFired = false
        swallowUp = KeyEvent.KEYCODE_UNKNOWN
    }

    private fun held(digit: Int) {
        holdFired = true
        onHold()
        if (digit == 0) {
            onPlus()
            return
        }
        pending = digit.toString()
        windowJob?.cancel()
        windowJob = scope.launch {
            delay(SECOND_DIGIT_MS)
            finish()
            onCall(digit)
        }
    }

    private fun finish() {
        windowJob?.cancel()
        windowJob = null
        pending = ""
    }

    private fun isOk(code: Int) =
        code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER

    private fun digitOf(code: Int): Int? = when (code) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
        else -> null
    }
}
