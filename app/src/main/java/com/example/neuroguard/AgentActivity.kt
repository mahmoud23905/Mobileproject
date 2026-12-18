package com.example.neuroguard

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AgentActivity : AppCompatActivity() {

    private val geminiApiKey = BuildConfig.GEMINI_API_KEY
    private lateinit var etPrompt: EditText
    private lateinit var btnSend: Button
    private lateinit var tvLog: TextView

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrEmpty()) {
                etPrompt.setText(spoken)
                btnSend.performClick()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_agent)

        etPrompt = findViewById(R.id.etUserPrompt)
        btnSend = findViewById(R.id.btnSendToAgent)
        val btnVoice = findViewById<Button>(R.id.btnVoiceCommand)
        val btnPresetStress = findViewById<Button>(R.id.btnPresetStress)
        val btnPresetSos = findViewById<Button>(R.id.btnPresetSos)
        tvLog = findViewById(R.id.tvAgentLog)

        val tools = AgentTools(this)
        val agent = NeuroGuardAgent(apiKey = geminiApiKey, tools = tools)

        btnPresetStress.setOnClickListener {
            etPrompt.setText("أنا متوتر ومخنوق جداً دلوقتي")
        }

        btnPresetSos.setOnClickListener {
            etPrompt.setText("حالة طوارئ شديدة، قلبي بيدق بسرعة جداً والنبض 135")
        }

        btnVoice.setOnClickListener {
            val voiceIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "اتكلم وقول حاسس بإيه دلوقتي...")
            }
            try {
                voiceLauncher.launch(voiceIntent)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "Voice recognition not available on this device", Toast.LENGTH_SHORT).show()
            }
        }

        btnSend.setOnClickListener {
            val message = etPrompt.text.toString().trim()
            if (message.isEmpty()) return@setOnClickListener

            btnSend.isEnabled = false
            tvLog.text = "جاري التفكير ومراجعة بياناتك..."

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