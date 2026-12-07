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
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ClinicLlmActivity : AppCompatActivity() {

    private lateinit var etClinicPrompt: EditText
    private lateinit var btnSendClinicPrompt: Button
    private lateinit var tvClinicLlmResponse: TextView
    private lateinit var tvClinicRequiredInfoHeader: TextView
    private lateinit var tvClinicRequiredInfo: TextView

    private val db: AppDatabase? by lazy {
        try {
            AppDatabase.getInstance(applicationContext)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    private lateinit var agentTools: AgentTools

    // Persistent Chat Session Memory for current activity session
    private val conversationHistory = mutableListOf<Pair<String, String>>()
    private var cachedDbSummary: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_clinic_llm)

        agentTools = AgentTools(this)

        etClinicPrompt = findViewById(R.id.etClinicPrompt)
        btnSendClinicPrompt = findViewById(R.id.btnSendClinicPrompt)
        tvClinicLlmResponse = findViewById(R.id.tvClinicLlmResponse)
        tvClinicRequiredInfoHeader = findViewById(R.id.tvClinicRequiredInfoHeader)
        tvClinicRequiredInfo = findViewById(R.id.tvClinicRequiredInfo)

        btnSendClinicPrompt.setOnClickListener {
            val userPrompt = etClinicPrompt.text.toString().trim()
            if (userPrompt.isEmpty()) {
                Toast.makeText(this, "Please enter a clinical query first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Clear EditText immediately upon sending message
            etClinicPrompt.setText("")
            tvClinicLlmResponse.text = "Clinical AI is analyzing query..."

            val userRequestsDbInfo = checkDbInfoKeywords(userPrompt)

            lifecycleScope.launch(Dispatchers.IO) {
                var systemContext = "You are NeuroGuard Clinical AI Assistant. Provide professional clinical insights and recommendations."

                if (userRequestsDbInfo) {
                    if (cachedDbSummary == null) {
                        cachedDbSummary = fetchDatabaseRecords()
                    }
                    systemContext += "\n\nRetrieved Patient Database Records:\n$cachedDbSummary"
                }

                val response = LlmApiClient.generateResponse(userPrompt, systemContext, conversationHistory)

                // Add to persistent chat history session
                conversationHistory.add("User" to userPrompt)
                conversationHistory.add("Assistant" to response)

                withContext(Dispatchers.Main) {
                    tvClinicLlmResponse.text = response

                    if (userRequestsDbInfo && cachedDbSummary != null) {
                        tvClinicRequiredInfoHeader.visibility = View.VISIBLE
                        tvClinicRequiredInfo.visibility = View.VISIBLE
                        tvClinicRequiredInfo.text = cachedDbSummary
                    }
                }
            }
        }
    }

    private fun checkDbInfoKeywords(prompt: String): Boolean {
        val lower = prompt.lowercase()
        return lower.contains("database") || lower.contains("db") ||
                lower.contains("record") || lower.contains("records") ||
                lower.contains("vitals") || lower.contains("history") ||
                lower.contains("data") || lower.contains("info") ||
                lower.contains("show") || lower.contains("get") ||
                lower.contains("retrieve") || lower.contains("قاعدة") ||
                lower.contains("سجل") || lower.contains("قراءات") || lower.contains("بيانات")
    }

    private suspend fun fetchDatabaseRecords(): String = withContext(Dispatchers.IO) {
        val dbSummaryBuilder = StringBuilder()

        try {
            val roomReadings = db?.readingDao()?.getallreadings()?.firstOrNull()
            if (!roomReadings.isNullOrEmpty()) {
                dbSummaryBuilder.append("Room Database Records (${roomReadings.size}):\n")
                roomReadings.take(5).forEachIndexed { idx, r ->
                    dbSummaryBuilder.append("${idx + 1}. HR: ${r.heartrate} BPM, GSR: ${r.gsr}, Status: ${r.stresslevel}, Note: ${r.note}\n")
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (dbSummaryBuilder.isEmpty()) {
            val sqliteSummary = agentTools.reviewUserVitals(5)
            dbSummaryBuilder.append(sqliteSummary)
        }

        dbSummaryBuilder.toString().ifBlank { "No vital records currently registered in database." }
    }
}
