# LeftCheck — Project Architecture & Development Roadmap

## 1. Overview & Core Constraints
- **App Name:** LeftCheck
- **Package:** `com.example.bluetoothapp`
- **SDK Targets / Primary Test Device:** `minSdk 24`, `targetSdk 37`, `compileSdk 37` / Samsung Galaxy S23 (Default **Optimize** battery mode)
- **Tech Stack:** Kotlin (`2.2.10`), Jetpack Compose (Material 3, Dark Navy Comic-Gadget theme), Room (`2.8.5`), Foreground Service (`health`), `Sensor.TYPE_STEP_COUNTER`, Google Play Services Activity Recognition (`play-services-location:21.4.0`), BLE Scanner / GATT RSSI, `MediaPlayer` PCM `.wav` Audio Ping
- **Zero-Location Constraint:** LeftCheck never requests or uses GPS or location permissions (`ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`). `BLUETOOTH_SCAN` is declared strictly with `android:usesPermissionFlags="neverForLocation"` (API 31+) and requested just-in-time inside the Radar tab only. On API 24–30, disconnected BLE scanning is intentionally disabled to preserve Zero-GPS compliance (connected GATT/Audio Ping remains available).
- **Permissions Declared:**
  - `BLUETOOTH_CONNECT` (API 31+) / `BLUETOOTH` (`maxSdkVersion="30"`)
  - `BLUETOOTH_SCAN` (API 31+, `neverForLocation`, just-in-time in Radar only — NOT required at app startup)
  - `ACTIVITY_RECOGNITION` (API 29+)
  - `POST_NOTIFICATIONS` (API 33+)
  - `VIBRATE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH`

---

## 2. Current Codebase Structure

### Core Protection & System Layer (`com.example.bluetoothapp`)
- `MainActivity.kt` — Runtime permission orchestration (excluding `BLUETOOTH_SCAN`), paired device loading, navigation host (`Home` / `Radar` / `How It Works` + full-screen `Add Device` sub-screen with `BackHandler`), and temporary `DebugLogsDialog`.
- `PairedDevicesHelper.kt` — Safely queries bonded Bluetooth devices and connection state.
- `AppDatabase.kt`, `MonitoredDevice.kt`, `MonitoredDeviceDao.kt` — Room database storing monitored gear keyed by `macAddress` (`deviceName`, `isMonitored`, `deviceType`, `customChecklist`).
- `DeviceAlertPolicy.kt` — Maps device categories (`EARBUDS`, `WATCH`, `CAR`, `OTHER`) to `AlertThresholdConfig`.
- `DeviceAlertProfileStore.kt` — `SharedPreferences` store for per-device alert intensity levels (`LEVEL_STANDARD = 1`, `LEVEL_MODERATE = 2`, `LEVEL_STRICT = 3`).
- `VehicleStateStore.kt`, `ActivityTransitionManager.kt`, `ActivityTransitionReceiver.kt` — Registers and persists `DetectedActivity.IN_VEHICLE` transitions; notifies active `StepMonitorService` sessions via `ACTION_VEHICLE_ENTERED` when entering a vehicle.
- `BluetoothDisconnectReceiver.kt` — Listens to `ACTION_ACL_DISCONNECTED`, ignores events when phone Bluetooth is off/turning off, queries Room (`goAsync()` + `Dispatchers.IO`):
  - For `CAR`: fires instant exit checklist notification via `NotificationHelper.showTier2UrgentNotification` without requiring `ACTIVITY_RECOGNITION` or starting `StepMonitorService`.
  - For `EARBUDS`, `WATCH`, `OTHER`: checks `ACTIVITY_RECOGNITION` and starts `StepMonitorService`.
