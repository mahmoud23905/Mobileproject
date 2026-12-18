# NeuroGuard - Smart Stress & Recovery Companion

**NeuroGuard** is a dual-platform mobile healthcare ecosystem (Native **Android Kotlin** + Cross-Platform **Flutter**) featuring optical Camera PPG heart rate measurement, real IMU agitation detection, two-way Egyptian Arabic voice AI, foreground shield notifications, predictive risk scoring, biometric/PIN tamper security, GPS safe-zone alerts, and clinical PDF reporting.

## Key Features

| Module | Implementation | Highlights |
| :--- | :--- | :--- |
| **Optical Camera PPG** | CameraPpgActivity.kt (Camera2 + Flash) | Measures real heart rate via rear camera fingertip PPG red-channel peak detection and syncs live to Cloud |
| **Real IMU & Live ECG** | SensorManager + LivePulseView.kt | Real phone motion agitation & shake tamper detection paired with a live animated Canvas ECG/PPG waveform |
| **Predictive Risk & Live Chart** | PredictiveRiskEngine.kt + Flutter CustomPainter | Rolling-window 0-100% risk score with trend forecasting and real-time BPM chart rendered in Flutter |
| **Background Shield Service** | NeuroGuardMonitorService.kt + NotificationActionReceiver.kt | Android 14 Foreground Service listening to cloud commands & tamper events with actionable Start Breathing / Dismiss alerts |
| **Two-Way Voice AI Agent** | AgentActivity.kt (Speech + Gemini + TextToSpeech) | Hands-free Egyptian Arabic voice commands with spoken audio responses and autonomous app tool execution |
| **Biometric Tamper Lock & GPS** | TamperSecurityHelper.kt + LocationSafeZoneHelper.kt | Caregiver fingerprint/PIN (1234) tamper unlock from Android or Flutter, plus live SOS GPS safe-zone reporting |
| **Haptics & Clinical PDF** | HapticAlertHelper.kt + ClinicalPdfExporter.kt | Tactile inhale/exhale breathing cues, tamper audio alarms, and one-tap clinical PDF export to Downloads |

## Running Tests

```bash
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
cd neuroguard_flutter && flutter test
```