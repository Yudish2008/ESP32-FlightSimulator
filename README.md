# JavaFX + Java RMI + ESP32 Tilt 3D Flight Simulator (No Edge AI)

A **100% Pure Java + JavaFX** desktop 3D flight simulator integrated with **Java RMI** (`java.rmi.*`), deterministic **MPU6050 Tilt Threshold Detection** (`ThresholdGestureDetector`), live **ESP32 Serial Bridge** (`ESP32SerialBridge`), and real-time **Safe/Unsafe Landing Prediction** (`LandingPredictor`).

> **No Edge AI / No Neural Network:** All neural-network classifiers (`EdgeAIGestureClassifier`, `GestureDatasetGenerator`, `model_weights.h`) have been removed and replaced with deterministic `atan2` pitch/roll threshold math with a `±12°` neutral deadband.

## Key Capabilities

1. **Hardware-Accelerated JavaFX 3D World (`FlightWorld3D` & `Aircraft3D`)**
   - Detailed 3D aircraft (fuselage, swept wings, red/green navigation beacons, landing gear, spinning propeller)
   - Endless height-colored procedural `TriangleMesh` terrain, airport runway with edge lights, control tower, **PAPI glide-slope approach lights**, drifting 3D clouds, and **3D Checkpoint Rings (`LVL 1..20`)**
   - **3 Camera Modes** (`Chase Cam`, `Cockpit HUD`, `Tower Cam` — toggle with `C` or toolbar button)
2. **Glass Cockpit HUD & Safe/Unsafe Landing Prediction (`CockpitHudOverlay` & `LandingPredictor`)**
   - Artificial horizon with highlighted **Safe Pitch (`-3.0° to +10.0°`)** and **Safe Roll (`-8.0° to +8.0°`)** zones
   - Live airspeed (`35–85 m/s`), AGL altitude, sink rate (`≤ 6.0 m/s`), compass heading, and touchdown ETA
   - Flashing **`⚠ UNSAFE LANDING CONDITION`** banner + synthesized cockpit warning tone (`FlightAudioFX`)
3. **Java RMI Telemetry & Persistence (`FlightService` on port `1099`)**
   - Tracks **Start Time**, **Stop Time**, **Duration**, **Distance Traveled**, **Levels Completed**, **Current & Max Height**, **Safe Landings Count**, **Crash Count & Crash Log**, and **LandingAssessment**
   - Atomically persists all sessions to `data/flight_records.ser` and `data/flight_records.csv`
4. **Deterministic Tilt Gesture Detector (`ThresholdGestureDetector` + ESP32 Firmware)**
   - Pure Java `atan2` pitch/roll threshold detector with `±12°` deadband (`NEUTRAL`, `TILT_BACK`, `TILT_FORWARD`, `TILT_LEFT`, `TILT_RIGHT`)
   - Arduino ESP32 + MPU6050 sketch in [GestureController.ino](file:///c:/Users/DELL/.antigravity-ide/JavaRMIFlightSimulator-NoAI/esp32/GestureController/GestureController.ino)

## Run the JavaFX 3D Simulator

```powershell
cd c:\Users\DELL\.antigravity-ide\JavaRMIFlightSimulator-NoAI
mvn -o javafx:run
```

*(In Eclipse: import `JavaRMIFlightSimulator-NoAI` as an Existing Maven Project, then run Maven goal `javafx:run` or run `com.yudish.flight.Main` with JavaFX on the module path.)*

## Run Automated Tests

```powershell
mvn -o compile
java -cp target\classes com.yudish.flight.rmi.RMIConnectionTest
java -cp target\classes com.yudish.flight.ai.GestureDetectorTest
java -cp target\classes com.yudish.flight.web.WebRMIIntegrationTest
java -cp target\classes com.yudish.flight.SystemIntegrationTest
```
