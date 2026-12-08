package app.kawaii95.launcher.dial

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/** One phone number picked for a slot. */
data class PickedNumber(val name: String, val number: String, val lookupKey: String?, val label: String?)

/**
 * Picks ONE phone number for a slot with the system contacts picker. Adapted from the starter's
 * QuickDialContactPicker.
 *
 * Usual way (no permission): ACTION_PICK on Phone.CONTENT_URI. The contacts app lists each number
 * on its own row and lends us read access to the one picked.
 *
 * Fallback (only if that picker is missing or its answer can't be read): pick a whole contact,
 * ask for READ_CONTACTS, then list its numbers. One number is used directly; for several,
 * [chooseNumber] shows a list and calls back with the chosen one (or null for Back).
 *
 * Create it in the activity's onCreate: it registers result launchers.
 */
class ContactPicker(
    private val activity: ComponentActivity,
    private val onPicked: (slot: Int, picked: PickedNumber) -> Unit,
    private val onFailed: (message: String) -> Unit,
    private val chooseNumber: (name: String, numbers: List<PickedNumber>, done: (PickedNumber?) -> Unit) -> Unit,
) {
    private var pendingSlot = NO_SLOT
    private var pendingPhoneUri: Uri? = null
    private var pendingContactUri: Uri? = null

    private val phonePick =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (result.resultCode == Activity.RESULT_OK && uri != null) readPickedPhone(uri)
            else pendingSlot = NO_SLOT // backed out
        }

    private val contactPick =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            when {
                result.resultCode != Activity.RESULT_OK || uri == null -> pendingSlot = NO_SLOT
                hasContactsPermission() -> readContactNumbers(uri)
                else -> {
                    pendingContactUri = uri
                    contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                }
            }
        }

    private val contactsPermission =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val phone = pendingPhoneUri
            val contact = pendingContactUri
            pendingPhoneUri = null
            pendingContactUri = null
            when {
                !granted -> fail("Contacts permission is needed to pick a number")
                phone != null -> readPickedPhone(phone, allowPermissionRetry = false)
                contact != null -> readContactNumbers(contact)
                else -> pendingSlot = NO_SLOT
            }
        }

    /** Opens the system picker to fill [slot]. */
    fun pick(slot: Int) {
        pendingSlot = slot
        try {
            phonePick.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
        } catch (_: ActivityNotFoundException) {
            try {
                contactPick.launch(Intent(Intent.ACTION_PICK, Contacts.CONTENT_URI))
            } catch (_: ActivityNotFoundException) {
                fail("No contacts app to pick from")
            }
        }
    }

    // ---- usual way -------------------------------------------------------------------------------

    private fun readPickedPhone(uri: Uri, allowPermissionRetry: Boolean = true) {
        val picked = try {
            queryPhoneRow(uri)
        } catch (_: SecurityException) {
            if (allowPermissionRetry && !hasContactsPermission()) {
                pendingPhoneUri = uri
                contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                return
            }
            null
        }
        if (picked == null) fail("Couldn't read that number") else deliver(picked)
    }

    private fun queryPhoneRow(uri: Uri): PickedNumber? {
        val projection = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.LOOKUP_KEY, Phone.TYPE, Phone.LABEL)
        activity.contentResolver.query(uri, projection, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            val number = c.getString(1)?.trim().orEmpty()
            if (number.isEmpty()) return null
            return PickedNumber(
                name = c.getString(0)?.takeIf { it.isNotBlank() } ?: number,
                number = number,
                lookupKey = c.getString(2),
                label = typeLabel(c.getInt(3), c.getString(4)),
            )
        }
        return null
    }

    // ---- fallback (needs READ_CONTACTS) ------------------------------------------------------------

    private fun readContactNumbers(contactUri: Uri) {
        try {
            var contactId = -1L
            var name = ""
            var lookupKey: String? = null
            activity.contentResolver.query(
                contactUri, arrayOf(Contacts._ID, Contacts.DISPLAY_NAME, Contacts.LOOKUP_KEY), null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    contactId = c.getLong(0)
                    name = c.getString(1).orEmpty()
                    lookupKey = c.getString(2)
                }
            }
            if (contactId < 0) return fail("Couldn't read that contact")

            val numbers = mutableListOf<PickedNumber>()
            val seen = HashSet<String>()
            activity.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.NUMBER, Phone.TYPE, Phone.LABEL),
                "${Phone.CONTACT_ID} = ?",
                arrayOf(contactId.toString()),
                "${Phone.IS_SUPER_PRIMARY} DESC", // the default number first
            )?.use { c ->
                while (c.moveToNext()) {
                    val number = c.getString(0)?.trim().orEmpty()
                    val digits = number.filter { it.isDigit() || it == '+' }
                    if (digits.isEmpty() || !seen.add(digits)) continue
                    numbers += PickedNumber(name.ifBlank { number }, number, lookupKey, typeLabel(c.getInt(1), c.getString(2)))
                }
            }
            when (numbers.size) {
                0 -> fail("That contact has no phone number")
                1 -> deliver(numbers[0])
                else -> chooseNumber(name, numbers) { chosen ->
                    if (chosen == null) pendingSlot = NO_SLOT else deliver(chosen)
                }
            }
        } catch (_: SecurityException) {
            fail("Contacts permission is needed to pick a number")
        }
    }

    // ---- helpers -------------------------------------------------------------------------------

    private fun typeLabel(type: Int, custom: String?): String? =
        Phone.getTypeLabel(activity.resources, type, custom)?.toString()?.takeIf { it.isNotBlank() }

    private fun hasContactsPermission() =
        ContextCompat.checkSelfPermission(activity, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun deliver(picked: PickedNumber) {
        val slot = pendingSlot
        pendingSlot = NO_SLOT
        if (slot in SLOTS) onPicked(slot, picked)
    }

    private fun fail(message: String) {
        pendingSlot = NO_SLOT
        onFailed(message)
    }

    private companion object {
        const val NO_SLOT = -1
    }
}
