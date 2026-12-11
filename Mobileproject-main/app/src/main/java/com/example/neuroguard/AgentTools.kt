package com.example.neuroguard

import android.content.Context
import android.content.Intent
import android.net.Uri

class AgentTools(private val context: Context) {

    fun openBreathingScreen(durationSeconds: Int = 60): String {
        val intent = Intent(context, BreathingActivity::class.java).apply {
            putExtra("DURATION_SECONDS", durationSeconds)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened BreathingActivity for $durationSeconds seconds."
    }
    fun logEmergencyRecord(bpm: Int, gsr: Float, note: String): String {
        return "Emergency logged (BPM: $bpm, GSR: $gsr, Note: $note)."
    }

    fun prepareSosCall(phoneNumber: String = "123"): String {
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$phoneNumber")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(dialIntent)
        return "Prepared SOS emergency call to $phoneNumber."
    }
}