- `BluetoothConnectReceiver.kt` — Listens to `ACTION_ACL_CONNECTED`, cancels all device notifications (Tier 1/2/3) via `NotificationHelper.cancelDeviceNotifications`, sends `ACTION_DEVICE_RECONNECTED`, and—if a saved `CAR` connects while another device has an active watch session—dispatches `ACTION_CAR_CONNECTED` for zero-latency drive-away escalation.
- `NotificationActionReceiver.kt` — Handles the `"With Me"` lock-screen action (`ACTION_WITH_ME`).
- `NotificationHelper.kt` — Manages notification channels (`disconnect_silent_alerts`, `disconnect_urgent_alerts`, `step_monitor_service`), per-MAC Tier 1/2/3 IDs, haptic patterns for `Lv.1–3`, and ongoing service notification (`SERVICE_NOTIFICATION_ID = 1000`).
- `StepMonitorService.kt` — Multi-session ephemeral foreground service (`health`, 60-minute `TIMEOUT_MS`) tracking hardware step deltas, `IN_VEHICLE` pause/resume + 60-step safety valve, single-fire unified `triggerTier2Escalation(...)` (walking, `ACTION_CAR_CONNECTED`, `ACTION_VEHICLE_ENTERED`, 60-min timeout), and `Lv.3` `+300`-step final follow-up.
- `MonitoringStateHolder.kt` — Reactive `StateFlow` exposing active watch sessions to the UI and receivers.
- `DebugLog.kt` — Thread-safe (`@Synchronized`) circular file logger (`filesDir/leftcheck_debug.log`, 200 KB cap, trims to latest 100 KB).

### Signal Radar & Audio Ping Layer (`com.example.bluetoothapp`)
- `SignalRadarEngine.kt` — Isolated Zero-GPS Bluetooth proximity engine (`StateFlow<RadarReadingState>`). Uses BLE-first aggressive low-latency scanning on API 31+ (matching MAC or device name for RPA rotation) with a 3.5-second conditional `BluetoothGatt` fallback only when BLE is silent (eliminating `GATT status=147` contention). Applies 3-sample median + asymmetric EMA (`alpha = 0.58` rising / `0.20` falling), 7-point zone hysteresis (`COLD`, `WARM`, `HOT`, `RIGHT_HERE`), session `Peak %`, and 2.4-second windowed direction trend (`GETTING_CLOSER`, `MOVING_AWAY`, `STEADY`).
- `RadarAudioEngine.kt` — Pure `MediaPlayer` + cached 16-bit PCM `.wav` finder chirp (`2400 Hz` / `3200 Hz` + harmonics) routed through Android's native `USAGE_MEDIA` Bluetooth path, with 2.5-second ear-safety volume ramp, 45-second auto-stop, and live `STREAM_MUSIC` volume helpers.

### Compose UI Layer (`com.example.bluetoothapp.ui`)
- `ComicUiPrimitives.kt`, `BrandHeader.kt` — Dark Navy Comic-Gadget cards, buttons, badges, category icons, and fixed top brand bar (`NO GPS • OFFLINE`).
- `FloatingNavIsland.kt` — 3-tab bottom navigation island (`Home`, `Radar`, `How It Works`).
- `HomeTab.kt` — Protected gear list, `Lv.1–3` intensity selector dialog with live vibration preview, custom car checklist editor, battery/permission guidance card, and top quick-action row (`Logs` / `Refresh` behind `SHOW_DEBUG_CONTROLS` + right-aligned `+ Add Device`).
- `AddDeviceTab.kt` — Full-screen paired device picker with Back navigation (`←` + `BackHandler`).
- `RadarTab.kt` — Non-`CAR` target picker, built-in 3-step quick guide & `?` help modal, animated comic radar canvas, live Bluetooth/A2DP/`AudioDeviceCallback` connection sync, live media volume readout, and `AudioPingSafetyDialog`.
- `HowItWorksTab.kt` — 5-step visual walkthrough, distance profile breakdown, and alert intensity overview.
- `GearUiModels.kt` — Shared UI models, category inference, and copy helpers.

---

## 3. Alert Thresholds, Intensity Levels & Escalation Rules

