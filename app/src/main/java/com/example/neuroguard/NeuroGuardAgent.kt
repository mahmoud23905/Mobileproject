package com.example.neuroguard

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class NeuroGuardAgent(
    private val apiKey: String,
    private val tools: AgentTools
) {
    private val fallbackModels = listOf(
        "gemini-3.5-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-3.5-flash",
        "gemini-2.0-flash"
    )

    suspend fun processUserMessage(
        userMessage: String,
        currentBpm: Int,
        currentGsr: Float
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return@withContext "خطأ: GEMINI_API_KEY غير موجود في local.properties"

        val systemPrompt = """
            أنت رفيق ذكي وداعم للمستخدم داخل تطبيق NeuroGuard للمساعدة في متابعة التوتر والصحة النفسية.
            تحدث باللهجة المصرية الدافئة والطبيعية كصديق مقرب يفهم مشاعر المستخدم، يهدّيه، ويحفزه بأسلوب إنساني بسيط.
            القراءات الحالية المسجلة: النبض = $currentBpm نبضة/دقيقة، مؤشر التوتر GSR = $currentGsr.

            قواعد التعامل مع أي رسالة حرة من المستخدم:
            1. تفاعل مع كلام المستخدم أياً كان موضوعه (فضفضة، ضيق، قلق، سؤال عن قراءاته، أو دردشة عادية) ورد عليه رد طبيعي ومفيد.
            2. استدعِ أداة reviewUserVitals لمراجعة سجل قراءات المستخدم السابقة وربطها بكلامه وطمأنته بتقدمه.
            3. استدعِ أداة openBreathingScreen فقط إذا عبّر المستخدم عن توتر شديد أو نوبة قلق أو طلب تمرين تنفس؛ أما إذا كان مجرد ضيق عابر أو دردشة فاكتفِ بالدعم النفسي والكلام المحفز.
            4. استدعِ logEmergencyRecord و prepareSosCall فقط في حالات الخطر الطبي الحقيقي أو ارتفاع النبض الحاد (فوق 130).
            5. اجعل ردك النهائي بالعامية المصرية الطبيعية، دافئ ومباشر بدون أي رموز برمجية.
        """.trimIndent()

        val contents = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            })
        }

        repeat(3) {
            val payload = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                put("contents", contents)
                put("tools", JSONArray().put(JSONObject().put("functionDeclarations", buildToolDeclarations())))
            }

            val (code, responseText) = callWithFallback(cleanKey, payload.toString())
            if (code !in 200..299) {
                return@withContext "السيرفر مشغول لحظياً، جرب تبعت رسالتك تاني بعد ثواني قليلة. (Code: $code)"
            }

            val candidateContent = JSONObject(responseText)
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")

            contents.put(candidateContent)
            val parts = candidateContent.getJSONArray("parts")

            val functionResponses = JSONArray()
            val textReplies = mutableListOf<String>()

            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (part.has("functionCall")) {
                    val fn = part.getJSONObject("functionCall")
                    val name = fn.getString("name")
                    val args = fn.optJSONObject("args") ?: JSONObject()

                    val toolResult = withContext(Dispatchers.Main) {
                        when (name) {
                            "reviewUserVitals" -> tools.reviewUserVitals(args.optInt("limit", 5))
                            "openBreathingScreen" -> tools.openBreathingScreen(args.optInt("durationSeconds", 60))
                            "logEmergencyRecord" -> tools.logEmergencyRecord(
                                args.optInt("bpm", currentBpm),
                                args.optDouble("gsr", currentGsr.toDouble()).toFloat(),
                                args.optString("note", userMessage)
                            )
                            "prepareSosCall" -> tools.prepareSosCall(args.optString("phoneNumber", "123"))
                            else -> "Unknown tool"
                        }
                    }

                    functionResponses.put(JSONObject().apply {
                        put("functionResponse", JSONObject().apply {
                            put("name", name)
                            put("response", JSONObject().put("result", toolResult))
                        })
                    })
                } else if (part.has("text")) {
                    textReplies.add(part.getString("text"))
                }
            }

            if (functionResponses.length() > 0) {
                contents.put(JSONObject().apply {
                    put("role", "user")
                    put("parts", functionResponses)
                })
            } else if (textReplies.isNotEmpty()) {
                return@withContext textReplies.joinToString("\n").trim()
            }
        }

        return@withContext "أنا سامعك ومعاك، خد وقتك وفضفض براحتك، إحنا خطوة بخطوة سوا."
    }

    private suspend fun callWithFallback(apiKey: String, body: String): Pair<Int, String> {
        var lastCode = 503
        var lastResponse = ""
        for (model in fallbackModels) {
            repeat(2) { attempt ->
                val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
                val (code, text) = postJson(endpoint, body)
                if (code in 200..299) return code to text
                lastCode = code
                lastResponse = text
                if (code == 503 || code == 429) {
                    delay(800L * (attempt + 1))
                } else {
                    return@repeat
                }
            }
        }
        return lastCode to lastResponse
    }

    private fun postJson(endpoint: String, body: String): Pair<Int, String> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        return code to text
    }

    private fun buildToolDeclarations(): JSONArray = JSONArray().apply {
        put(JSONObject().apply {
            put("name", "reviewUserVitals")
            put("description", "يراجع سجل قراءات النبض ومستوى التوتر السابقة للمستخدم من قاعدة البيانات")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("limit", JSONObject().put("type", "INTEGER").put("description", "عدد القراءات المطلوبة"))
                })
            })
        })
        put(JSONObject().apply {
            put("name", "openBreathingScreen")
            put("description", "يفتح شاشة تمارين التنفس الموجهة لتهدئة المستخدم في حالات التوتر الشديد")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("durationSeconds", JSONObject().put("type", "INTEGER").put("description", "مدة التمرين بالثواني"))
                })
            })
        })
        put(JSONObject().apply {
            put("name", "logEmergencyRecord")
            put("description", "يسجل حالة طوارئ حرجة في قاعدة البيانات")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("bpm", JSONObject().put("type", "INTEGER").put("description", "معدل النبض"))
                    put("gsr", JSONObject().put("type", "NUMBER").put("description", "قراءة التوتر GSR"))
                    put("note", JSONObject().put("type", "STRING").put("description", "وصف الحالة"))
                })
                put("required", JSONArray().put("bpm").put("note"))
            })
        })
        put(JSONObject().apply {
            put("name", "prepareSosCall")
            put("description", "يجهز شاشة الاتصال برقم الطوارئ")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("phoneNumber", JSONObject().put("type", "STRING").put("description", "رقم الطوارئ"))
                })
            })
        })
    }
}
