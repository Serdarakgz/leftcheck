# LeftCheck — Development Roadmap (PROJECT.md)

## Core Setup & Preparation
- **1. Setup & Installation ✅** (Android Studio, Samsung Galaxy S23 connection, and Hello Android completed)
- **2. Git, GitHub & Project Foundation ✅** (Private `leftcheck` repository and `PROJECT.md` created)
- **3. Kotlin & Compose Fundamentals ✅** (Initial units completed; continuing in parallel from Stage 4 onward)

## App Features & Functional Design
- **4. Bluetooth Disconnect Detection & Notification (Version 0) ✅**
    - *Notes:* Added static `BluetoothDisconnectReceiver` manifest registration (`exported="true"`), along with `BLUETOOTH_CONNECT` (API 31+) and `POST_NOTIFICATIONS` (API 33+) runtime permissions. Added a `BOND_BONDED` (paired devices only) filter to eliminate false disconnect triggers from nearby unbonded Samsung devices (Quick Share/BLE) and verified on S23.
- **5. Actionable Lock-Screen Notification (Version 1) ✅** *(Latest completed milestone — verified on S23 lock screen)*
    - *Design Update:* Replaced `[In Bag]` and `[In Pocket]` with a single **`[With Me]`** (TR: `[Yanımda]`) button to minimize user decision friction.
    - *Notes:* Implemented `NotificationActionReceiver` (`exported="false"`), silent lock-screen-visible `disconnect_silent_alerts` channel (`IMPORTANCE_LOW`, `VISIBILITY_PUBLIC`, `setSilent(true)`), and `PendingIntent` (`FLAG_IMMUTABLE`) dismissal flow. *(Currently fires immediately on disconnect; will be gated behind the 20-step threshold in Stage 7.)*
- **6. Device Selection & Persistence 📍 *(NEXT STEP)***
    - *Notes:* Allow users to select specific paired (`BOND_BONDED`) Bluetooth devices to monitor (e.g., Nothing Ear) and persist selections locally using **Room**.
- **7. Step Counter & Alert Logic (Version 2)**
    - *Architecture Update (Two-Tier Step State Machine):*
        - **0 steps (At disconnect):** No notification sent (zero disturbance while seated at a desk or library).
        - **Tier 1 (20 steps / ~15 m):** Silent notification with the `[With Me]` button appears on the lock screen.
        - **Tier 2 — Unacknowledged (+100 steps → ~120 total steps):** Vibrating alert triggers if `[With Me]` was not tapped.
        - **Tier 2 — Acknowledged (+200 steps → ~220 total steps):** If `[With Me]` is tapped (e.g., café/library restroom scenario), grants extra walking buffer; if exceeded, fires a single vibrating final check and terminates.
        - **Battery & Termination Rules:** Foreground service stops automatically if the device reconnects or if no threshold is reached within 60–90 minutes. **No location permissions in v1.0** to avoid Google Play background location review risks.
- **8. Activity Recognition (In Vehicle vs. Walking)**
    - *Notes:* Suppress false alerts while driving (`IN_VEHICLE`); trigger an immediate check without waiting 20 steps when transitioning from `IN_VEHICLE` to walking.

## Performance Optimization & Advanced Modules
- **9. Battery Constraints & Real-World Testing** (2-week daily testing on S23, One UI background battery restrictions, and step threshold calibration)
- **10. Device Profiles** (Earbuds, smartwatch, and car checklist: *"Wallet, bag ready?"*)
- **11. Extra Features** (Audible beep alert and BLE RSSI-based hot/cold proximity indicator)

## Finalization & Release
- **12. Polish & Localization** (Refactor package name from `com.example.bluetoothapp` to final package ID, app icon, Turkish localization via `values-tr` — e.g., `With Me` → `Yanımda`, and privacy policy)
- **13. Closed Testing & Google Play Release** (14-day closed testing track and Play Store launch)