### Distance & Trigger Policies (`DeviceAlertPolicy`)
- **Disconnect Moment (Non-Car):** Silent at 0 steps to prevent desk/home false alarms.
- **`EARBUDS` / `OTHER`:**
  - **Tier 1 (Silent + `"With Me"`):** `+20` steps (~15 m)
  - **Tier 2 (Urgent Vibrating — unacknowledged):** `+100` steps after Tier 1 (~90 m)
  - **Tier 2 (Urgent Vibrating — `"With Me"` tapped):** `+200` steps buffer after acknowledgement
- **`WATCH`:**
  - **Tier 1 (Silent + `"With Me"`):** `+25` steps (~20 m)
  - **Tier 2 (Urgent Vibrating):** `+100` steps unacknowledged / `+200` steps after `"With Me"`
- **`CAR`:**
  - **Instant Single-Tier Checklist (`tier1Steps = 0`, `isSingleTierChecklist = true`):** Fires immediately upon `ACTION_ACL_DISCONNECTED` without starting `StepMonitorService` (default: *"Check wallet, bag, and phone charger before leaving your car."*).

### Per-Device Alert Intensity (`DeviceAlertProfileStore`)
- **`Lv.1` (Standard):** 1 strong vibration pulse (`amplitude 255`).
- **`Lv.2` (Moderate):** 2 strong vibration pulses for thicker jackets/pockets.
- **`Lv.3` (Strict):** 3 strong vibration pulses + (for non-`CAR` devices walking away) keeps session active for `+300` filtered steps (~220 m) to fire a final `"Everything with you?"` check.

### Drive-Away Escalation State Machine (Single-Fire Guarantee)
All escalation state lives purely in memory inside `MonitoringSession` (no persistent flags, no background polling outside active sessions). A single unified `triggerTier2Escalation(...)` guarded by `if (session.tier2Sent) return` prevents duplicate Tier 2 alerts across all triggers:
1. **Walking Thresholds:** `+100` unacknowledged or `+200` acknowledged steps.
2. **Saved `CAR` Reconnect (`ACTION_CAR_CONNECTED`):** Zero-latency Tier 2 escalation if another device currently has an unanswered Tier 1 (`tier1Shown && !isAcknowledged`).
3. **Vehicle Entry (`ACTION_VEHICLE_ENTERED`):** Escalates unanswered Tier 1 on `IN_VEHICLE ENTER` only if `!session.startedInVehicle` (preserves bus/transit false-alarm protection; `startedInVehicle` clears once the user takes real steps outside a vehicle).
4. **60-Minute Timeout Safeguard:** On session expiration, escalates once if `tier1Shown && !isAcknowledged`; silently expires if Tier 1 was never triggered (preserves "no alarm while sitting at a desk").

---

## 4. Explicitly Out of Scope / Rejected Proposals (Architectural Guardrails)
To keep LeftCheck simple, reliable, and free of notification fatigue, the following ideas were evaluated and **intentionally rejected**:
- **`STILL`-Exit Re-Prompting After `"With Me"` (Cafe Scenario / Proposal C):** Rejected because passive closed-case earbuds cannot signal presence; re-prompting every time a user stands up after sitting 20+ minutes causes severe false alarms at work/home and breaks when earbuds connect to another device (laptop/tablet).
- **Geiger Sonar Beeps in Signal Radar:** Removed after field testing; routing radar beeps separately from connected earbuds added complexity without meaningful UX gain over the smooth visual gauge + `Ring Earbud` Audio Ping.
- **Location Permissions on Android 11 and Below for Disconnected BLE Scan:** Rejected to uphold the strict `NO GPS • OFFLINE` privacy guarantee across all supported Android versions.

---

