package app.kawaii95.launcher.photos

import app.kawaii95.launcher.util.GEAR
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kawaii95.launcher.Page

const val PHOTO_COLUMNS = 3

/**
 * ✿ frame (`#` or long-press on a photo frame): next photo, pick a photo, move the frame to
 * another page, or remove it. Built like the Programs properties window (AppEditor).
 */
class FrameMenu(
    val slot: Slot,
    private val store: PhotoStore,
    private val onMoved: (Slot) -> Unit,
    private val onClose: () -> Unit,
) {
    enum class Mode { Menu, Pick, Move }
    enum class Row { Next, Pick, Forget, Move, Remove }

    var mode by mutableStateOf(Mode.Menu)
        private set
    var row by mutableIntStateOf(0)
        private set
    var pickFocus by mutableIntStateOf(0)
        private set
    var moveFocus by mutableIntStateOf(0)
        private set
    /** Free places this frame can move to (filled when the Move pane opens). */
    var targets by mutableStateOf(emptyList<Slot>())
        private set

    /** What this frame can show (theme pictures of its shape, plus your own). */
    val photos get() = store.feedFor(slot)

    fun label(r: Row) = when (r) {
        Row.Next -> "Next photo"
        Row.Pick -> "Pick photo…"
        Row.Forget -> if (store.photoFor(slot)?.file != null) "Delete this photo" else "Hide this photo"
        Row.Move -> "Move to…"
        Row.Remove -> "Remove frame"
    }

    fun activate(r: Row) {
        row = r.ordinal
        when (r) {
            Row.Next -> store.next(slot)
            Row.Pick -> {
                pickFocus = photos.indexOf(store.photoFor(slot)).coerceAtLeast(0)
                mode = Mode.Pick
            }
            // Closes at once: the frame moves on to another photo, which a second press must not remove.
            Row.Forget -> { store.photoFor(slot)?.let { store.removePhoto(it) }; onClose() }
            Row.Move -> {
                // One entry per page: Photos offers its first free slot.
                targets = store.freeSlots().distinctBy { it.page }
                moveFocus = 0
                mode = Mode.Move
            }
            Row.Remove -> { store.remove(slot); onClose() }
        }
    }

    fun pick(i: Int) {
        photos.getOrNull(i)?.let { store.show(slot, it.key) }
        onClose()
    }

    fun moveTo(target: Slot) {
        store.move(slot, target)
        onClose()
        onMoved(target)
    }

    fun targetLabel(s: Slot) = when (s.page) {
        Page.Widgets -> "☁ Widgets page"
        Page.Tools -> "$GEAR Tools page"
        else -> "✿ Photos page (" + when (s) {
            Slot.Wide -> "wide"
            else -> "square"
        } + ")"
    }

    fun cancel() {
        if (mode == Mode.Menu) onClose() else mode = Mode.Menu
    }

    fun onKey(e: KeyEvent, down: Boolean, up: Boolean): Boolean {
        val code = e.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return false
        val ok = code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        val release = up && !e.isCanceled
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_STAR ||
            (code == KeyEvent.KEYCODE_POUND && mode == Mode.Menu)
        ) {
            if (release) cancel()
            return true
        }
        when (mode) {
            Mode.Menu -> {
                val rows = Row.entries
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) row = (row - 1 + rows.size) % rows.size
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) row = (row + 1) % rows.size
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_5 -> if (release) activate(rows[code - KeyEvent.KEYCODE_1])
                    else -> if (ok && release) activate(rows[row])
                }
            }
            Mode.Pick -> {
                val n = photos.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (down && pickFocus > 0) pickFocus--
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && pickFocus < n - 1) pickFocus++
                    KeyEvent.KEYCODE_DPAD_UP -> if (down) pickFocus = (pickFocus - PHOTO_COLUMNS).coerceAtLeast(0)
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down) pickFocus = (pickFocus + PHOTO_COLUMNS).coerceAtMost(maxOf(0, n - 1))
                    else -> if (ok && release) pick(pickFocus)
                }
            }
            Mode.Move -> {
                val n = targets.size
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (down && n > 0) moveFocus = (moveFocus - 1 + n) % n
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (down && n > 0) moveFocus = (moveFocus + 1) % n
                    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                        val i = code - KeyEvent.KEYCODE_1
                        if (release && i < n) moveTo(targets[i])
                    }
                    else -> if (ok && release) targets.getOrNull(moveFocus)?.let(::moveTo)
                }
            }
        }
        return true
    }
}
