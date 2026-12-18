package com.example.neuroguard

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sqrt

class PatientActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var layoutStressStatus: LinearLayout
    private lateinit var tvStressState: TextView
    private lateinit var tvHardwareMeta: TextView
    private lateinit var tvRiskBadge: TextView
    private lateinit var tvHeartRate: TextView
    private lateinit var tvGsrValue: TextView
    private lateinit var tvCloudStatus: TextView
    private lateinit var tvMotionLevel: TextView
    private lateinit var livePulseView: LivePulseView
    private lateinit var btnUnlockTamper: Button
    private lateinit var btnStartBreathing: Button
    private lateinit var btnSimulateReading: Button
    private lateinit var btnToggleStream: Button
    private lateinit var btnToggleMotion: Button
    private lateinit var btnCameraPpg: Button
    private lateinit var btnToggleBgMonitor: Button
    private lateinit var btnScenarioCalm: Button
    private lateinit var btnScenarioStress: Button
    private lateinit var btnScenarioTamper: Button
    private lateinit var btnOpenHistory: Button
    private lateinit var btnNearbyHospital: Button
    private lateinit var btnSos: Button

    private val db: AppDatabase? by lazy {
        try {
            AppDatabase.getInstance(applicationContext)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    private lateinit var sqliteHelper: VitalDatabaseHelper
    private val sensorEngine = MockSensorEngine()
    private val braceletSimulator = HardwareBraceletSimulator()
    private val riskEngine = PredictiveRiskEngine()

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var isMotionSensorActive = false
    private var lastMotionPushMs = 0L

    private var streamJob: Job? = null
    private var waveJob: Job? = null
    private var remoteCommandJob: Job? = null
    private var lastHandledCommandTs = 0L
    private var activeScenario = HardwareBraceletSimulator.BraceletScenario.CALM

    private var currentHeartRate: Int = 72
    private var currentGsr: Float = 320f
    private var currentStatus: String = "Normal"
    private var isStressed: Boolean = false
    private var currentBattery: Int = 96
    private var currentLockStatus: String = "SECURED"
    private var currentRiskScore: Int = 18
    private var currentRiskLevel: String = "LOW"
    private var currentRiskTrend: String = "Stable"

    private val ppgLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val bpm = result.data?.getIntExtra(CameraPpgActivity.EXTRA_MEASURED_BPM, 0) ?: 0
            if (bpm > 0) {
                val stressed = bpm >= 105
                val gsrEst = if (stressed) 790f else 305f
                currentHeartRate = bpm
                currentGsr = gsrEst
                currentStatus = if (stressed) "High Stress (Stressed)" else "Normal"
                isStressed = stressed
                val risk = riskEngine.evaluate(bpm, gsrEst, 0f, currentLockStatus.contains("TAMPER"))
                applyRisk(risk)
                updatePatientUI(currentHeartRate, currentGsr, currentStatus, isStressed)
                persistAndSync(
                    heartRate = bpm,
                    gsr = gsrEst,
                    localStatus = currentStatus,
                    cloudStatus = if (stressed) "High Stress" else "Normal",
                    note = "Real Optical Camera PPG Measurement",
                    battery = currentBattery,
                    lockStatus = currentLockStatus,
                    source = "Real Camera PPG"
                )
                Toast.makeText(this, "Camera PPG Synced: " + bpm + " BPM", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        startBackgroundMonitorService()
    }

    private val locationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        triggerSosLocationSync()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patient)

        sqliteHelper = VitalDatabaseHelper(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        initViews()
        setStatusCardColor("#43A047")
        livePulseView.updateVitals(currentHeartRate, isStressed, "ESP32 LIVE PPG")
        refreshBgMonitorButton()
        setupClickListeners()
    }

    private fun initViews() {
        layoutStressStatus = findViewById(R.id.layoutStressStatus)
        tvStressState = findViewById(R.id.tvStressState)
        tvHardwareMeta = findViewById(R.id.tvHardwareMeta)
        tvRiskBadge = findViewById(R.id.tvRiskBadge)
        tvHeartRate = findViewById(R.id.tvHeartRate)
        tvGsrValue = findViewById(R.id.tvGsrValue)
        tvCloudStatus = findViewById(R.id.tvCloudStatus)
        tvMotionLevel = findViewById(R.id.tvMotionLevel)
        livePulseView = findViewById(R.id.livePulseView)
        btnUnlockTamper = findViewById(R.id.btnUnlockTamper)
        btnStartBreathing = findViewById(R.id.btnStartBreathing)
        btnSimulateReading = findViewById(R.id.btnSimulateReading)
        btnToggleStream = findViewById(R.id.btnToggleStream)
        btnToggleMotion = findViewById(R.id.btnToggleMotion)
        btnCameraPpg = findViewById(R.id.btnCameraPpg)
        btnToggleBgMonitor = findViewById(R.id.btnToggleBgMonitor)
        btnScenarioCalm = findViewById(R.id.btnScenarioCalm)
        btnScenarioStress = findViewById(R.id.btnScenarioStress)
        btnScenarioTamper = findViewById(R.id.btnScenarioTamper)
        btnOpenHistory = findViewById(R.id.btnOpenHistory)
        btnNearbyHospital = findViewById(R.id.btnNearbyHospital)
        btnSos = findViewById(R.id.btnSos)
    }

    private fun setupClickListeners() {

        btnStartBreathing.setOnClickListener {
            startActivity(Intent(this, BreathingActivity::class.java))
        }

        btnUnlockTamper.setOnClickListener {
            requestTamperUnlock()
        }

        btnSimulateReading.setOnClickListener {
            val result = sensorEngine.generateSimulatedReading()
            currentHeartRate = result.heartRate
            currentGsr = result.gsr
            currentStatus = result.status
            isStressed = result.isStressed
            currentLockStatus = "SECURED"

            val risk = riskEngine.evaluate(currentHeartRate, currentGsr, 0f, false)
            applyRisk(risk)
            updatePatientUI(currentHeartRate, currentGsr, currentStatus, isStressed)
            persistAndSync(
                heartRate = currentHeartRate,
                gsr = currentGsr,
                localStatus = currentStatus,
                cloudStatus = if (isStressed) "High Stress" else "Normal",
                note = if (isStressed) "High stress detected" else "Normal reading",
                battery = currentBattery,
                lockStatus = currentLockStatus,
                source = "Android Sim"
            )
        }

        btnToggleStream.setOnClickListener {
            if (streamJob?.isActive == true) {
                stopHardwareStream()
            } else {
                startHardwareStream()
            }
        }

        btnToggleMotion.setOnClickListener {
            if (isMotionSensorActive) {
                stopMotionSensor()
            } else {
                startMotionSensor()
            }
        }

        btnCameraPpg.setOnClickListener {
            ppgLauncher.launch(Intent(this, CameraPpgActivity::class.java))
        }

        btnToggleBgMonitor.setOnClickListener {
            if (NeuroGuardMonitorService.isRunning) {
                val stopIntent = Intent(this, NeuroGuardMonitorService::class.java).apply {
                    action = NeuroGuardMonitorService.ACTION_STOP
                }
                startService(stopIntent)
                btnToggleBgMonitor.text = "Start Bg Shield"
                Toast.makeText(this, "Background Shield Stopped", Toast.LENGTH_SHORT).show()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    startBackgroundMonitorService()
                }
            }
        }

        btnScenarioCalm.setOnClickListener {
            if (currentLockStatus.contains("TAMPER", ignoreCase = true)) {
                requestTamperUnlock()
                return@setOnClickListener
            }
            activeScenario = HardwareBraceletSimulator.BraceletScenario.CALM
            emitHardwarePacket(activeScenario)
        }

        btnScenarioStress.setOnClickListener {
            activeScenario = HardwareBraceletSimulator.BraceletScenario.STRESS_SPIKE
            emitHardwarePacket(activeScenario)
            HapticAlertHelper.triggerStressPulse(this)
        }

        btnScenarioTamper.setOnClickListener {
            activeScenario = HardwareBraceletSimulator.BraceletScenario.TAMPER_ALERT
            emitHardwarePacket(activeScenario)
            HapticAlertHelper.triggerEmergencyAlert(this)
        }

        btnOpenHistory.setOnClickListener {
            val intent = Intent(this, HistoryActivity::class.java).apply {
                putExtra("EXTRA_HEART_RATE", currentHeartRate)
                putExtra("EXTRA_GSR", currentGsr)
                putExtra("EXTRA_STATUS", currentStatus)
            }
            startActivity(intent)
        }

        btnNearbyHospital.setOnClickListener {
            try {
                val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=hospital"))
                startActivity(mapIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        btnSos.setOnClickListener {
            if (!LocationSafeZoneHelper.hasLocationPermission(this)) {
                locationPermLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            } else {
                triggerSosLocationSync()
            }
            try {
                val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:01000000000"))
                startActivity(callIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun startBackgroundMonitorService() {
        val intent = Intent(this, NeuroGuardMonitorService::class.java)
        ContextCompat.startForegroundService(this, intent)
        btnToggleBgMonitor.text = "Stop Bg Shield"
        Toast.makeText(this, "Background Shield Active (Works when minimized)", Toast.LENGTH_SHORT).show()
    }

    private fun refreshBgMonitorButton() {
        btnToggleBgMonitor.text = if (NeuroGuardMonitorService.isRunning) "Stop Bg Shield" else "Start Bg Shield"
    }

    private fun requestTamperUnlock() {
        TamperSecurityHelper.authenticateCaregiver(this) {
            currentLockStatus = "SECURED"
            activeScenario = HardwareBraceletSimulator.BraceletScenario.CALM
            emitHardwarePacket(HardwareBraceletSimulator.BraceletScenario.CALM)
            Toast.makeText(this, "Tamper Lock Cleared by Caregiver", Toast.LENGTH_LONG).show()
        }
    }

    private fun triggerSosLocationSync() {
        currentHeartRate = currentHeartRate.coerceAtLeast(132)
        currentGsr = currentGsr.coerceAtLeast(880f)
        currentStatus = "High Stress (Stressed)"
        isStressed = true
        val risk = riskEngine.evaluate(currentHeartRate, currentGsr, 8f, true)
        applyRisk(risk)
        updatePatientUI(currentHeartRate, currentGsr, currentStatus, true)
        persistAndSync(
            heartRate = currentHeartRate,
            gsr = currentGsr,
            localStatus = currentStatus,
            cloudStatus = "High Stress",
            note = "SOS Emergency Triggered with GPS Location",
            battery = currentBattery,
            lockStatus = currentLockStatus,
            source = "SOS Live GPS"
        )
    }

    private fun applyRisk(risk: PredictiveRiskEngine.RiskAssessment) {
        currentRiskScore = risk.score
        currentRiskLevel = risk.level
        currentRiskTrend = risk.trend
    }

    private fun startWaveAnimation() {
        if (waveJob?.isActive == true) return
        waveJob = lifecycleScope.launch(Dispatchers.Default) {
            while (isActive) {
                livePulseView.advanceFrame()
                delay(75)
            }
        }
    }

    private fun stopWaveAnimationIfIdle() {
        if (streamJob?.isActive != true && !isMotionSensorActive) {
            waveJob?.cancel()
            waveJob = null
        }
    }

    private fun startHardwareStream() {
        btnToggleStream.text = "Stop Stream"
        tvCloudStatus.text = "ESP32 Telemetry Stream Active (2.5s interval)..."
        startWaveAnimation()
        streamJob = lifecycleScope.launch {
            while (isActive) {
                emitHardwarePacket(activeScenario)
                delay(2500)
            }
        }
    }

    private fun stopHardwareStream() {
        streamJob?.cancel()
        streamJob = null
        btnToggleStream.text = "ESP32 Stream"
        tvCloudStatus.text = "ESP32 Telemetry Stream Paused"
        stopWaveAnimationIfIdle()
    }

    private fun startMotionSensor() {
        val accel = accelerometer
        if (accel == null) {
            Toast.makeText(this, "Accelerometer not available on this device", Toast.LENGTH_SHORT).show()
            return
        }
        isMotionSensorActive = true
        btnToggleMotion.text = "Stop IMU"
        tvMotionLevel.text = "Real IMU Active: Shake phone to trigger Stress / Tamper"
        sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
        startWaveAnimation()
    }

    private fun stopMotionSensor() {
        isMotionSensorActive = false
        btnToggleMotion.text = "Real IMU Sensor"
        tvMotionLevel.text = "Phone IMU Accelerometer: Standby"
        sensorManager?.unregisterListener(this)
        stopWaveAnimationIfIdle()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isMotionSensorActive || event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]
        val magnitude = sqrt(ax * ax + ay * ay + az * az)
        val excess = abs(magnitude - SensorManager.GRAVITY_EARTH)

        val motionLabel = when {
            excess >= 7.5f -> "VIOLENT SHAKE (TAMPER)"
            excess >= 2.6f -> "AGITATION DETECTED"
            else -> "CALM"
        }
        tvMotionLevel.text = "Real IMU: " + String.format("%.1f", excess) + " m/s2 (" + motionLabel + ")"

        val now = System.currentTimeMillis()
        if (now - lastMotionPushMs >= 1600L) {
            lastMotionPushMs = now
            val packet = braceletSimulator.generateFromMotionSensor(excess)
            val effectivePacket = if (currentLockStatus.contains("TAMPER", ignoreCase = true) && !packet.lockStatus.contains("TAMPER", ignoreCase = true)) {
                packet.copy(lockStatus = "TAMPER DETECTED")
            } else {
                packet
            }
            applyTelemetryPacket(effectivePacket, "Real IMU Sensor", excess)
            if (effectivePacket.lockStatus.contains("TAMPER", ignoreCase = true)) {
                HapticAlertHelper.triggerEmergencyAlert(this)
            } else if (effectivePacket.isStressed) {
                HapticAlertHelper.triggerStressPulse(this)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    private fun emitHardwarePacket(scenario: HardwareBraceletSimulator.BraceletScenario) {
        val packet = braceletSimulator.generatePacket(scenario)
        applyTelemetryPacket(packet, "Android ESP32 Sim", 0f)
    }

    private fun applyTelemetryPacket(
        packet: HardwareBraceletSimulator.TelemetryPacket,
        source: String,
        motionExcess: Float
    ) {
        currentHeartRate = packet.heartRate
        currentGsr = packet.gsr
        currentStatus = packet.status
        isStressed = packet.isStressed
        currentBattery = packet.batteryPercent
        currentLockStatus = packet.lockStatus

        val risk = riskEngine.evaluate(
            bpm = packet.heartRate,
            gsr = packet.gsr,
            motionExcess = motionExcess,
            isTamper = packet.lockStatus.contains("TAMPER", ignoreCase = true)
        )
        applyRisk(risk)

        updatePatientUI(currentHeartRate, currentGsr, currentStatus, isStressed)
        persistAndSync(
            heartRate = packet.heartRate,
            gsr = packet.gsr,
            localStatus = packet.status,
            cloudStatus = packet.cloudStatus,
            note = packet.note,
            battery = packet.batteryPercent,
            lockStatus = packet.lockStatus,
            source = source
        )
    }

    private fun persistAndSync(
        heartRate: Int,
        gsr: Float,
        localStatus: String,
        cloudStatus: String,
        note: String,
        battery: Int,
        lockStatus: String,
        source: String
    ) {
        val locSnap = LocationSafeZoneHelper.captureSnapshot(this)
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                sqliteHelper.insertReading(heartRate, gsr, localStatus)
            } catch (e: Exception) {
                e.printStackTrace()
            }

            try {
                val reading = Reading(
                    heartrate = heartRate,
                    gsr = gsr,
                    stresslevel = localStatus,
                    note = note
                )
                db?.readingDao()?.insert(reading)
            } catch (e: Exception) {
                e.printStackTrace()
            }

            val synced = CloudSyncService.pushReading(
                heartRate = heartRate,
                gsr = gsr,
                cloudStatus = cloudStatus,
                note = note,
                batteryPercent = battery,
                lockStatus = lockStatus,
                source = source,
                riskScore = currentRiskScore,
                riskLevel = currentRiskLevel,
                riskTrend = currentRiskTrend,
                lat = locSnap.lat,
                lng = locSnap.lng,
                safeZone = locSnap.safeZoneStatus
            )
            withContext(Dispatchers.Main) {
                tvCloudStatus.text = if (synced) {
                    "Cloud Sync: " + heartRate + " BPM | Risk: " + currentRiskScore + "% | " + locSnap.safeZoneStatus
                } else {
                    "Saved Locally (Offline Mode)"
                }
            }
        }
    }

    private fun startRemoteCommandListener() {
        remoteCommandJob?.cancel()
        remoteCommandJob = lifecycleScope.launch(Dispatchers.IO) {
            delay(2000)
            while (isActive) {
                val cmd = CloudSyncService.fetchRemoteCommand()
                if (cmd != null && cmd.timestamp > lastHandledCommandTs) {
                    if (cmd.action == "START_BREATHING") {
                        lastHandledCommandTs = cmd.timestamp
                        CloudSyncService.clearRemoteCommand()
                        withContext(Dispatchers.Main) {
                            HapticAlertHelper.triggerEmergencyAlert(this@PatientActivity)
                            Toast.makeText(
                                this@PatientActivity,
                                "Remote Calm Triggered by " + cmd.source,
                                Toast.LENGTH_LONG
                            ).show()
                            startActivity(Intent(this@PatientActivity, BreathingActivity::class.java))
                        }
                    } else if (cmd.action == "UNLOCK_TAMPER") {
                        lastHandledCommandTs = cmd.timestamp
                        CloudSyncService.clearRemoteCommand()
                        withContext(Dispatchers.Main) {
                            currentLockStatus = "SECURED"
                            activeScenario = HardwareBraceletSimulator.BraceletScenario.CALM
                            emitHardwarePacket(HardwareBraceletSimulator.BraceletScenario.CALM)
                            Toast.makeText(
                                this@PatientActivity,
                                "Tamper Unlocked Remotely by " + cmd.source,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
                delay(2500)
            }
        }
    }

    private fun updatePatientUI(heartRate: Int, gsr: Float, statusText: String, isStressed: Boolean) {
        tvHeartRate.text = heartRate.toString()
        tvGsrValue.text = gsr.toInt().toString()
        tvStressState.text = statusText
        tvHardwareMeta.text = "ESP32-SISR-01 | Bat: " + currentBattery + "% | Lock: " + currentLockStatus
        tvRiskBadge.text = "Predictive Risk: " + currentRiskScore + "% (" + currentRiskLevel + " - " + currentRiskTrend + ")"
        livePulseView.updateVitals(heartRate, isStressed, if (isMotionSensorActive) "REAL IMU PPG" else "ESP32 LIVE PPG")

        btnUnlockTamper.visibility = if (currentLockStatus.contains("TAMPER", ignoreCase = true)) {
            View.VISIBLE
        } else {
            View.GONE
        }

        if (isStressed) {
            setStatusCardColor("#E53935")
            btnStartBreathing.visibility = View.VISIBLE
        } else {
            setStatusCardColor("#43A047")
            btnStartBreathing.visibility = View.GONE
        }
    }

    private fun setStatusCardColor(hexColor: String) {
        val background = layoutStressStatus.background.mutate() as GradientDrawable
        background.setColor(Color.parseColor(hexColor))
    }

    override fun onResume() {
        super.onResume()
        refreshBgMonitorButton()
        startRemoteCommandListener()
    }

    override fun onPause() {
        super.onPause()
        stopHardwareStream()
        stopMotionSensor()
        remoteCommandJob?.cancel()
        remoteCommandJob = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("heartRate", currentHeartRate)
        outState.putFloat("gsrValue", currentGsr)
        outState.putString("stressState", currentStatus)
        outState.putBoolean("isStressed", isStressed)
        outState.putInt("battery", currentBattery)
        outState.putString("lockStatus", currentLockStatus)
        outState.putInt("riskScore", currentRiskScore)
        outState.putString("riskLevel", currentRiskLevel)
        outState.putString("riskTrend", currentRiskTrend)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        currentHeartRate = savedInstanceState.getInt("heartRate", 72)
        currentGsr = savedInstanceState.getFloat("gsrValue", 320f)
        currentStatus = savedInstanceState.getString("stressState", "Normal")
        isStressed = savedInstanceState.getBoolean("isStressed", false)
        currentBattery = savedInstanceState.getInt("battery", 96)
        currentLockStatus = savedInstanceState.getString("lockStatus", "SECURED")
        currentRiskScore = savedInstanceState.getInt("riskScore", 18)
        currentRiskLevel = savedInstanceState.getString("riskLevel", "LOW")
        currentRiskTrend = savedInstanceState.getString("riskTrend", "Stable")

        updatePatientUI(currentHeartRate, currentGsr, currentStatus, isStressed)
    }
}