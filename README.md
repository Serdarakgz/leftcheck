# LeftCheck

**LeftCheck** is a lightweight, privacy-first Android utility that prevents you from leaving behind paired Bluetooth devices (earbuds, smartwatches) or forgetting essentials when exiting your car—**without using GPS, background location, or 24/7 background polling**.

---

## Key Features

- **Zero Location Permissions:** Does not request `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, or `ACCESS_BACKGROUND_LOCATION`. Works 100% offline.
- **Event-Driven & Battery-Friendly:** Runs no background service while your devices are connected. Starts an ephemeral foreground service only when a monitored device disconnects (`ACTION_ACL_DISCONNECTED`) and shuts down automatically upon reconnection (`ACTION_ACL_CONNECTED`), alert completion, or a 60-minute timeout.
- **Smart False-Alarm Prevention:**
    - **Silent at Disconnect:** No buzz when you put earbuds in their case while sitting at your desk.
    - **Bluetooth-Off Guard:** Ignores disconnect broadcasts triggered when you turn off your phone's Bluetooth.
    - **Two-Tier Progressive Alerts:** Sends a low-priority silent notification with a **`With Me`** quick action first, escalating to a high-priority vibrating alert only if you keep walking away.
- **Device-Specific Profiles:**
    - **Earbuds:** Tier 1 silent alert at **+20 steps** → Tier 2 urgent alert at **+100 steps** (or **+200 steps** if **`With Me`** is tapped).
    - **Watch:** Tier 1 silent alert at **+25 steps** → Tier 2 urgent alert at **+100 steps** (or **+200 steps** if **`With Me`** is tapped).
    - **Car:** Single-tier vibrating exit checklist (*wallet, bag, phone charger*) at **+10 steps** after ignition/Bluetooth disconnect.
    - **Other:** Standard two-tier protection for speakers, trackers, or accessories.

---

## Architecture & Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose (Material 3)
- **Local Storage:** Room (`AppDatabase`, `MonitoredDevice` keyed by MAC address)
- **Sensors & System APIs:**
    - `Sensor.TYPE_STEP_COUNTER` (hardware step counter)
    - `BluetoothDevice.ACTION_ACL_DISCONNECTED` / `ACTION_ACL_CONNECTED`
    - Foreground Service (`foregroundServiceType="health"`)
    - Google Play Services Activity Recognition (`IN_VEHICLE` transition filtering — in active development)

---

## Permissions Explained

| Permission | Purpose |
| :--- | :--- |
| `BLUETOOTH_CONNECT` | Lists paired Bluetooth devices and identifies which monitored device disconnected or reconnected. |
| `ACTIVITY_RECOGNITION` | Reads the hardware step counter and detects vehicle transitions (`IN_VEHICLE`) without GPS. |
| `POST_NOTIFICATIONS` | Displays silent Tier 1 check-ins, urgent Tier 2 alerts, and the active monitoring status indicator. |

---

## Project Status

- **Current Milestone:** Phase 8 — Implementing `IN_VEHICLE` transition filtering (`ActivityTransition` API) after completing persistent circular telemetry logging (`DebugLog`) and real-world shuttle, city bus, and underground metro calibration on Samsung Galaxy S23.
- **Next Milestones:** `IN_VEHICLE` service integration (Step 8.3), UI/UX polish & custom car checklist editor (Step 9), 2-week field validation (Step 10), and Google Play closed testing (Step 13).

---

## Building Locally

1. Clone the repository and open it in **Android Studio** (Ladybug or newer).
2. Ensure JDK 17+ and Android SDK (`targetSdk 37`) are configured.
3. Build and install the debug APK on a physical Android device (hardware step counter required):
   ```bash
   ./gradlew :app:assembleDebug