## 5. Field Telemetry & Calibration Results (Galaxy S23)
Tested on Samsung Galaxy S23 (`Optimize` battery mode) with `Nothing Ear` (`2C:BE:EE:75:CF:32`):
1. **Shuttle Bus (30 min seated):** Recorded **10 steps** total (`< 20` Tier 1) → **0 false alerts**.
2. **City Bus (25 min 26 sec):** Service started in `14 ms` from locked background; **0 false steps** in transit; Tier 1 `5 s` after exit (`20` steps), Tier 2 `1 min 48 s` later (`unackDelta = 100`).
3. **Underground Metro (~13 min standing, zero GPS):** Recorded **16 steps** in transit; Tier 2 `52 s` after exit (`unackDelta = 103`); reconnect cancellation in `20 ms`.
4. **Signal Radar & Audio Ping Field Tests:** Verified BLE low-latency lock-on in `0.2–0.7 s` (`58%–84%` while disconnected out-of-case), native `MediaPlayer` WAV playback (`88,244 bytes`, `streamMusic 15/15`) routed cleanly to `Nothing Ear`, and identified/resolved live reconnect unlock + `GATT status=147` timeout via BLE-first priority.

---

## 6. Development Roadmap (Locked Path to v1.0)

- [x] **Step 1–2:** Android Studio project setup (`minSdk 24`, `targetSdk 37`), Galaxy S23 testing setup, and Git/GitHub workflow.
- [x] **Step 3–4:** Kotlin & Jetpack Compose Material 3 foundation (`LeftCheckScreen`, paired device listing, device categories).
- [x] **Step 5:** Bluetooth ACL disconnect/reconnect receivers, Bluetooth-off guard, and notification channels.
- [x] **Step 6:** Room database (`AppDatabase`, `MonitoredDevice`) and `DeviceAlertPolicy` profiles (`EARBUDS`, `WATCH`, `CAR`, `OTHER`).
- [x] **Step 7:** Event-driven `StepMonitorService` with multi-session step deltas, `"With Me"` buffer, auto-cancel, and 60-minute timeout.
- [x] **Step 8 (8.0 – 8.3):** Robustness hardening, circular `DebugLog.kt`, `ActivityTransition` `IN_VEHICLE` integration, transit step pause/baseline reset, and 60-step safety valve.
- [x] **Step 9:** Dark Navy Comic-Gadget UI overhaul, custom `CAR` checklist editor, battery/permission guidance, live monitoring state, custom branding, and per-device `Lv.1–3` alert intensity profiles (`DeviceAlertProfileStore`).
- [x] **Step 10A:** Zero-GPS Signal Radar (asymmetric RSSI smoothing, hysteresis, trend, BLE-first + live connection sync), safety-confirmed `MediaPlayer` WAV Audio Ping (`Ring Earbud`), and refined 3-tab `FloatingNavIsland` + `Home` `+ Add Device` navigation.
- [x] **Step 10B:** Instant `CAR` disconnect checklist (no step counting), unified single-fire drive-away Tier 2 escalation (`CAR` reconnect + `IN_VEHICLE ENTER` + 60-min timeout safeguard), and full Tier 1/2/3 reconnect notification cleanup.
- [ ] **Step 11 — Field Validation (S23):** Real-world verification of instant `CAR` disconnect, own-car & taxi drive-away escalation, bus false-alarm immunity, and Radar live-sync using `DebugLog` telemetry.
- [ ] **Step 12 — Localization & Privacy Policy:** Full EN/TR string extraction (`values/strings.xml` & `values-tr/strings.xml`) and static HTTPS offline Privacy Policy (hosted via GitHub Pages).
- [ ] **Step 13 — Pre-Release Hardening & Play Console Setup:** Set `SHOW_DEBUG_CONTROLS = false`, configure signed release `.aab`, complete Data Safety ("zero data collected"), and record the short demo video for the `FOREGROUND_SERVICE_HEALTH` declaration.
- [ ] **Step 14 — Closed Testing & v1.0 Launch:** 14 continuous days of Google Play Closed Testing with 12+ opted-in testers (target 16–18 buffer), incorporate tester feedback, and submit for v1.0 production release.