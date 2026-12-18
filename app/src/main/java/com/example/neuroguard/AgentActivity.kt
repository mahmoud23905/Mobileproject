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
    private lateinit var btnToggleTts: Button
    private lateinit var tvLog: TextView

    private var ttsEngineReady = false
    private var ttsArabicReady = false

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
        btnToggleTts = findViewById(R.id.btnToggleTts)
        val btnVoice = findViewById<Button>(R.id.btnVoiceCommand)
        val btnPresetStress = findViewById<Button>(R.id.btnPresetStress)
        val btnPresetSos = findViewById<Button>(R.id.btnPresetSos)
        tvLog = findViewById(R.id.tvAgentLog)

        VoiceFeedbackManager.init(this) { ready, arabic ->
            runOnUiThread {
                ttsEngineReady = ready
                ttsArabicReady = arabic
                updateVoiceButtonLabel()
            }
        }
        updateVoiceButtonLabel()

        val tools = AgentTools(this)
        val agent = NeuroGuardAgent(apiKey = geminiApiKey, tools = tools)
        lifecycleScope.launch { agent.warmUp() }

        btnToggleTts.setOnClickListener {
            VoiceFeedbackManager.isVoiceEnabled = !VoiceFeedbackManager.isVoiceEnabled
            if (!VoiceFeedbackManager.isVoiceEnabled) {
                VoiceFeedbackManager.stop()
            } else {
                VoiceFeedbackManager.speak(this, "الرد الصوتي شغال معاك دلوقتي")
            }
            updateVoiceButtonLabel()
        }

        btnPresetStress.setOnClickListener {
            etPrompt.setText("أنا متوتر ومخنوق جداً دلوقتي")
        }

        btnPresetSos.setOnClickListener {
            etPrompt.setText("حالة طوارئ شديدة، قلبي بيدق بسرعة جداً والنبض 135")
        }

        btnVoice.setOnClickListener {
            VoiceFeedbackManager.stop()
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
                val (bpm, gsr, source) = getLatestVitalsOrDefault(message)
                val result = agent.processUserMessage(
                    userMessage = message,
                    currentBpm = bpm,
                    currentGsr = gsr,
                    vitalsSource = source
                )
                tvLog.text = result
                VoiceFeedbackManager.speak(this@AgentActivity, result)
                btnSend.isEnabled = true
            }
        }
    }

    private fun updateVoiceButtonLabel() {
        btnToggleTts.text = when {
            !VoiceFeedbackManager.isVoiceEnabled -> "الرد الصوتي: صامت"
            !ttsEngineReady -> "الرد الصوتي: جاري التجهيز..."
            ttsArabicReady -> "الرد الصوتي: شغال (عربي)"
            else -> "الرد الصوتي: شغال (EN)"
        }
    }

    private fun extractExplicitBpm(message: String): Int? {
        val normalized = message
            .replace('٠', '0').replace('١', '1').replace('٢', '2').replace('٣', '3')
            .replace('٤', '4').replace('٥', '5').replace('٦', '6').replace('٧', '7')
            .replace('٨', '8').replace('٩', '9')
        val patterns = listOf(
            Regex("(?:نبض\\S*|قلب\\S*|bpm|hr)(?:\\s+\\S+){0,2}\\s*[:=]?\\s*(\\d{2,3})", RegexOption.IGNORE_CASE),
            Regex("(\\d{2,3})\\s*(?:نبضة|نبضه|bpm)", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val match = p.find(normalized)
            val value = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (value != null && value in 35..220) {
                return value
            }
        }
        return null
    }

    private suspend fun getLatestVitalsOrDefault(message: String): Triple<Int, Float, String> = withContext(Dispatchers.IO) {
        val typedBpm = extractExplicitBpm(message)
        if (typedBpm != null) {
            val estGsr = if (typedBpm >= 105) 820f else 310f
            return@withContext Triple(typedBpm, estGsr, "الرقم المذكور في رسالتك")
        }

        val cloud = CloudSyncService.fetchLiveTelemetry()
        if (cloud != null && cloud.heartRate in 35..220) {
            return@withContext Triple(
                cloud.heartRate,
                cloud.gsr,
                "آخر قراءة لايف من " + cloud.source + " (" + cloud.timestamp + ")"
            )
        }

        try {
            val db = VitalDatabaseHelper(this@AgentActivity).readableDatabase
            val cursor = db.rawQuery(
                "SELECT heart_rate, gsr FROM vitals WHERE status NOT LIKE 'EMERGENCY:%' ORDER BY timestamp DESC LIMIT 1",
                null
            )
            cursor.use {
                if (it.moveToFirst()) {
                    return@withContext Triple(it.getInt(0), it.getFloat(1), "آخر قراءة مسجلة على الموبايل")
                }
            }
        } catch (_: Exception) {
        }

        Triple(74, 310f, "قراءة افتراضية طبيعية (لا توجد قراءة حديثة)")
    }
}