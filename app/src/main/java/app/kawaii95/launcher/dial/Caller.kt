package app.kawaii95.launcher.dial

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Places calls with ACTION_CALL once CALL_PHONE is granted (asked the first time). If it's denied,
 * the dialer opens with the number filled in instead. Adapted from the starter's QuickDialCaller.
 *
 * Create it in the activity's onCreate: it registers a permission launcher.
 */
class Caller(private val activity: ComponentActivity) {

    /** Number waiting for the permission answer. */
    private var pendingUri: Uri? = null

    private val permission =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val uri = pendingUri ?: return@registerForActivityResult
            pendingUri = null
            if (granted) placeCall(uri) else openDialer(uri)
        }

    fun call(number: String) {
        val uri = Uri.fromParts("tel", number, null)
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            placeCall(uri)
        } else {
            // After "Don't ask again" this answers "denied" at once, so it goes to the dialer.
            pendingUri = uri
            permission.launch(Manifest.permission.CALL_PHONE)
        }
    }

    /** Opens the dialer with [digits] typed in (hold 0 sends "+"). */
    fun openDialer(digits: String) = openDialer(Uri.fromParts("tel", digits, null))

    private fun placeCall(uri: Uri) {
        try {
            activity.startActivity(Intent(Intent.ACTION_CALL, uri))
        } catch (_: SecurityException) {
            openDialer(uri)
        } catch (_: ActivityNotFoundException) {
            openDialer(uri)
        }
    }

    private fun openDialer(uri: Uri) {
        try {
            activity.startActivity(Intent(Intent.ACTION_DIAL, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, "No phone app on this phone", Toast.LENGTH_SHORT).show()
        }
    }
}
