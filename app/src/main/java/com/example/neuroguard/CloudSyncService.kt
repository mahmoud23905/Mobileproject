package com.example.neuroguard

import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CloudSyncService {

    private const val BASE_URL = "https://neuroguard-2bc15-default-rtdb.firebaseio.com"

    data class LiveDeviceTelemetry(
        val deviceId: String,
        val heartRate: Int,
        val gsr: Float,
        val status: String,
        val batteryPercent: Int,
        val lockStatus: String,
        val source: String,
        val timestamp: String,
        val riskScore: Int = 18,
        val riskLevel: String = "LOW",
        val riskTrend: String = "Stable",
        val lat: Double = 30.0444,
        val lng: Double = 31.2357,
        val safeZone: String = "INSIDE SAFE ZONE"
    )

    data class RemoteCommand(
        val action: String,
        val timestamp: Long,
        val source: String
    )

    fun pushReading(
        heartRate: Int,
        gsr: Float,
        cloudStatus: String,
        note: String,
        deviceId: String = "ESP32-SISR-01",
        batteryPercent: Int = 95,
        lockStatus: String = "SECURED",
        source: String = "Android ESP32 Sim",
        riskScore: Int = 20,
        riskLevel: String = "LOW",
        riskTrend: String = "Stable",
        lat: Double = 30.0444,
        lng: Double = 31.2357,
        safeZone: String = "INSIDE SAFE ZONE"
    ): Boolean {
        val timeStr = SimpleDateFormat("h:mm a", Locale.US).format(Date())
        val readingPayload = JSONObject().apply {
            put("bpm", heartRate)
            put("gsr", gsr.toInt())
            put("status", cloudStatus)
            put("timestamp", timeStr + " (" + source + ")")
            put("note", note)
            put("deviceId", deviceId)
            put("battery", batteryPercent)
            put("lockStatus", lockStatus)
            put("source", source)
            put("riskScore", riskScore)
            put("riskLevel", riskLevel)
            put("riskTrend", riskTrend)
            put("lat", lat)
            put("lng", lng)
            put("safeZone", safeZone)
        }
        val statusPayload = JSONObject().apply {
            put("deviceId", deviceId)
            put("bpm", heartRate)
            put("gsr", gsr.toInt())
            put("status", cloudStatus)
            put("battery", batteryPercent)
            put("lockStatus", lockStatus)
            put("source", source)
            put("timestamp", timeStr)
            put("riskScore", riskScore)
            put("riskLevel", riskLevel)
            put("riskTrend", riskTrend)
            put("lat", lat)
            put("lng", lng)
            put("safeZone", safeZone)
        }
        val pushed = sendJson(BASE_URL + "/readings.json", "POST", readingPayload.toString())
        val updated = sendJson(BASE_URL + "/device_status.json", "PUT", statusPayload.toString())
        return pushed || updated
    }

    fun fetchLiveTelemetry(): LiveDeviceTelemetry? {
        val raw = getJson(BASE_URL + "/device_status.json")
        if (!raw.isNullOrBlank() && raw != "null") {
            return try {
                val obj = JSONObject(raw)
                LiveDeviceTelemetry(
                    deviceId = obj.optString("deviceId", "ESP32-SISR-01"),
                    heartRate = obj.optInt("bpm", 74),
                    gsr = obj.optDouble("gsr", 310.0).toFloat(),
                    status = obj.optString("status", "Normal"),
                    batteryPercent = obj.optInt("battery", 95),
                    lockStatus = obj.optString("lockStatus", "SECURED"),
                    source = obj.optString("source", "Cloud"),
                    timestamp = obj.optString("timestamp", "Just now"),
                    riskScore = obj.optInt("riskScore", 18),
                    riskLevel = obj.optString("riskLevel", "LOW"),
                    riskTrend = obj.optString("riskTrend", "Stable"),
                    lat = obj.optDouble("lat", 30.0444),
                    lng = obj.optDouble("lng", 31.2357),
                    safeZone = obj.optString("safeZone", "INSIDE SAFE ZONE")
                )
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    fun fetchRemoteCommand(): RemoteCommand? {
        val raw = getJson(BASE_URL + "/remote_command.json")
        if (!raw.isNullOrBlank() && raw != "null") {
            return try {
                val obj = JSONObject(raw)
                val action = obj.optString("action", "")
                if (action.isBlank()) null else RemoteCommand(
                    action = action,
                    timestamp = obj.optLong("timestamp", 0L),
                    source = obj.optString("source", "Remote")
                )
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    fun clearRemoteCommand(): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(BASE_URL + "/remote_command.json").openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 4000
                readTimeout = 4000
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun sendJson(endpoint: String, method: String, body: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 4500
                readTimeout = 4500
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
                writer.flush()
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun getJson(endpoint: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}