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
    private val conversationHistory = mutableListOf<Pair<String, String>>()

    suspend fun warmUp(): String? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim().trim('"').trim('\'')
        if (cleanKey.isBlank()) return@withContext null
        cachedModel?.let { return@withContext it }
        val discovered = discoverAvailableModels(cleanKey)
        val fastest = discovered.firstOrNull()
        if (fastest != null) {
            cachedModel = fastest
            cachedDiscoveredList = discovered
        }
        cachedModel
    }

    suspend fun processUserMessage(
        userMessage: String,
        currentBpm: Int,
        currentGsr: Float,
        vitalsSource: String = "آخر قراءة مسجلة"
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim().trim('"').trim('\'')
        if (cleanKey.isBlank()) return@withContext "خطأ: GEMINI_API_KEY غير موجود في local.properties"

        val systemPrompt = """
            أنت مساعد ذكي وواقعي داخل تطبيق NeuroGuard للمتابعة الصحية والطوارئ والتوتر.
            آخر قراءة مسجلة حالياً: النبض = $currentBpm BPM، مؤشر التوتر GSR = $currentGsr (المصدر: $vitalsSource).
            القواعد:
            1. رد بشكل مباشر ومنطقي ومخصص للموقف الفعلي اللي بيحكيه المستخدم بدون جمل معلبة زي "ألف سلامة عليك" أو "أنا حاسس بيك".
            2. لو المستخدم بيسأل عن نبضه دلوقتي (مثل: نبضي كام؟ حالتي إيه؟): بلّغه بالرقم الفعلي الحالي ($currentBpm BPM) ومصدره بوضوح. ممنوع تماماً تستدعي prepareSosCall أو logEmergencyRecord لمجرد إنه بيسأل عن نبضه حتى لو القراءة عالية؛ في الحالة دي حذّره بس واسأله هل حاسس بأعراض أو عاوز يقيس نبضه الحقيقي بالكاميرا دلوقتي.
            3. لو المستخدم طلب يقيس نبضه الحقيقي دلوقتي (مثل: قيس نبضي، عاوز أقيس النبض): استدعِ openCameraPpg وقوله يحط صباعه على الكاميرا والفلاش 10 ثواني.
            4. استدعِ logEmergencyRecord و prepareSosCall (123) فقط لو المستخدم بيبلّغ صراحة عن طوارئ أو خطر جسدي (بموت، نقالة، حادثة، نزيف، مش قادر أتحرك، ألم شديد في الصدر، أو طلب اتصال بالطوارئ)، وماتفتحش شاشة التنفس في الحالة دي.
            5. لو توتر نفسي شديد أو نوبة هلع أو طلب تمرين تنفس: استدعِ openBreathingScreen ورد رد مخصص للسبب.
            6. لو بيسأل عن سجل قراءاته السابقة: استدعِ reviewUserVitals وحللها باختصار.
            7. ردك النهائي بالعامية المصرية الطبيعية في جملتين أو 3 جمل واضحة بدون رموز أو ماركداون عشان يتنطق بالصوت.
        """.trimIndent()

        val contents = JSONArray()
        for ((role, text) in conversationHistory.takeLast(4)) {
            contents.put(JSONObject().apply {
                put("role", role)
                put("parts", JSONArray().put(JSONObject().put("text", text)))
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
        })

        val generationConfig = JSONObject().apply {
            put("temperature", 0.85)
            put("topP", 0.92)
            put("maxOutputTokens", 170)
        }

        var finalReply: String? = null

        for (step in 0 until 4) {
            val allowTools = step < 2
            val payload = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                put("contents", contents)
                put("generationConfig", generationConfig)
                if (allowTools) {
                    put("tools", JSONArray().put(JSONObject().put("functionDeclarations", buildToolDeclarations())))
                }
            }

            val (code, responseText) = callFastestModel(cleanKey, payload.toString())
            if (code !in 200..299) {
                return@withContext "تعذر الاتصال بـ Gemini حالياً (كود $code). تأكد من الإنترنت وجرب تاني."
            }

            val root = try {
                JSONObject(responseText)
            } catch (_: Exception) {
                return@withContext "رد غير متوقع من السيرفر، جرب تبعت رسالتك تاني."
            }

            val candidates = root.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                return@withContext "مقدرتش أجهز رد على الرسالة دي، جرب توضح أكتر حصل إيه."
            }

            val candidateContent = candidates.getJSONObject(0).optJSONObject("content")
                ?: return@withContext "الرد وصل فاضي من السيرفر، جرب تبعت تاني."

            contents.put(candidateContent)
            val parts = candidateContent.optJSONArray("parts") ?: JSONArray()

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
                            "openCameraPpg" -> tools.openCameraPpg()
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
                    val t = part.getString("text").trim()
                    if (t.isNotEmpty()) textReplies.add(t)
                }
            }

            if (functionResponses.length() > 0 && allowTools) {
                contents.put(JSONObject().apply {
                    put("role", "user")
                    put("parts", functionResponses)
                })
            } else if (textReplies.isNotEmpty()) {
                finalReply = textReplies.joinToString(" ").trim()
                break
            }
        }

        val reply = finalReply ?: "حصل تأخير بسيط في توليد الرد، ابعتلي حالتك تاني وهرد عليك فوراً."
        conversationHistory.add("user" to userMessage)
        conversationHistory.add("model" to reply)
        while (conversationHistory.size > 6) {
            conversationHistory.removeAt(0)
        }
        return@withContext reply
    }

    private suspend fun callFastestModel(apiKey: String, body: String): Pair<Int, String> {
        val current = cachedModel
        if (current != null) {
            val (code, text) = callSingleModel(apiKey, current, body)
            if (code in 200..299) return code to text
            if (code == 404 || code == 400) {
                cachedModel = null
            } else {
                return code to text
            }
        }

        val candidates = if (cachedDiscoveredList.isNotEmpty()) {
            cachedDiscoveredList
        } else {
            val discovered = discoverAvailableModels(apiKey)
            if (discovered.isNotEmpty()) {
                cachedDiscoveredList = discovered
                discovered
            } else {
                defaultFallbackModels
            }
        }

        var lastCode = 503
        var lastResponse = ""
        for (model in candidates.take(4)) {
            val (code, text) = callSingleModel(apiKey, model, body)
            if (code in 200..299) {
                cachedModel = model
                return code to text
            }
            lastCode = code
            lastResponse = text
        }
        return lastCode to lastResponse
    }

    private suspend fun callSingleModel(apiKey: String, model: String, body: String): Pair<Int, String> {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val (code, text) = postJson(endpoint, body)
        if (code in 200..299) return code to text
        if (code == 503 || code == 429) {
            delay(350L)
            return postJson(endpoint, body)
        }
        return code to text
    }

    private fun discoverAvailableModels(apiKey: String): List<String> {
        val (code, text) = getJson("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey")
        if (code !in 200..299 || text.isBlank()) return emptyList()
        return try {
            val models = JSONObject(text).optJSONArray("models") ?: return emptyList()
            val found = mutableListOf<String>()
            for (i in 0 until models.length()) {
                val obj = models.getJSONObject(i)
                val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                var supportsGenerate = false
                for (j in 0 until methods.length()) {
                    if (methods.optString(j) == "generateContent") {
                        supportsGenerate = true
                        break
                    }
                }
                if (supportsGenerate) {
                    val shortName = obj.optString("name", "").removePrefix("models/")
                    val lower = shortName.lowercase()
                    val excluded = lower.contains("tts") ||
                        lower.contains("image") ||
                        lower.contains("audio") ||
                        lower.contains("embedding") ||
                        lower.contains("thinking") ||
                        lower.contains("vision") ||
                        lower.contains("robotics")
                    if (lower.contains("gemini") && !excluded) {
                        found.add(shortName)
                    }
                }
            }
            found.sortedByDescending { name ->
                val lower = name.lowercase()
                when {
                    lower.contains("flash-lite") && !lower.contains("preview") -> 6
                    lower.contains("flash-lite") -> 5
                    lower.contains("flash") && !lower.contains("preview") -> 4
                    lower.contains("flash") -> 3
                    else -> 1
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun getJson(endpoint: String): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            code to text
        } catch (_: Exception) {
            0 to ""
        } finally {
            conn?.disconnect()
        }
    }

    private fun postJson(endpoint: String, body: String): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 8000
                readTimeout = 12000
                doOutput = true
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            code to text
        } catch (_: Exception) {
            0 to ""
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildToolDeclarations(): JSONArray = JSONArray().apply {
        put(JSONObject().apply {
            put("name", "reviewUserVitals")
            put("description", "يراجع سجل قراءات النبض ومستوى التوتر السابقة للمستخدم")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("limit", JSONObject().put("type", "INTEGER").put("description", "عدد القراءات المطلوبة"))
                })
            })
        })
        put(JSONObject().apply {
            put("name", "openBreathingScreen")
            put("description", "يفتح شاشة تمارين التنفس فقط في التوتر النفسي الشديد أو نوبة الهلع وليس الإصابات الجسدية")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("durationSeconds", JSONObject().put("type", "INTEGER").put("description", "مدة التمرين بالثواني"))
                })
            })
        })
        put(JSONObject().apply {
            put("name", "openCameraPpg")
            put("description", "يفتح شاشة قياس النبض الحقيقي بالكاميرا والفلاش عندما يطلب المستخدم قياس نبضه الآن")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject())
            })
        })
        put(JSONObject().apply {
            put("name", "logEmergencyRecord")
            put("description", "يسجل حالة طوارئ حرجة أو إصابة خطيرة في قاعدة البيانات فقط عند الإبلاغ الصريح عن طوارئ")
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
            put("description", "يجهز الاتصال برقم الطوارئ 123 فقط عند وجود طوارئ حقيقية أو إصابة خطيرة أو طلب صريح")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("phoneNumber", JSONObject().put("type", "STRING").put("description", "رقم الطوارئ"))
                })
            })
        })
    }

    companion object {
        @Volatile
        private var cachedModel: String? = null
        @Volatile
        private var cachedDiscoveredList: List<String> = emptyList()
        private val defaultFallbackModels = listOf(
            "gemini-2.5-flash-lite",
            "gemini-2.5-flash",
            "gemini-2.0-flash-lite",
            "gemini-2.0-flash"
        )
    }
}