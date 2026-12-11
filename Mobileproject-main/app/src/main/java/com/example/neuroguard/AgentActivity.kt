package com.example.neuroguard

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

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
            tvLog.text = "⏳ جاري تحليل الحالة بواسطة Gemini Agent واختيار الأداة المناسبة..."

            val isSos = message.contains("طوارئ") || message.contains("135")
            val simulatedBpm = if (isSos) 135 else 112
            val simulatedGsr = if (isSos) 890f else 710f

            lifecycleScope.launch {
                val result = agent.processUserMessage(
                    userMessage = message,
                    currentBpm = simulatedBpm,
                    currentGsr = simulatedGsr
                )
                tvLog.text = "✅ النتيجة:\n$result"
                btnSend.isEnabled = true
            }
        }
    }
}