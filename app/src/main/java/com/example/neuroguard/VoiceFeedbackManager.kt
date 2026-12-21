package com.example.neuroguard

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale

object VoiceFeedbackManager {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var arabicSupported = false
    private var triedGoogleFallback = false
    private var pendingText: String? = null
    private var statusCallback: ((Boolean, Boolean) -> Unit)? = null

    @Volatile
    var isVoiceEnabled: Boolean = true

    fun init(context: Context, onStatus: ((Boolean, Boolean) -> Unit)? = null) {
        statusCallback = onStatus
        if (ready && tts != null) {
            onStatus?.invoke(true, arabicSupported)
            return
        }
        val appCtx = context.applicationContext
        if (tts != null) return
        createEngine(appCtx, "com.google.android.tts")
    }

    private fun createEngine(appCtx: Context, enginePkg: String?) {
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                configureEngine(appCtx)
            } else if (!triedGoogleFallback && enginePkg != null) {
                triedGoogleFallback = true
                try {
                    tts?.shutdown()
                } catch (_: Exception) {
                }
                tts = null
                createEngine(appCtx, null)
            } else {
                ready = false
                statusCallback?.invoke(false, false)
            }
        }
        tts = if (enginePkg != null) {
            TextToSpeech(appCtx, listener, enginePkg)
        } else {
            TextToSpeech(appCtx, listener)
        }
    }

    private fun configureEngine(appCtx: Context) {
        val engine = tts ?: return
        try {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        } catch (_: Exception) {
        }

        val candidates = listOf(
            Locale.forLanguageTag("ar-EG"),
            Locale.forLanguageTag("ar-SA"),
            Locale.forLanguageTag("ar-XA"),
            Locale.forLanguageTag("ar")
        )
        var picked: Locale? = null
        for (loc in candidates) {
            val avail = try {
                engine.isLanguageAvailable(loc)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (avail >= TextToSpeech.LANG_AVAILABLE) {
                picked = loc
                break
            }
        }
        if (picked == null) {
            picked = try {
                engine.availableLanguages?.firstOrNull {
                    it.language.equals("ar", ignoreCase = true)
                }
            } catch (_: Exception) {
                null
            }
        }

        if (picked != null) {
            engine.language = picked
            arabicSupported = true
        } else if (!triedGoogleFallback) {
            triedGoogleFallback = true
            try {
                engine.shutdown()
            } catch (_: Exception) {
            }
            tts = null
            createEngine(appCtx, null)
            return
        } else {
            engine.language = Locale.US
            arabicSupported = false
        }

        engine.setSpeechRate(0.95f)
        ready = true
        statusCallback?.invoke(true, arabicSupported)
        pendingText?.let { queued ->
            pendingText = null
            speakNow(queued)
        }
    }

    fun speak(context: Context, rawText: String) {
        if (!isVoiceEnabled) return
        val cleaned = cleanText(rawText)
        if (cleaned.isEmpty()) return

        if (!ready || tts == null) {
            pendingText = cleaned
            init(context, statusCallback)
            return
        }
        speakNow(cleaned)
    }

    fun stop() {
        pendingText = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    private fun speakNow(cleaned: String) {
        val engine = tts ?: return
        val hasArabic = cleaned.any { it in '\u0600'..'\u06FF' }
        val finalSpeech = if (hasArabic && !arabicSupported) {
            buildEnglishFallback(cleaned)
        } else {
            cleaned
        }
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        try {
            engine.speak(finalSpeech, TextToSpeech.QUEUE_FLUSH, params, "neuroguard_voice_" + System.currentTimeMillis())
        } catch (_: Exception) {
        }
    }

    private fun cleanText(raw: String): String {
        val built = buildString {
            for (ch in raw) {
                if (ch.isLetterOrDigit() || ch == ' ' || ch == '.' || ch == ',' || ch == '،' || ch == '!' || ch == '?' || ch == '؟') {
                    append(ch)
                } else if (ch == '\n') {
                    append(". ")
                }
            }
        }
        return built.replace(Regex("\\s+"), " ").trim().take(420)
    }

    private fun buildEnglishFallback(arabicText: String): String {
        return when {
            arabicText.contains("طوارئ") || arabicText.contains("135") ->
                "Emergency detected. Stay calm, emergency assistance is ready and your vitals are logged."
            arabicText.contains("تنفس") || arabicText.contains("متوتر") || arabicText.contains("مخنوق") ->
                "I detected stress. Stay calm, I opened the guided breathing exercise for you. Inhale slowly and exhale."
            else ->
                "NeuroGuard AI agent has reviewed your vitals and executed your request."
        }
    }
}