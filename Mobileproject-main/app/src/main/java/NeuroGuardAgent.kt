package com.example.neuroguard

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class NeuroGuardAgent(
    private val apiKey: String,
    private val tools: AgentTools
) {

    suspend fun processUserMessage(userMessage: String, currentBpm: Int = 78, currentGsr: Float = 320f): String {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }

                val requestBody = buildRequestJson(userMessage, currentBpm, currentGsr)
                conn.outputStream.use { it.write(requestBody.toString().toByteArray()) }

                val responseCode = conn.responseCode
                val responseText = if (responseCode in 200..299) {
                    conn.inputStream.bufferedReader().readText()
                } else {
                    val err = conn.errorStream?.bufferedReader()?.readText() ?: "HTTP $responseCode"
                    return@withContext "API Error ($responseCode): $err"
                }

                parseAndExecuteResponse(responseText)
            } catch (e: Exception) {
                "Error: ${e.message}"
            }
        }
    }

    private fun buildRequestJson(userMessage: String, bpm: Int, gsr: Float): JSONObject {
        val systemPrompt = """
            You are NeuroGuard AI Agent. You control the app using tools.
            Current patient vitals -> BPM: $bpm, GSR: $gsr.
            - If the patient feels stressed, anxious, or BPM > 105, call openBreathingScreen.
            - If there is an emergency or severe distress, call logEmergencyRecord and/or prepareSosCall.
            - Otherwise reply briefly in Arabic.
        """.trimIndent()

        val openBreathingDecl = JSONObject().apply {
            put("name", "openBreathingScreen")
            put("description", "Opens the breathing exercise screen to calm the stressed patient.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("durationSeconds", JSONObject().apply {
                        put("type", "INTEGER")
                        put("description", "Duration of breathing session in seconds (e.g. 60 or 90)")
                    })
                })
                put("required", JSONArray().put("durationSeconds"))
            })
        }

        val logEmergencyDecl = JSONObject().apply {
            put("name", "logEmergencyRecord")
            put("description", "Logs a high stress or emergency vital reading into the database.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("bpm", JSONObject().put("type", "INTEGER"))
                    put("gsr", JSONObject().put("type", "NUMBER"))
                    put("note", JSONObject().put("type", "STRING"))
                })
                put("required", JSONArray().put("bpm").put("gsr").put("note"))
            })
        }

        val prepareSosDecl = JSONObject().apply {
            put("name", "prepareSosCall")
            put("description", "Opens the phone dialer with an emergency SOS number ready to call.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("phoneNumber", JSONObject().put("type", "STRING"))
                })
                put("required", JSONArray().put("phoneNumber"))
            })
        }

        val functionDeclarations = JSONArray()
            .put(openBreathingDecl)
            .put(logEmergencyDecl)
            .put(prepareSosDecl)

        return JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            }))
            put("tools", JSONArray().put(JSONObject().apply {
                put("functionDeclarations", functionDeclarations)
            }))
        }
    }

    private suspend fun parseAndExecuteResponse(responseText: String): String {
        val json = JSONObject(responseText)
        val parts = json.getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")

        val executedActions = mutableListOf<String>()
        val textReplies = mutableListOf<String>()

        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)

            if (part.has("functionCall")) {
                val fnCall = part.getJSONObject("functionCall")
                val fnName = fnCall.getString("name")
                val args = fnCall.optJSONObject("args") ?: JSONObject()

                // تنفيذ الدالة على الـ Main Thread عشان فتح الـ Activities يشتغل بأمان
                val result = withContext(Dispatchers.Main) {
                    when (fnName) {
                        "openBreathingScreen" -> {
                            val dur = args.optInt("durationSeconds", 60)
                            tools.openBreathingScreen(dur)
                        }
                        "logEmergencyRecord" -> {
                            val bpm = args.optInt("bpm", 120)
                            val gsr = args.optDouble("gsr", 800.0).toFloat()
                            val note = args.optString("note", "High Stress")
                            tools.logEmergencyRecord(bpm, gsr, note)
                        }
                        "prepareSosCall" -> {
                            val phone = args.optString("phoneNumber", "123")
                            tools.prepareSosCall(phone)
                        }
                        else -> "Unknown tool: $fnName"
                    }
                }
                executedActions.add("⚡ Tool Executed: $fnName -> $result")
            } else if (part.has("text")) {
                textReplies.add(part.getString("text"))
            }
        }

        return when {
            executedActions.isNotEmpty() -> executedActions.joinToString("\n")
            textReplies.isNotEmpty() -> textReplies.joinToString("\n")
            else -> "No response from agent."
        }
    }
}