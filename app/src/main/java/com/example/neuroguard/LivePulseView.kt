package com.example.neuroguard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

class LivePulseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        strokeWidth = 1.5f
    }

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22C55E")
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val bgPaint = Paint().apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = 26f
    }

    private val wavePath = Path()
    private var phase = 0f
    private var bpm = 72
    private var stressed = false
    private var labelText = "LIVE ECG/PPG MONITOR"

    fun updateVitals(heartRate: Int, isStressed: Boolean, sourceTag: String = "LIVE ECG/PPG") {
        bpm = heartRate.coerceIn(50, 180)
        stressed = isStressed
        labelText = sourceTag + " - " + bpm + " BPM"
        wavePaint.color = if (stressed) Color.parseColor("#EF4444") else Color.parseColor("#22C55E")
        advanceFrame()
    }

    fun advanceFrame() {
        val speed = (bpm / 72f) * 0.35f
        phase += speed
        if (phase > 1000f) phase = 0f
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRoundRect(0f, 0f, w, h, 24f, 24f, bgPaint)

        val stepX = w / 10f
        var gx = stepX
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
            gx += stepX
        }
        val midY = h * 0.58f
        canvas.drawLine(0f, midY, w, midY, gridPaint)

        wavePath.reset()
        val cycles = if (stressed) 4.2f else 2.6f
        val amp = h * (if (stressed) 0.34f else 0.25f)
        val samples = 140
        for (i in 0..samples) {
            val t = i.toFloat() / samples.toFloat()
            val x = t * w
            val cyclePos = ((t * cycles) + phase) % 1f
            val yOffset = ecgSample(cyclePos) * amp
            val y = (midY - yOffset).coerceIn(14f, h - 14f)
            if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }

        canvas.drawPath(wavePath, wavePaint)
        canvas.drawText(labelText, 24f, 34f, labelPaint)
    }

    private fun ecgSample(p: Float): Float {
        return when {
            p in 0.12f..0.20f -> 0.18f * sin(((p - 0.12f) / 0.08f) * Math.PI).toFloat()
            p in 0.28f..0.32f -> -0.22f * ((p - 0.28f) / 0.04f)
            p in 0.32f..0.36f -> -0.22f + 1.22f * ((p - 0.32f) / 0.04f)
            p in 0.36f..0.41f -> 1.0f - 1.38f * ((p - 0.36f) / 0.05f)
            p in 0.41f..0.45f -> -0.38f + 0.38f * ((p - 0.41f) / 0.04f)
            p in 0.56f..0.72f -> 0.30f * sin(((p - 0.56f) / 0.16f) * Math.PI).toFloat()
            else -> 0.02f * sin(p * 20.0).toFloat()
        }
    }
}