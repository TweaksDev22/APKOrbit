package com.apkorbit.store.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.apkorbit.store.MainActivity
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.R
import com.apkorbit.store.data.settings.AppSettings
import com.apkorbit.store.notify.UpdateCheckWorker

/** Home-screen widget: how many updates are waiting, and an "Update all" button. */
class UpdatesWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_UPDATE_ALL) {
            WorkManager.getInstance(context).enqueue(
                OneTimeWorkRequestBuilder<UpdateCheckWorker>().setInputData(workDataOf(UpdateCheckWorker.KEY_INSTALL_ALL to true)).build(),
            )
        }
    }

    companion object {
        private const val ACTION_UPDATE_ALL = "com.apkorbit.store.widget.UPDATE_ALL"

        /** Redraws every placed widget with the latest count. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, UpdatesWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, views(context)) }
        }

        private fun views(context: Context): RemoteViews {
            val text = AppSettings.localized(context)
            val pending = (context.applicationContext as OrbitApp).graph.local.pendingUpdates()
            return RemoteViews(context.packageName, R.layout.widget_updates).apply {
                setTextViewText(R.id.widget_title, text.getString(R.string.app_name))
                if (pending.isEmpty()) {
                    setTextViewText(R.id.widget_count, "✓")
                    setTextViewText(R.id.widget_label, text.getString(R.string.updates_none))
                    setViewVisibility(R.id.widget_button, View.GONE)
                } else {
                    setTextViewText(R.id.widget_count, pending.size.toString())
                    setTextViewText(R.id.widget_label, pending.take(3).joinToString(AppSettings(context).language.comma) { it.name })
                    setViewVisibility(R.id.widget_button, View.VISIBLE)
                    setTextViewText(R.id.widget_button, text.getString(R.string.updates_all, pending.size))
                }
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(
                        context, 0,
                        Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                setOnClickPendingIntent(
                    R.id.widget_button,
                    PendingIntent.getBroadcast(
                        context, 1, Intent(context, UpdatesWidget::class.java).setAction(ACTION_UPDATE_ALL),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
        }
    }
}
