package dev.iwsfutcmd.clockwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class GlanceClockWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlanceClockWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        startService(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        reload(context)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        ClockPrefs.restore(context, oldWidgetIds, newWidgetIds)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = AppWidgetManager.getInstance(context)
            for (id in newWidgetIds) {
                manager.updateAppWidgetOptions(id, Bundle().apply {
                    putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true)
                })
            }
        }
        // The framework immediately follows this callback with onUpdate.
        super.onRestored(context, oldWidgetIds, newWidgetIds)
    }

    private fun reload(context: Context) {
        context.sendBroadcast(Intent(ClockUpdateService.ACTION_RELOAD).setPackage(context.packageName))
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        stopService(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        for (id in appWidgetIds) ClockPrefs(context, id).clear()
        reload(context)
    }

    companion object {
        fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, GlanceClockWidgetReceiver::class.java))

        fun startService(context: Context) {
            if (ids(context).isEmpty()) return
            try {
                context.startForegroundService(Intent(context, ClockUpdateService::class.java))
            } catch (e: IllegalStateException) {
                // Some launchers deliver the first update outside the allowed start window.
                Log.w("ClockWidget", "Service start deferred until configuration", e)
            }
        }

        fun stopService(context: Context) {
            context.stopService(Intent(context, ClockUpdateService::class.java))
        }
    }
}
