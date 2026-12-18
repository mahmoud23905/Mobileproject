# NeuroGuard - Smart Stress & Recovery Companion

**NeuroGuard** is a dual-platform mobile healthcare ecosystem (Native **Android Kotlin** + Cross-Platform **Flutter**) built for real-time stress monitoring, real IMU hardware sensing, autonomous voice-controlled AI intervention, remote caregiver control, and clinical PDF reporting.

## Key Features

| Module | Implementation | Highlights |
| :--- | :--- | :--- |
| **Real Hardware IMU & Live ECG** | SensorManager (Accelerometer) + LivePulseView.kt | Real phone motion agitation & shake tamper detection paired with a live animated Canvas ECG/PPG waveform |
| **Virtual ESP32 Bracelet Simulator** | HardwareBraceletSimulator.kt | Physiological drift streaming (BPM, GSR, Battery, Anti-Tamper Lock) with Calm, Stress, and Tamper presets |
| **Bidirectional Sync & Remote Control** | CloudSyncService.kt + Firebase RTDB | Live two-way sync plus a Remote Emergency Calm button in Flutter that triggers vibration and opens breathing therapy on Android |
| **Voice-Enabled AI Agent** | AgentActivity.kt (Gemini Function Calling + ar-EG Voice) | Hands-free Egyptian Arabic voice & text commands that autonomously read vitals, log notes, launch breathing therapy, or call SOS |
| **Haptics, Audio & Clinical PDF** | HapticAlertHelper.kt + ClinicalPdfExporter.kt | Tactile inhale/exhale breathing cues, tamper audio alarms, and one-tap clinical PDF report export to Downloads |
| **Automated Test Suite** | JUnit, Mockito, Espresso, SQLite, Flutter Test | Full unit, repository mock, UI simulation, database, and Flutter widget test coverage |

## Running Tests

```bash
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
cd neuroguard_flutter && flutter test
```