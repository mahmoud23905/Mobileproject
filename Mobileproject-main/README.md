# NeuroGuard

Android application for simulated physiological stress monitoring.

## Automated tests added

### Local unit tests (JUnit + Mockito)
- `MockSensorEngineTest`: checks generated Heart Rate and GSR ranges, normal/high-stress classification, and verifies the sensor-engine contract with Mockito.

Run from Android Studio: **app > Tasks > verification > testDebugUnitTest** (or use the Gradle tool window).

### Instrumented tests (Android device/emulator)
- `VitalDatabaseHelperTest`: creates a clean SQLite database, inserts readings, and checks the stored record count.
- `PatientSimulationEspressoTest`: presses **Simulate Reading** until a high-stress sample appears, then checks the red stress card and visible breathing button.

Run from Android Studio: **app > Tasks > verification > connectedDebugAndroidTest**. An emulator or USB-connected Android device is required.

## Notes
- The stress thresholds and generated sensor ranges are centralized in `MockSensorEngine`.
- The existing UI behavior and database schema are retained.
- Instrumented tests use a real Android SQLite database; they must run on an emulator/device, not as local JVM tests.
