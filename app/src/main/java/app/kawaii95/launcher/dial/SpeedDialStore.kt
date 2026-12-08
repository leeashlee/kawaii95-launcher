package app.kawaii95.launcher.dial

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One speed-dial slot (SPEC › Dial).
 * [name] is the name at the time it was picked (refreshed if READ_CONTACTS is granted),
 * [number] is exactly what gets dialled, [lookupKey] finds the contact again after a rename,
 * [label] is the number type ("Mobile", "Work"…).
 */
data class SpeedDialEntry(
    val slot: Int,
    val name: String,
    val number: String,
    val lookupKey: String?,
    val label: String?,
)

const val FIRST_SLOT = 1
const val LAST_SLOT = 99
val SLOTS = FIRST_SLOT..LAST_SLOT

/**
 * The 99 slots, saved in the "quick_dial" SharedPreferences (private app storage, survives
 * reboots). Keys look like "slot_12_number". [entries] is Compose state so the page redraws.
 * Adapted from the Quick Dial starter's QuickDialStore.
 */
class SpeedDialStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("quick_dial", Context.MODE_PRIVATE)

    var entries by mutableStateOf(load())
        private set

    operator fun get(slot: Int): SpeedDialEntry? = entries[slot]

    fun set(entry: SpeedDialEntry) {
        require(entry.slot in SLOTS) { "Slot ${entry.slot} out of range" }
        prefs.edit()
            .putString(key(entry.slot, NAME), entry.name)
            .putString(key(entry.slot, NUMBER), entry.number)
            .putString(key(entry.slot, LOOKUP), entry.lookupKey)
            .putString(key(entry.slot, LABEL), entry.label)
            .apply()
        entries = entries + (entry.slot to entry)
    }

    fun clear(slot: Int) {
        prefs.edit()
            .remove(key(slot, NAME))
            .remove(key(slot, NUMBER))
            .remove(key(slot, LOOKUP))
            .remove(key(slot, LABEL))
            .apply()
        entries = entries - slot
    }

    /**
     * New names for renamed contacts, looked up by each entry's lookup key. Numbers never change:
     * a slot keeps dialling exactly what was picked. Needs READ_CONTACTS; call OFF the main thread,
     * then hand the result to [applyNames] on the main thread.
     */
    fun freshNames(context: Context): Map<Int, String> {
        val out = HashMap<Int, String>()
        for (entry in entries.values) {
            val lookup = entry.lookupKey ?: continue
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, lookup)
            val fresh = try {
                context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            } catch (_: SecurityException) {
                return out // permission revoked mid-way
            } catch (_: IllegalArgumentException) {
                null // stale lookup key on some OEM providers
            }
            if (!fresh.isNullOrBlank() && fresh != entry.name) out[entry.slot] = fresh
        }
        return out
    }

    fun applyNames(names: Map<Int, String>) {
        for ((slot, name) in names) get(slot)?.let { set(it.copy(name = name)) }
    }

    private fun load(): Map<Int, SpeedDialEntry> {
        val map = HashMap<Int, SpeedDialEntry>()
        for (slot in SLOTS) {
            val number = prefs.getString(key(slot, NUMBER), null) ?: continue
            map[slot] = SpeedDialEntry(
                slot = slot,
                name = prefs.getString(key(slot, NAME), null) ?: number,
                number = number,
                lookupKey = prefs.getString(key(slot, LOOKUP), null),
                label = prefs.getString(key(slot, LABEL), null),
            )
        }
        return map
    }

    private companion object {
        const val NAME = "name"
        const val NUMBER = "number"
        const val LOOKUP = "lookup"
        const val LABEL = "label"
        fun key(slot: Int, field: String) = "slot_${slot}_$field"
    }
}
