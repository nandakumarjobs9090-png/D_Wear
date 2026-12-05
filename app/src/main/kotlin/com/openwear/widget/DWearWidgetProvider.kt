package com.openwear.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.openwear.MainActivity
import com.openwear.R

class DWearWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        private const val PREFS = "d_wear_widget"
        private const val KEY_STEPS = "steps"
        private const val KEY_HR = "hr"
        private const val KEY_BATTERY = "battery"
        private const val KEY_CONNECTED = "connected"

        fun saveAndRefresh(
            context: Context,
            steps: Int? = null,
            hr: Int? = null,
            battery: Int? = null,
            connected: Boolean? = null
        ) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit().apply {
                steps?.let { putInt(KEY_STEPS, it) }
                hr?.let { putInt(KEY_HR, it) }
                battery?.let { putInt(KEY_BATTERY, it) }
                connected?.let { putBoolean(KEY_CONNECTED, it) }
            }.apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DWearWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val steps = prefs.getInt(KEY_STEPS, 0)
            val hr = prefs.getInt(KEY_HR, 0)
            val battery = prefs.getInt(KEY_BATTERY, -1)
            val connected = prefs.getBoolean(KEY_CONNECTED, false)

            val views = RemoteViews(context.packageName, R.layout.widget_d_wear)
            views.setTextViewText(R.id.widget_steps, steps.toString())
            views.setTextViewText(R.id.widget_hr, if (hr > 0) hr.toString() else "--")
            views.setTextViewText(R.id.widget_battery, if (battery >= 0) "$battery%" else "--%")
            views.setTextViewText(R.id.widget_status, if (connected) "Connected" else "Offline")

            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
