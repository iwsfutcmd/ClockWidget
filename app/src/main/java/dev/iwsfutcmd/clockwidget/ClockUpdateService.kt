package dev.iwsfutcmd.clockwidget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ClockUpdateService : Service() {
    private val scope = CoroutineScope(Dispatchers.Default)
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            changes.trySend(Unit)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        startForeground(
            1, Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_sync)
                .setContentTitle(getString(R.string.app_name))
                .setOngoing(true)
                .build()
        )
        ContextCompat.registerReceiver(this, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(ACTION_RELOAD)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch {
            val power = getSystemService(PowerManager::class.java)
            changes.receive()
            while (isActive) {
                val ids = GlanceClockWidgetReceiver.ids(this@ClockUpdateService)
                if (ids.isEmpty()) {
                    stopSelf()
                    changes.receive()
                    continue
                }
                if (!power.isInteractive) {
                    changes.receive()
                    continue
                }
                val schedule = WidgetSchedule(ids.associateWith {
                    ClockPrefs(this@ClockUpdateService, it).load()
                })
                // No timer is started until the previous pass has completed.
                do {
                    val now = System.currentTimeMillis()
                    for (id in schedule.due(now)) {
                        val success = try {
                            GlanceClockWidget.tick(this@ClockUpdateService, id)
                            true
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(CHANNEL_ID, "Could not update widget $id", e)
                            false
                        }
                        schedule.updated(id, if (success) now else System.currentTimeMillis(), success)
                    }
                    val wait = schedule.nextDelay(System.currentTimeMillis())
                } while (withTimeoutOrNull(wait) { changes.receive() } == null)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        changes.trySend(Unit)
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "clock_widget_updates"
        const val ACTION_RELOAD = "dev.iwsfutcmd.clockwidget.RELOAD"
    }
}
