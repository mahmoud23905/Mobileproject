package com.example.neuroguard

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PatientLlmActivity : AppCompatActivity() {

    private lateinit var etPatientPrompt: EditText
    private lateinit var btnSendPatientPrompt: Button
    private lateinit var tvPatientLlmResponse: TextView
    private lateinit var tvPatientTipsHeader: TextView
    private lateinit var tvPatientTips: TextView

    // Persistent Chat Session Memory for current activity session
    private val conversationHistory = mutableListOf<Pair<String, String>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patient_llm)

        etPatientPrompt = findViewById(R.id.etPatientPrompt)
        btnSendPatientPrompt = findViewById(R.id.btnSendPatientPrompt)
        tvPatientLlmResponse = findViewById(R.id.tvPatientLlmResponse)
        tvPatientTipsHeader = findViewById(R.id.tvPatientTipsHeader)
        tvPatientTips = findViewById(R.id.tvPatientTips)

        btnSendPatientPrompt.setOnClickListener {
            val userPrompt = etPatientPrompt.text.toString().trim()
            if (userPrompt.isEmpty()) {
                Toast.makeText(this, "Please enter a message first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Clear EditText immediately upon sending message
            etPatientPrompt.setText("")
            tvPatientLlmResponse.text = "AI is thinking..."

            // Check if user prompt mentions stress, cravings, or anxiety
            val shouldShowTips = checkTriggerKeywords(userPrompt)

            lifecycleScope.launch(Dispatchers.IO) {
                val systemContext = "You are NeuroGuard Patient AI Assistant. Provide helpful, empathetic health guidance for patient wellness and stress management."
                val response = LlmApiClient.generateResponse(userPrompt, systemContext, conversationHistory)

                // Add to persistent chat history session
                conversationHistory.add("User" to userPrompt)
                conversationHistory.add("Assistant" to response)

                withContext(Dispatchers.Main) {
                    tvPatientLlmResponse.text = response

                    if (shouldShowTips) {
                        displayTipsForPrompt(userPrompt)
                    }
                }
            }
        }
    }

    private fun checkTriggerKeywords(prompt: String): Boolean {
        val lower = prompt.lowercase()
        return lower.contains("stress") || lower.contains("stressed") ||
                lower.contains("craving") || lower.contains("cravings") ||
                lower.contains("anxious") || lower.contains("anxiety") ||
                lower.contains("relax") || lower.contains("help") ||
                lower.contains("توتر") || lower.contains("رغبة") || lower.contains("قلق")
    }

    private fun displayTipsForPrompt(prompt: String) {
        val lower = prompt.lowercase()
        val tips = when {
            lower.contains("craving") || lower.contains("cravings") || lower.contains("رغبة") -> listOf(
                "• Craving Tip 1: Drink a large glass of ice-cold water to reset sensory signals.",
                "• Craving Tip 2: Engage in 4-7-8 breathing (Inhale 4s, Hold 7s, Exhale 8s).",
                "• Craving Tip 3: Distract your hands with a 5-minute physical activity or walk."
            )
            else -> listOf(
                "• Stress Relief Tip 1: Take 5 slow, deep abdominal breaths to calm down.",
                "• Stress Relief Tip 2: Step away from screens and stretch your shoulders and neck.",
                "• Stress Relief Tip 3: Listen to calming audio or open Guided Breathing Exercises."
            )
        }

        tvPatientTipsHeader.visibility = View.VISIBLE
        tvPatientTips.visibility = View.VISIBLE
        tvPatientTips.text = tips.joinToString("\n")
    }
}
