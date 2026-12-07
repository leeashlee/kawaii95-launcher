package app.kawaii95.launcher.lock

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.kawaii95.launcher.programs.AppEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * ✉ inbox on the lock screen: how many notifications each app has, nothing else.
 *
 * Android hands a notification listener every notification in full. This one only counts them
 * per app: it never reads titles, text, people or pictures, keeps nothing on disk, and drops the
 * counts when access is turned off. Off until the user allows Notification access.
 */
class LockInbox : NotificationListenerService() {

    override fun onListenerConnected() = recount()

    override fun onListenerDisconnected() {
        _counts.value = emptyMap()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = recount()

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recount()

    private fun recount() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        _counts.value = active.asSequence()
            .filter { it.packageName != packageName && it.isClearable && !it.isOngoing }
            // A group's summary repeats its children; count the children only.
            .filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            .groupingBy { it.packageName }
            .eachCount()
    }

    companion object {
        private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
        /** Package name → number of notifications. */
        val counts: StateFlow<Map<String, Int>> = _counts

        fun allowed(context: Context): Boolean =
            context.getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(ComponentName(context, LockInbox::class.java))
    }
}

/**
 * The Programs list (with each app's themed icon), shared with the lock screen so it doesn't have
 * to read every app again. Filled by the launcher; the lock screen loads it itself if empty.
 */
object AppListCache {
    @Volatile
    var apps: List<AppEntry> = emptyList()
}
