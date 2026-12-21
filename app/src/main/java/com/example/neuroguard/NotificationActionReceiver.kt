package com.example.neuroguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_DISMISS_ALERT) {
            NotificationManagerCompat.from(context).cancel(NeuroGuardMonitorService.ALERT_NOTIF_ID)
            Thread {
                CloudSyncService.clearRemoteCommand()
            }.start()
        }
    }

    companion object {
        const val ACTION_DISMISS_ALERT = "com.example.neuroguard.ACTION_DISMISS_ALERT"
    }
}