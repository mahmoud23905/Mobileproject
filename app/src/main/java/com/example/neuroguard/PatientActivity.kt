package com.example.neuroguard

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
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
    private lateinit var tvHeartRate: TextView
    private lateinit var tvGsrValue: TextView
    private lateinit var tvCloudStatus: TextView
    private lateinit var tvMotionLevel: TextView
    private lateinit var livePulseView: LivePulseView
    private lateinit var btnStartBreathing: Button
    private lateinit var btnSimulateReading: Button
    private lateinit var btnToggleStream: Button
    private lateinit var btnToggleMotion: Button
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patient)

        sqliteHelper = VitalDatabaseHelper(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        initViews()
        setStatusCardColor("#43A047")
        livePulseView.updateVitals(currentHeartRate, isStressed, "ESP32 LIVE PPG")
        setupClickListeners()
    }

    private fun initViews() {
        layoutStressStatus = findViewById(R.id.layoutStressStatus)
        tvStressState = findViewById(R.id.tvStressState)
        tvHardwareMeta = findViewById(R.id.tvHardwareMeta)
        tvHeartRate = findViewById(R.id.tvHeartRate)
        tvGsrValue = findViewById(R.id.tvGsrValue)
        tvCloudStatus = findViewById(R.id.tvCloudStatus)
        tvMotionLevel = findViewById(R.id.tvMotionLevel)
        livePulseView = findViewById(R.id.livePulseView)
        btnStartBreathing = findViewById(R.id.btnStartBreathing)
        btnSimulateReading = findViewById(R.id.btnSimulateReading)
        btnToggleStream = findViewById(R.id.btnToggleStream)
        btnToggleMotion = findViewById(R.id.btnToggleMotion)
        btnScenarioCalm = findViewById(R.id.btnScenarioCalm)
        btnScenarioStress = findViewById(R.id.btnScenarioStress)
        btnScenarioTamper = findViewById(R.id.btnScenarioTamper)
        btnOpenHistory = findViewById(R.id.btnOpenHistory)
        btnNearbyHospital = findViewById(R.id.btnNearbyHospital)
        btnSos = findViewById(R.id.btnSos)
    }

    private fun setupClickListeners() {

        btnStartBreathing.setOnClickListener {
            val intent = Intent(this, BreathingActivity::class.java)
            startActivity(intent)
        }

        btnSimulateReading.setOnClickListener {
            val result = sensorEngine.generateSimulatedReading()
            currentHeartRate = result.heartRate
            currentGsr = result.gsr
            currentStatus = result.status
            isStressed = result.isStressed
            currentLockStatus = "SECURED"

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

        btnScenarioCalm.setOnClickListener {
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
            try {
                val callIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:01000000000"))
                startActivity(callIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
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
            applyTelemetryPacket(packet, "Real IMU Sensor")
            if (packet.lockStatus.contains("TAMPER", ignoreCase = true)) {
                HapticAlertHelper.triggerEmergencyAlert(this)
            } else if (packet.isStressed) {
                HapticAlertHelper.triggerStressPulse(this)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    private fun emitHardwarePacket(scenario: HardwareBraceletSimulator.BraceletScenario) {
        val packet = braceletSimulator.generatePacket(scenario)
        applyTelemetryPacket(packet, "Android ESP32 Sim")
    }

    private fun applyTelemetryPacket(packet: HardwareBraceletSimulator.TelemetryPacket, source: String) {
        currentHeartRate = packet.heartRate
        currentGsr = packet.gsr
        currentStatus = packet.status
        isStressed = packet.isStressed
        currentBattery = packet.batteryPercent
        currentLockStatus = packet.lockStatus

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
                source = source
            )
            withContext(Dispatchers.Main) {
                tvCloudStatus.text = if (synced) {
                    "Synced to Cloud: " + heartRate + " BPM | Lock: " + lockStatus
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
                if (cmd != null && cmd.action == "START_BREATHING" && cmd.timestamp > lastHandledCommandTs) {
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
        livePulseView.updateVitals(heartRate, isStressed, if (isMotionSensorActive) "REAL IMU PPG" else "ESP32 LIVE PPG")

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
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        currentHeartRate = savedInstanceState.getInt("heartRate", 72)
        currentGsr = savedInstanceState.getFloat("gsrValue", 320f)
        currentStatus = savedInstanceState.getString("stressState", "Normal")
        isStressed = savedInstanceState.getBoolean("isStressed", false)
        currentBattery = savedInstanceState.getInt("battery", 96)
        currentLockStatus = savedInstanceState.getString("lockStatus", "SECURED")

        updatePatientUI(currentHeartRate, currentGsr, currentStatus, isStressed)
    }
}