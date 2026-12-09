# LeftCheck

**LeftCheck** is a lightweight, privacy-first Android utility that helps prevent you from leaving behind paired Bluetooth gear (earbuds, smartwatches, accessories), reminds you of essentials the moment you exit your car, and helps locate dropped devices nearby—**100% offline, with zero GPS or location permissions**.

---

## Key Features

- **Zero Location Permissions (`NO GPS • OFFLINE`):** Does not request `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, or `ACCESS_BACKGROUND_LOCATION`. No cloud servers, no accounts, no analytics.
- **Event-Driven & Battery-Friendly:** Runs no 24/7 background polling service. Starts an ephemeral foreground service only when a monitored non-car device disconnects (`ACTION_ACL_DISCONNECTED`) and shuts down automatically on reconnection (`ACTION_ACL_CONNECTED`), alert completion, or a 60-minute timeout.
- **Smart False-Alarm & Drive-Away Protection:**
  - **Silent at Disconnect:** No buzz when you put earbuds in their case while sitting at your desk.
  - **Bluetooth-Off Guard:** Ignores disconnect broadcasts triggered when you turn off your phone's Bluetooth.
  - **Transit Filtering (`IN_VEHICLE`):** Pauses step counting while riding in a bus, train, or car, resets step baselines on exit, and includes a 60-step safety valve if vehicle detection sticks.
  - **Drive-Away Escalation:** If a Tier 1 check-in goes unanswered and you get into your saved car (`CAR` reconnect) or start driving (`IN_VEHICLE ENTER`, provided the device did not disconnect inside a vehicle), LeftCheck escalates to Tier 2 automatically—with a final safeguard on 60-minute timeout.
- **Device-Specific Profiles & 3 Alert Intensity Levels (`Lv.1 – Lv.3`):**
  - **Earbuds & Other:** Tier 1 silent check-in with **`With Me`** button at **+20 steps** (~15 m) → Tier 2 urgent alert at **+100 steps** (or **+200 steps** if **`With Me`** is tapped).
  - **Watch:** Tier 1 silent check-in at **+25 steps** (~20 m) → Tier 2 urgent alert at **+100 steps** (or **+200 steps** if **`With Me`** is tapped).
  - **Car:** Instant exit checklist notification (*wallet, bag, phone charger* — customizable) the moment your car Bluetooth disconnects, with no walking delay.
  - **Per-Device Vibration Levels:** Choose **Lv.1** (1 strong pulse), **Lv.2** (2 strong pulses), or **Lv.3** (3 strong pulses + an extra *~220 m / +300 steps* final check for non-car gear).
- **Signal Radar & Safety-Confirmed Audio Ping:**
  - **Zero-GPS Proximity Radar:** Tracks dropped earbuds, watches, or accessories (cars excluded) using responsive asymmetric RSSI smoothing, session `Peak %`, and live `Getting Closer` / `Moving Away` direction trends.
  - **Ring Earbud (Audio Ping):** Plays a safety-confirmed, gently ramping dual-tone finder chirp through connected Bluetooth earbuds via native `MediaPlayer` audio routing, with live media volume display and 45-second auto-stop.

---

## Architecture & Tech Stack

- **Language & UI:** Kotlin (`2.2.10`), Jetpack Compose (Material 3), custom Dark Navy Comic-Gadget UI system
- **SDK Targets:** `minSdk 24` (Android 7.0), `targetSdk 37`
- **Local Storage:** Room (`AppDatabase`, `MonitoredDevice` keyed by MAC address) + `SharedPreferences` (`DeviceAlertProfileStore`, `VehicleStateStore`)
- **Sensors & System APIs:**
  - `Sensor.TYPE_STEP_COUNTER` (hardware step counter)
  - `BluetoothDevice.ACTION_ACL_DISCONNECTED` / `ACTION_ACL_CONNECTED` & `BluetoothA2dp`
  - BLE Low-Latency Scanner (`BluetoothLeScanner`) + conditional `BluetoothGatt` RSSI fallback
  - Foreground Service (`foregroundServiceType="health"`)
  - Google Play Services Activity Recognition (`DetectedActivity.IN_VEHICLE`)
  - `MediaPlayer` with locally synthesized 16-bit PCM `.wav` Audio Ping

---

## Permissions Explained

| Permission | Purpose |
| :--- | :--- |
| `BLUETOOTH_CONNECT` *(API 31+)* / `BLUETOOTH` *(API < 31)* | Lists paired Bluetooth devices and detects when a protected device disconnects or reconnects. |
| `BLUETOOTH_SCAN` *(API 31+, `neverForLocation`)* | Requested just-in-time only when using the **Radar** tab to scan nearby BLE signal strength without requesting any location permission. |
| `ACTIVITY_RECOGNITION` *(API 29+)* | Reads the hardware step counter and detects `IN_VEHICLE` transit transitions without GPS. |
| `POST_NOTIFICATIONS` *(API 33+)* | Displays Tier 1 check-ins, urgent Tier 2/3 alerts, instant car checklists, and the active watch indicator. |
| `VIBRATE` & `FOREGROUND_SERVICE_HEALTH` | Delivers per-device haptic alert patterns (`Lv.1–3`) and runs short-lived disconnect monitoring reliably. |

---

## Project Status

- **Completed:** Core protection engine, `IN_VEHICLE` transit filtering, Dark Navy Comic-Gadget UI overhaul, custom car checklist editor, per-device `Lv.1–3` alert intensity profiles, Zero-GPS Signal Radar + Audio Ping, instant `CAR` disconnect checklists, and unified drive-away Tier 2 escalation.
- **Next Milestones:** Daily Galaxy S23 field validation (Step 11), EN/TR localization & static offline Privacy Policy (Step 12), pre-release cleanup & Play Console `health` service declaration (Step 13), and 14-day Google Play Closed Testing → v1.0 release (Step 14).

---

## Building Locally

1. Clone the repository and open it in **Android Studio**.
2. Ensure JDK 17+ and Android SDK (`compileSdk 37` / `targetSdk 37`) are configured.
3. Build and install the debug APK on a physical Android device (hardware step counter required):
   ```bash
   ./gradlew :app:assembleDebug
   ```