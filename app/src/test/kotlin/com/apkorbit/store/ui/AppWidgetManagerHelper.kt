package com.apkorbit.store.ui

import android.content.Context
import android.widget.RemoteViews

/** Test access to the widget's views without a launcher. */
object AppWidgetManagerHelper {
    fun views(context: Context): RemoteViews {
        val m = com.apkorbit.store.widget.UpdatesWidget::class.java.declaredClasses
        val companion = com.apkorbit.store.widget.UpdatesWidget.Companion
        val method = companion::class.java.getDeclaredMethod("views", Context::class.java).apply { isAccessible = true }
        return method.invoke(companion, context) as RemoteViews
    }
}
