# LeftCheck — Project Architecture & Development Roadmap

## 1. Overview & Core Constraints
- **App Name:** LeftCheck
- **Package:** `com.example.bluetoothapp`
- **Target SDK / Test Device:** `targetSdk 37` / Samsung Galaxy S23 (Default **Optimize** battery mode)
- **Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room Persistence Library, Foreground Service (`health`), Hardware `Sensor.TYPE_STEP_COUNTER`, Google Play Services Activity Recognition
- **Zero-Location Guarantee:** LeftCheck never requests or uses GPS or location permissions (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`). All detection runs 100% offline using Bluetooth ACL broadcasts, hardware step deltas, and activity transitions.
- **Permissions Used:**
    - `BLUETOOTH_CONNECT` (API 31+) / `BLUETOOTH` (API < 31)
    - `POST_NOTIFICATIONS` (API 33+)
    - `ACTIVITY_RECOGNITION` (API 29+)
    - `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_HEALTH`

---

## 2. Current Codebase Structure
- `MainActivity.kt` — Permission orchestration, paired device refresh, Material 3 `LeftCheckScreen`, and `DebugLogsDialog`.
- `PairedDevicesHelper.kt` — Queries bonded Bluetooth devices safely with runtime permission checks.
- `AppDatabase.kt`, `MonitoredDevice.kt`, `MonitoredDeviceDao.kt` — Room database storing monitored devices keyed by `macAddress` (`deviceName`, `isMonitored`, `deviceType`, `customChecklist`).
- `DeviceAlertPolicy.kt` — Maps device categories (`EARBUDS`, `WATCH`, `CAR`, `OTHER`) to `AlertThresholdConfig`.
- `BluetoothDisconnectReceiver.kt` — Listens to `ACTION_ACL_DISCONNECTED`, ignores events when phone Bluetooth is disabled/turning off, verifies `isMonitored` via Room (`goAsync()` + `Dispatchers.IO`), checks `ACTIVITY_RECOGNITION`, and starts `StepMonitorService`.
- `BluetoothConnectReceiver.kt` — Listens to `ACTION_ACL_CONNECTED`, cancels active device notifications, and notifies `StepMonitorService` to terminate monitoring for reconnected devices.
- `NotificationActionReceiver.kt` — Handles the `"With Me"` lock-screen notification action (`ACTION_WITH_ME`).
- `NotificationHelper.kt` — Manages three notification channels (`disconnect_silent_alerts`, `disconnect_urgent_alerts`, `step_monitor_service`), per-MAC notification IDs (`2000 + (macAddress.hashCode() and 0x0FFF)`), Tier 1 silent notifications, Tier 2 urgent vibrating alerts, and the ongoing service notification (`SERVICE_NOTIFICATION_ID = 1000`).
- `StepMonitorService.kt` — Multi-device foreground service tracking per-MAC `MonitoringSession` states against `Sensor.TYPE_STEP_COUNTER` deltas with a 60-minute (`TIMEOUT_MS`) safety timeout.
- `DebugLog.kt` — Thread-safe (`@Synchronized`) circular file logger writing to `filesDir/leftcheck_debug.log` (200 KB cap, trims to latest 100 KB).

---

## 3. Alert Thresholds (`DeviceAlertPolicy`)
- **0 Steps (Disconnect Moment):** Completely silent to avoid desk/home false alarms.
- **`EARBUDS`:**
    - **Tier 1 (Silent Notification + `"With Me"` button):** `+20` steps
    - **Tier 2 (Urgent Vibrating Alert — unacknowledged):** `+100` steps after Tier 1
    - **Tier 2 (Urgent Vibrating Alert — `"With Me"` tapped):** `+200` steps buffer after acknowledgement
- **`WATCH`:**
    - **Tier 1 (Silent Notification + `"With Me"` button):** `+25` steps
    - **Tier 2 (Urgent Vibrating Alert — unacknowledged):** `+100` steps after Tier 1
    - **Tier 2 (Urgent Vibrating Alert — `"With Me"` tapped):** `+200` steps buffer after acknowledgement
- **`CAR`:**
    - **Single-Tier Checklist (`isSingleTierChecklist = true`):** Urgent vibrating checklist notification at `+10` steps (default: *"Check wallet, bag, and phone charger before leaving your car."*).
- **`OTHER`:** Standard two-tier profile.

---

## 4. Field Telemetry & Calibration Results (Galaxy S23)
Tested on Samsung Galaxy S23 (`Optimize` battery mode) with `Nothing Ear` (`2C:BE:EE:75:CF:32`):
1. **Shuttle Bus (30 min seated):** Hardware step counter recorded **10 steps** total (`< 20` Tier 1 threshold) → **0 false alerts**.
2. **City Bus (25 min 26 sec):** Service started in `14 ms` from background while screen locked; recorded **0 false steps** during transit; triggered Tier 1 `5 s` after exiting (`20` steps) and Tier 2 `1 min 48 s` later (`+120` total / `unackDelta = 100`).
3. **Underground Metro (~13 min standing, zero GPS):** Recorded **16 steps** during transit; triggered Tier 2 `52 s` after exiting (`unackDelta = 103`); reconnection cancellation verified within `20 ms`.
4. **Calibration Conclusion:** Vehicle vibration and standing balance adjustments stay within **0–16 steps**, validating a **60-step safety valve** for the `IN_VEHICLE` filter.

---

## 5. Development Roadmap

- [x] **Step 1–2:** Android Studio project setup (`targetSdk 37`), Galaxy S23 device configuration, and Git/GitHub version control.
- [x] **Step 3–4:** Kotlin & Jetpack Compose Material 3 UI foundation (`LeftCheckScreen`, paired device listing, device type `FilterChip`s).
- [x] **Step 5:** Bluetooth ACL disconnect/reconnect receivers, Bluetooth-off guard, and notification channels.
- [x] **Step 6:** Room database (`AppDatabase`, `MonitoredDevice`) and `DeviceAlertPolicy` profiles (`EARBUDS`, `WATCH`, `CAR`, `OTHER`).
- [x] **Step 7:** Event-driven `StepMonitorService` with multi-session step delta tracking, `"With Me"` buffer, reconnection auto-cancel, and 60-minute timeout.
- [x] **Step 8.0:** Robustness hardening (`ACTIVITY_RECOGNITION` pre-check in `BluetoothDisconnectReceiver`, immediate `startForeground()` contract protection in `StepMonitorService`, dead code cleanup).
- [x] **Step 8.1:** Persistent circular file logger (`DebugLog.kt`) and in-app `Logs` viewer dialog (`Copy`, `Clear`, `Close`).
- [x] **Step 8.2:** Google Play Services `ActivityTransition` API integration (`VehicleStateStore.kt`, `ActivityTransitionReceiver.kt`, `ActivityTransitionManager.kt`) to track `DetectedActivity.IN_VEHICLE` enter/exit events.
- [ ] **Step 8.3(In Progress):** Integrate `VehicleStateStore.isInVehicle` into `StepMonitorService` (pause step accumulation while in transit for non-`CAR` devices, reset step baseline on vehicle exit, and enforce a **60-step safety valve** override).
- [ ] **Step 9:** UI/UX polish — custom `Car` checklist editor dialog, battery optimization (`Unrestricted`) & permission guidance card, device category icons, live monitoring status indicator, and custom launcher icon.
- [ ] **Step 10:** 2-week daily S23 calibration using `DebugLog` telemetry to finalize step thresholds.
- [ ] **Step 11:** EN/TR string localization and offline privacy policy documentation.
- [ ] **Step 12:** Pre-release cleanup (hide debug `Logs` button in release UI, prepare Google Play `health` foreground service declaration).
- [ ] **Step 13:** Google Play Closed Testing (14 days with 12+ opted-in testers) and v1.0 production launch.
- 