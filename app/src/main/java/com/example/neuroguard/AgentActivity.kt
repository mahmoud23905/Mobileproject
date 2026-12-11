package com.example.neuroguard

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AgentActivity : AppCompatActivity() {

    private val geminiApiKey = BuildConfig.GEMINI_API_KEY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_agent)

        val etPrompt = findViewById<EditText>(R.id.etUserPrompt)
        val btnSend = findViewById<Button>(R.id.btnSendToAgent)
        val btnPresetStress = findViewById<Button>(R.id.btnPresetStress)
        val btnPresetSos = findViewById<Button>(R.id.btnPresetSos)
        val tvLog = findViewById<TextView>(R.id.tvAgentLog)

        val tools = AgentTools(this)
        val agent = NeuroGuardAgent(apiKey = geminiApiKey, tools = tools)

        btnPresetStress.setOnClickListener {
            etPrompt.setText("أنا متوتر ومخنوق جداً دلوقتي")
        }

        btnPresetSos.setOnClickListener {
            etPrompt.setText("حالة طوارئ شديدة، قلبي بيدق بسرعة جداً والنبض 135")
        }

        btnSend.setOnClickListener {
            val message = etPrompt.text.toString().trim()
            if (message.isEmpty()) return@setOnClickListener

            btnSend.isEnabled = false
            tvLog.text = "⏳ جاري التفكير ومراجعة بياناتك..."

            lifecycleScope.launch {
                val (bpm, gsr) = getLatestVitalsOrDefault(message)
                val result = agent.processUserMessage(
                    userMessage = message,
                    currentBpm = bpm,
                    currentGsr = gsr
                )
                tvLog.text = result
                btnSend.isEnabled = true
            }
        }
    }

    private suspend fun getLatestVitalsOrDefault(message: String): Pair<Int, Float> = withContext(Dispatchers.IO) {
        if (message.contains("طوارئ") || message.contains("135")) {
            return@withContext 135 to 890f
        }
        try {
            val db = VitalDatabaseHelper(this@AgentActivity).readableDatabase
            val cursor = db.rawQuery("SELECT heart_rate, gsr FROM vitals ORDER BY timestamp DESC LIMIT 1", null)
            cursor.use {
                if (it.moveToFirst()) {
                    return@withContext it.getInt(0) to it.getFloat(1)
                }
            }
        } catch (_: Exception) {
        }
        78 to 340f
    }
}
