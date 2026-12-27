package com.example.autocast

import android.app.Activity
import java.lang.ref.WeakReference

object ActivityRegistry {
    private var settingsActivity = WeakReference<Activity>(null)

    @Synchronized
    fun registerSettings(activity: Activity) {
        settingsActivity = WeakReference(activity)
    }

    @Synchronized
    fun unregisterSettings(activity: Activity) {
        if (settingsActivity.get() === activity) {
            settingsActivity.clear()
        }
    }

    fun closeSettingsIfOpen() {
        val activity = synchronized(this) { settingsActivity.get() } ?: return
        activity.runOnUiThread {
            if (!activity.isFinishing && !activity.isDestroyed) {
                activity.finishAndRemoveTask()
            }
        }
    }
}
