package com.example.neuroguard

import kotlin.math.roundToInt

class PredictiveRiskEngine {

    data class RiskAssessment(
        val score: Int,
        val level: String,
        val trend: String
    )

    private val bpmWindow = ArrayDeque<Int>()
    private val gsrWindow = ArrayDeque<Float>()

    fun evaluate(
        bpm: Int,
        gsr: Float,
        motionExcess: Float = 0f,
        isTamper: Boolean = false
    ): RiskAssessment {
        if (bpmWindow.size >= 6) bpmWindow.removeFirst()
        if (gsrWindow.size >= 6) gsrWindow.removeFirst()
        bpmWindow.addLast(bpm)
        gsrWindow.addLast(gsr)

        val bpmPart = ((bpm - 65).coerceIn(0, 75) / 75.0) * 50.0
        val gsrPart = ((gsr - 250f).coerceIn(0f, 700f) / 700.0) * 30.0
        val motionPart = (motionExcess.coerceIn(0f, 10f) / 10.0) * 15.0

        var slopeBonus = 0.0
        var trend = "Stable"
        if (bpmWindow.size >= 3) {
            val deltaBpm = bpmWindow.last() - bpmWindow.first()
            val deltaGsr = gsrWindow.last() - gsrWindow.first()
            if (deltaBpm >= 10 || deltaGsr >= 120f) {
                slopeBonus = 12.0
                trend = "Rising Fast"
            } else if (deltaBpm <= -10 || deltaGsr <= -120f) {
                slopeBonus = -6.0
                trend = "Cooling Down"
            }
        }

        val rawScore = if (isTamper) {
            98
        } else {
            (bpmPart + gsrPart + motionPart + slopeBonus).roundToInt().coerceIn(5, 99)
        }

        val level = when {
            isTamper || rawScore >= 80 -> "CRITICAL"
            rawScore >= 58 -> "RISING RISK"
            rawScore >= 35 -> "MODERATE"
            else -> "LOW"
        }

        return RiskAssessment(score = rawScore, level = level, trend = trend)
    }
}