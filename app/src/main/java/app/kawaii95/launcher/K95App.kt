package app.kawaii95.launcher

import android.app.Application
import app.kawaii95.launcher.lock.LockWatcher

class K95App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Cheap: one receiver for screen on/off. It does nothing while the lock screen is off.
        LockWatcher.register(this)
    }
}
