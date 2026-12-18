package com.example.neuroguard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class NeuroGuardMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null
    private var lastCommandTs = 0L
    private var lastTamperNotifiedTs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isRunning = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning = true
        val ongoingNotif = buildOngoingNotification("Listening for ESP32 & Remote Caregiver Commands...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(MONITOR_NOTIF_ID, ongoingNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(MONITOR_NOTIF_ID, ongoingNotif)
        }

        startCloudMonitorLoop()
        return START_STICKY
    }

    private fun startCloudMonitorLoop() {
        pollJob?.cancel()
        pollJob = serviceScope.launch {
            while (isActive) {
                val cmd = CloudSyncService.fetchRemoteCommand()
                if (cmd != null && cmd.action == "START_BREATHING" && cmd.timestamp > lastCommandTs) {
                    lastCommandTs = cmd.timestamp
                    HapticAlertHelper.triggerEmergencyAlert(this@NeuroGuardMonitorService)
                    showActionableAlert(
                        title = "Remote Calm Intervention",
                        body = cmd.source + " triggered guided breathing therapy."
                    )
                }

                val live = CloudSyncService.fetchLiveTelemetry()
                val now = System.currentTimeMillis()
                if (live != null && live.lockStatus.contains("TAMPER", ignoreCase = true) && now - lastTamperNotifiedTs > 20000L) {
                    lastTamperNotifiedTs = now
                    HapticAlertHelper.triggerEmergencyAlert(this@NeuroGuardMonitorService)
                    showActionableAlert(
                        title = "CRITICAL TAMPER ALERT (" + live.heartRate + " BPM)",
                        body = "Bracelet lock breached. Tap Start Breathing or verify Caregiver PIN."
                    )
                }

                delay(3500)
            }
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val ongoing = NotificationChannel(
                CHANNEL_MONITOR,
                "NeuroGuard Live Monitor",
                NotificationManager.IMPORTANCE_LOW
            )
            val alerts = NotificationChannel(
                CHANNEL_ALERTS,
                "NeuroGuard Emergency Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            }
            manager?.createNotificationChannel(ongoing)
            manager?.createNotificationChannel(alerts)
        }
    }

    private fun buildOngoingNotification(statusText: String): Notification {
        val openIntent = Intent(this, PatientActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("NeuroGuard Background Shield Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openPending)
            .build()
    }

    private fun showActionableAlert(title: String, body: String) {
        val breathingIntent = Intent(this, BreathingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val breathingPending = PendingIntent.getActivity(
            this,
            21,
            breathingIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DISMISS_ALERT
        }
        val dismissPending = PendingIntent.getBroadcast(
            this,
            22,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(breathingPending)
            .addAction(android.R.drawable.ic_media_play, "Start Breathing", breathingPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissPending)
            .build()

        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(ALERT_NOTIF_ID, notification)
    }

    override fun onDestroy() {
        isRunning = false
        pollJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_MONITOR = "neuroguard_monitor_channel"
        const val CHANNEL_ALERTS = "neuroguard_alerts_channel"
        const val MONITOR_NOTIF_ID = 701
        const val ALERT_NOTIF_ID = 702
        const val ACTION_STOP = "com.example.neuroguard.STOP_MONITOR"
        @Volatile
        var isRunning: Boolean = false
    }
}