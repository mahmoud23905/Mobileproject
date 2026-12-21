package com.example.neuroguard

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AgentTools(private val context: Context) {

    fun reviewUserVitals(limit: Int = 5): String {
        return try {
            val db = VitalDatabaseHelper(context).readableDatabase
            val cursor = db.rawQuery(
                "SELECT heart_rate, gsr, status, timestamp FROM vitals ORDER BY timestamp DESC LIMIT ?",
                arrayOf(limit.toString())
            )
            val rows = mutableListOf<String>()
            val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
            cursor.use {
                while (it.moveToNext()) {
                    val hr = it.getInt(0)
                    val gsr = it.getFloat(1)
                    val status = it.getString(2) ?: "Normal"
                    val time = fmt.format(Date(it.getLong(3)))
                    rows.add("- الساعة $time: النبض $hr BPM، التوتر GSR $gsr ($status)")
                }
            }
            if (rows.isEmpty()) {
                "لا توجد قراءات سابقة مسجلة في قاعدة البيانات حتى الآن."
            } else {
                "آخر ${rows.size} قراءات للمستخدم:\n" + rows.joinToString("\n")
            }
        } catch (e: Exception) {
            "تعذر قراءة السجل السابق: ${e.message}"
        }
    }

    fun openBreathingScreen(durationSeconds: Int = 60): String {
        val intent = Intent(context, BreathingActivity::class.java).apply {
            putExtra("DURATION_SECONDS", durationSeconds)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "تم فتح شاشة تمارين التنفس الموجهة لمدة $durationSeconds ثانية."
    }

    fun openCameraPpg(): String {
        val intent = Intent(context, CameraPpgActivity::class.java).apply {
            putExtra(CameraPpgActivity.EXTRA_AUTO_SYNC, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "تم فتح شاشة قياس النبض الحقيقي بالكاميرا والفلاش."
    }

    fun logEmergencyRecord(bpm: Int, gsr: Float, note: String): String {
        VitalDatabaseHelper(context).insertReading(bpm, gsr, "EMERGENCY: $note")
        return "تم تسجيل حالة الطوارئ في قاعدة البيانات (النبض: $bpm، GSR: $gsr، ملاحظة: $note)."
    }

    fun prepareSosCall(phoneNumber: String = "123"): String {
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$phoneNumber")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(dialIntent)
        return "تم تجهيز شاشة الاتصال برقم الطوارئ $phoneNumber."
    }
}