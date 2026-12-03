package com.apkorbit.store.system

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * If APKOrbit crashes, the error is saved, and the next launch shows it (plain Android views,
 * nothing that could fail again) with a button to copy it, so it can be reported without a
 * computer. While a report waits, the app skips its normal start-up.
 */
object CrashReport {
    private fun file(context: Context) = File(context.filesDir, "last_crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext ?: context
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Keep the first error: later ones (e.g. a widget while start-up is skipped) only follow from it.
            if (!file(app).exists()) runCatching {
                val version = currentVersion(app)
                file(app).writeText(
                    "APKOrbit $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
                        "${Build.MANUFACTURER} ${Build.MODEL}\nThread: ${thread.name}\n\n" + error.stackTraceToString(),
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun currentVersion(context: Context) =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()

    /**
     * A report from this version is waiting. One left by an older version (the app was updated
     * since) is dropped without being shown: whatever it was about may well be fixed.
     */
    fun pending(context: Context): Boolean {
        val f = file(context)
        if (!f.exists()) return false
        val first = runCatching { f.useLines { it.firstOrNull() } }.getOrNull().orEmpty()
        if (!first.startsWith("APKOrbit ${currentVersion(context)} ")) {
            f.delete()
            return false
        }
        return true
    }

    /**
     * A new GitHub issue on the bug form, filled in with the error, for the person to look over
     * and submit with their own account. Nothing is sent without them. Titles start with
     * "[Crash]" so these reports can be found and fixed. Long traces are cut to keep the link
     * within what browsers and GitHub accept.
     */
    internal fun issueUrl(report: String, version: String): Uri {
        val lines = report.lines()
        val device = lines.firstOrNull().orEmpty()
        val trace = lines.drop(1).dropWhile { it.isBlank() || it.startsWith("Thread:") }
        val cause = trace.firstOrNull { it.isNotBlank() }.orEmpty().take(90)
        val body = buildString {
            lines.getOrNull(1)?.takeIf { it.startsWith("Thread:") }?.let { append(it).append("\n\n") }
            append("```\n")
            append(trace.take(MAX_LINES).joinToString("\n").take(MAX_CHARS))
            append("\n```")
        }
        return Uri.parse("https://github.com/${SelfUpdate.REPO}/issues/new").buildUpon()
            .appendQueryParameter("template", "bug_report.yml")
            .appendQueryParameter("title", "[Crash] $version: $cause")
            .appendQueryParameter("version", version)
            .appendQueryParameter("device", device)
            .appendQueryParameter("what", body)
            .build()
    }

    private const val MAX_LINES = 45
    private const val MAX_CHARS = 3500

    /** Shows the saved error instead of the app, once. Returns false when there is none. */
    fun showIfPending(activity: Activity): Boolean {
        if (!pending(activity)) return false
        val f = file(activity)
        val text = runCatching { f.readText() }.getOrDefault("")
        // Shown once: closing this screen any way (even without a button) won't bring it back.
        f.delete()
        val pad = (16 * activity.resources.displayMetrics.density).toInt()
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad * 2)
            setBackgroundColor(Color.rgb(11, 16, 32))
        }
        root.addView(TextView(activity).apply {
            setText(com.apkorbit.store.R.string.crash_title)
            setTextColor(Color.WHITE)
            textSize = 20f
        })
        root.addView(TextView(activity).apply {
            setText(com.apkorbit.store.R.string.crash_body)
            setTextColor(Color.rgb(170, 180, 200))
            setPadding(0, pad / 2, 0, pad)
        })
        root.addView(ScrollView(activity).apply {
            addView(TextView(activity).apply {
                this.text = text
                setTextColor(Color.rgb(220, 225, 235))
                textSize = 11f
                setTextIsSelectable(true)
                typeface = android.graphics.Typeface.MONOSPACE
                textDirection = android.view.View.TEXT_DIRECTION_LTR
            })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val buttons = LinearLayout(activity).apply { gravity = Gravity.END; setPadding(0, pad, 0, 0) }
        // Full width above the other two: the main action, and its label is the longest.
        root.addView(Button(activity).apply {
            setText(com.apkorbit.store.R.string.crash_report)
            setOnClickListener {
                val open = Intent(Intent.ACTION_VIEW, issueUrl(text, currentVersion(activity).orEmpty()))
                if (runCatching { activity.startActivity(open) }.isFailure) {
                    // No browser: copying is the next best thing.
                    activity.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("APKOrbit crash", text))
                    Toast.makeText(activity, com.apkorbit.store.R.string.crash_copied, Toast.LENGTH_SHORT).show()
                }
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = pad })
        buttons.addView(Button(activity).apply {
            setText(com.apkorbit.store.R.string.crash_copy)
            setOnClickListener {
                activity.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("APKOrbit crash", text))
                Toast.makeText(activity, com.apkorbit.store.R.string.crash_copied, Toast.LENGTH_SHORT).show()
            }
        })
        buttons.addView(Button(activity).apply {
            setText(com.apkorbit.store.R.string.crash_continue)
            setOnClickListener {
                // Start fresh: the normal start-up was skipped while the report waited.
                activity.startActivity(Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        })
        root.addView(buttons)
        activity.setContentView(root)
        // The app's start-up was skipped for this screen: leaving it any other way than Continue
        // ends this half-started session, so the next launch starts normally.
        activity.application.registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityStopped(a: Activity) {
                if (a === activity && !a.isChangingConfigurations) android.os.Process.killProcess(android.os.Process.myPid())
            }
            override fun onActivityCreated(a: Activity, b: android.os.Bundle?) = Unit
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityResumed(a: Activity) = Unit
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, b: android.os.Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = Unit
        })
        return true
    }
}
