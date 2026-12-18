# NeuroGuard - Smart Stress & Recovery Companion

**NeuroGuard** is a dual-platform mobile healthcare ecosystem (Native **Android Kotlin** + Cross-Platform **Flutter**) built for real-time stress monitoring, autonomous AI intervention, caregiver alerting, and virtual IoT bracelet telemetry.

## Key Features

| Module | Implementation | Highlights |
| :--- | :--- | :--- |
| **Native Android App** | Kotlin, XML, Room, SQLite, Coroutines | 6 interactive screens (Home, Patient Monitor, Breathing Therapy, History, Caregiver Dashboard, Autonomous AI Agent) |
| **Virtual ESP32 Bracelet Simulator** | HardwareBraceletSimulator.kt | Streams simulated ESP32-S3 + MAX30102 (BPM) + GSR telemetry every 2.5s with battery and anti-tamper lock states (Calm, Stress, Tamper) |
| **Bidirectional Cloud Sync** | Firebase Realtime Database (CloudSyncService.kt & firebase_database) | Instant cross-platform sync between Android Patient/Caregiver screens and the Flutter companion app |
| **Autonomous AI Agent** | Gemini Function Calling (AgentActivity.kt) | Arabic & English commands that autonomously read vitals, log notes, launch breathing therapy, or trigger SOS |
| **Flutter Companion App** | neuroguard_flutter (Dart / Material 3) | Live vitals card, hardware badge, manual BPM validator, guided breathing, dynamic cloud ListView with filtering & toasts |
| **Automated Test Suite** | JUnit, Mockito, Espresso, SQLite, Flutter Test | Unit tests for sensor engine, Mockito verification for ReadingRepository, Espresso UI simulation test, and Flutter widget tests |

## Architecture Flow

```text
[Virtual ESP32 Bracelet Simulator]
        |  (BPM, GSR, Battery, Anti-Tamper Lock)
        v
[Android Patient App] --> Local Room & SQLite DB
        |
        v  (Real-Time Sync via Firebase RTDB)
+---------------------------+---------------------------+
|  Flutter Companion App    |  Android Caregiver App    |
|  (Live Vitals + History)  |  (Live Alerts + Notes)    |
+---------------------------+---------------------------+
        |
        v
[NeuroGuard Gemini AI Agent] --> Autonomous Breathing / SOS / DB Actions
```

## Running Tests

```bash
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
cd neuroguard_flutter && flutter test
```