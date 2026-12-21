package com.example.neuroguard

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ClinicalPdfExporter {

    data class ExportResult(
        val success: Boolean,
        val displayLocation: String,
        val uri: Uri? = null
    )

    fun exportReport(context: Context, readings: List<Reading>): ExportResult {
        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                style = Paint.Style.FILL
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                isFakeBoldText = true
            }
            val subTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = 12f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 15f
                isFakeBoldText = true
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 11.5f
            }
            val alertPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#DC2626")
                textSize = 11.5f
                isFakeBoldText = true
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 1f
            }

            canvas.drawRect(0f, 0f, 595f, 92f, headerPaint)
            canvas.drawText("NeuroGuard Clinical Stress Report", 36f, 44f, titlePaint)
            val generatedAt = SimpleDateFormat("yyyy-MM-dd  hh:mm a", Locale.US).format(Date())
            canvas.drawText("Generated: " + generatedAt + "  |  Device: ESP32-SISR-01", 36f, 70f, subTitlePaint)

            val total = readings.size
            val avgBpm = if (total > 0) readings.map { it.heartrate }.average().toInt() else 0
            val maxBpm = readings.maxOfOrNull { it.heartrate } ?: 0
            val stressCount = readings.count {
                it.stresslevel.contains("High", ignoreCase = true) ||
                    it.stresslevel.contains("Stress", ignoreCase = true) ||
                    it.stresslevel.contains("Critical", ignoreCase = true)
            }

            var y = 130f
            canvas.drawText("Executive Summary", 36f, y, sectionPaint)
            y += 24f
            canvas.drawText("Total Recorded Readings: " + total, 36f, y, bodyPaint)
            canvas.drawText("Average Heart Rate: " + avgBpm + " BPM", 300f, y, bodyPaint)
            y += 20f
            canvas.drawText("Peak Heart Rate: " + maxBpm + " BPM", 36f, y, bodyPaint)
            canvas.drawText("High-Stress Episodes: " + stressCount, 300f, y, if (stressCount > 0) alertPaint else bodyPaint)

            y += 18f
            canvas.drawLine(36f, y, 559f, y, linePaint)
            y += 28f
            canvas.drawText("Recent Telemetry & Caregiver Log", 36f, y, sectionPaint)
            y += 24f

            canvas.drawText("#", 36f, y, bodyPaint)
            canvas.drawText("BPM", 65f, y, bodyPaint)
            canvas.drawText("GSR", 120f, y, bodyPaint)
            canvas.drawText("Status", 180f, y, bodyPaint)
            canvas.drawText("Caregiver Note", 325f, y, bodyPaint)
            y += 8f
            canvas.drawLine(36f, y, 559f, y, linePaint)
            y += 20f

            val rows = readings.take(22)
            if (rows.isEmpty()) {
                canvas.drawText("No clinical records stored yet.", 36f, y, bodyPaint)
            } else {
                rows.forEachIndexed { idx, r ->
                    if (y < 790f) {
                        val isHigh = r.stresslevel.contains("High", ignoreCase = true) ||
                            r.stresslevel.contains("Stress", ignoreCase = true)
                        val noteShort = if (r.note.length > 34) r.note.take(31) + "..." else r.note
                        canvas.drawText((idx + 1).toString(), 36f, y, bodyPaint)
                        canvas.drawText(r.heartrate.toString(), 65f, y, bodyPaint)
                        canvas.drawText(r.gsr.toInt().toString(), 120f, y, bodyPaint)
                        canvas.drawText(r.stresslevel.take(20), 180f, y, if (isHigh) alertPaint else bodyPaint)
                        canvas.drawText(noteShort, 325f, y, bodyPaint)
                        y += 24f
                    }
                }
            }

            canvas.drawLine(36f, 808f, 559f, 808f, linePaint)
            canvas.drawText("NeuroGuard Mobile Healthcare System - Confidential Clinical Export", 36f, 826f, bodyPaint)
            document.finishPage(page)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "NeuroGuard_Report_" + stamp + ".pdf"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        document.writeTo(out)
                    }
                    return ExportResult(true, "Downloads/" + fileName, uri)
                }
            }

            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { out ->
                document.writeTo(out)
            }
            return ExportResult(true, outFile.absolutePath, null)
        } catch (_: Exception) {
            return ExportResult(false, "")
        } finally {
            document.close()
        }
    }
}