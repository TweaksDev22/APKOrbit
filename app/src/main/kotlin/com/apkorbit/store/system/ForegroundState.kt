package com.apkorbit.store.system

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks whether one of APKOrbit's own activities is actually on screen (resumed).
 *
 * This is deliberately *not* based on process importance: while a download runs, the foreground
 * [com.apkorbit.store.install.DownloadService] keeps the whole process at IMPORTANCE_FOREGROUND even
 * when no window is visible, so a process-importance check would wrongly report the UI as foreground
 * and try to pop the system install dialog where it cannot appear. Counting resumed activities tells
 * us the truth, so an install that needs the user can fall back to a notification instead of hanging.
 */
object ForegroundState {
    private val resumed = AtomicInteger(0)

    /** True when at least one of our activities is resumed (really visible to the user). */
    val hasVisibleActivity: Boolean get() = resumed.get() > 0

    fun register(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) { resumed.incrementAndGet() }
            override fun onActivityPaused(activity: Activity) { resumed.updateAndGet { if (it > 0) it - 1 else 0 } }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
