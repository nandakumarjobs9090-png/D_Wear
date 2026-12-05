<div align="center">

<img src="docs/d_wear_logo.png" alt="D Wear Logo" width="128" />

# D Wear

**Open-source Android companion app built to bring discontinued smartwatches back to life.**

<p>
  <a href="https://github.com/nandakumarjobs9090-png/D_Wear/releases/download/latest-dev/app-debug.apk">
    <img src="https://img.shields.io/badge/⬇%20Direct%20Download-APK%20(Android%208.0%2B)-007BFF?style=for-the-badge" alt="Direct Download APK" />
  </a>
  <a href="https://github.com/nandakumarjobs9090-png/D_Wear/releases/tag/latest-dev">
    <img src="https://img.shields.io/github/v/release/nandakumarjobs9090-png/D_Wear?include_prereleases&label=Release&color=00BFA5&style=for-the-badge" alt="Latest Release" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-Apache%202.0-555555?style=for-the-badge" alt="Apache 2.0 License" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
  <img src="https://img.shields.io/badge/Bluetooth-BLE%20GATT-0082FC?style=flat-square&logo=bluetooth&logoColor=white" />
  <img src="https://img.shields.io/badge/Architecture-MVVM%20%2B%20Hilt%20%2B%20Room-1F2937?style=flat-square" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20Local%20%7C%20No%20Cloud-059669?style=flat-square" />
</p>

</div>

---

## Direct Download & Quick Start

> **[Download D Wear APK (Direct Link)](https://github.com/nandakumarjobs9090-png/D_Wear/releases/download/latest-dev/app-debug.apk)** — signed with a permanent certificate for seamless in-app updates.

1. Tap the **Direct Download APK** link above and install `app-debug.apk` on Android 8.0+.
2. Grant **Bluetooth / Nearby Devices**, **Location** (required by Android BLE scan & weather), and **Notification Access**.
3. Open **Device → Scan & Connect** and select your **DIZO Watch R Talk Go**.
4. Future releases install directly from **Settings → Check for Updates** inside the app.

---

## Why D Wear?

When smartwatch manufacturers discontinue their companion apps or pull them from app stores, working hardware loses time sync, notifications, health history, and watch face customization.

**D Wear** was engineered via Bluetooth Low Energy (BLE) packet reverse engineering to give the **DIZO Watch R Talk Go** (`RH304V001797`) a complete, modern replacement — **100% offline-first, ad-free, and free of cloud accounts or tracking**.

---

## Feature Overview

| Category | Capabilities |
|---|---|
| **Health & Activity Sync** | Hourly & daily steps, distance, calories, sleep stages (deep / light / awake), 24-hour heart rate + daily min/max/avg, 24-hour SpO2, auto time/units/profile sync, and multi-day weather push |
| **Live Telemetry, Stress & Breath** | On-demand Heart Rate, SpO2, **Stress / Fatigue / Mood** (`0x44`), **Guided 4-4-6 Breath Training** with Before/Lowest/After HR comparison, and one-tap **CSV / JSON** health export |
| **15 Watch Workout Modes** | Start/stop workouts from phone or watch (`0xFD`) with real-time HR, steps, pace & calories: Outdoor Walk, Run, Cycle, Jump Rope, Swimming, Badminton, Table Tennis, Mountaineering, Basketball, Football, Yoga, Gymnastics, Freestyle, Skiing, and Strength |
| **Apple Fitness / Zepp UI** | Daylight-first dashboard with concentric 3-ring Activity hero (Steps, Move, Distance), 2-column Bento Vitals/Sleep/Weather grid, and tappable Watch Status pill |
| **Watch Face Studio (`360×360`)** | Pinned live dial preview, **Store / Animated / Photo & GIF** category tabs + Preset Dropdown, **Recent Watch Faces** strip (tap for 1-click upload, long-press to **Edit** or **Delete**), smart **Upload / Stop / Retry** button, and **Save PNG** export |
| **Photo & GIF Face Editor** | Compact 3-tab editor (**Crop & Filter \| Clock & Font \| Widgets**) with drag-to-pan, zoom (`1.0×–3.0×`), `90°` rotation, dim & vignette, color filters, clock position, digit font styles, GIF speed, and live widget toggles |
| **Smart Companion** | Unified Watch Connection & Scan card (Start Scan / Disconnect), auto-hidden Connection Help once paired, real-time app notification forwarding (`0xC5` UTF-16BE), Find Watch, Find Phone, Alarms, Sedentary & Drink Water reminders, and DND |
| **Diagnostics & OTA** | Real-time BLE GATT packet logger with CSV export and built-in GitHub Releases OTA updater |

---

## Technical Architecture

| Layer | Implementation |
|---|---|
| **UI** | Jetpack Compose, Material 3, Navigation Compose |
| **State & DI** | ViewModel, Kotlin `StateFlow`, Dagger Hilt |
| **Local Storage** | Room Database (all health & sleep records stay on-device) |
| **BLE Protocol** | Serialized `BluetoothGatt` command queue over UTE/GloryFit GATT services (`000055ff` / `000056ff`) |
| **Watch Face Engine** | On-device `Canvas` renderer → RGB565 → Row-RLE compressor → `0x26`/`0x27` 4 KiB block-acked BLE transfer |
| **CI / CD** | GitHub Actions automated signed builds published to `latest-dev` |

### Supported Hardware
| Device | Verified Firmware | Display | Status |
|---|---|---|---|
| **DIZO Watch R Talk Go** | `RH304V001797` | `360×360` AMOLED (`1 MiB` dial limit) | Fully Supported |

---

## Building from Source

```bash
git clone https://github.com/nandakumarjobs9090-png/D_Wear.git
cd D_Wear
./gradlew assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`

---

## License

Licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for attribution details.
