<div align="center">

<img src="docs/d_wear_logo.png" alt="D Wear Logo" width="128" />

# D Wear

**Open-source Android companion app built from BLE packet reverse engineering to bring discontinued smartwatches back to life — and add capabilities they never had from the factory.**

<p>
  <a href="https://studio-6811924989-e691c.web.app">
    <img src="https://img.shields.io/badge/🌐%20Live%20Website-d--wear-FF5A4D?style=for-the-badge" alt="Live Website" />
  </a>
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
  <img src="https://img.shields.io/badge/Maps-OpenStreetMap%20%2B%20OSRM-00BFA5?style=flat-square" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20Local%20%7C%20No%20Cloud-059669?style=flat-square" />
</p>

</div>

---

## Website, Direct Download & Quick Start

> **Website:** **[https://studio-6811924989-e691c.web.app](https://studio-6811924989-e691c.web.app)**  
> **APK:** **[Download D Wear APK (Direct Link)](https://github.com/nandakumarjobs9090-png/D_Wear/releases/download/latest-dev/app-debug.apk)** — signed with a permanent certificate for seamless in-app OTA updates.

1. Tap the **Direct Download APK** badge above and install `app-debug.apk` on Android 8.0+.
2. Grant **Bluetooth / Nearby Devices**, **Location** (required by Android BLE scan, GPS navigation, and weather), and **Notification Access**.
3. Open **Watch → Start Scan** and connect to your **DIZO Watch R Talk Go**.
4. Future releases update directly inside the app via **Settings → Check for Updates**.

---

## Why D Wear Exists

When smartwatch brands shut down their companion apps or drop support, perfectly good AMOLED hardware loses time sync, notifications, health history, weather, workouts, and watch faces.

**D Wear** replaces the discontinued companion app for the **DIZO Watch R Talk Go** (`RH304V001797`) with a clean, **100% offline-first, ad-free, zero-cloud** Android app — and goes further by projecting **turn-by-turn navigation & `360×360` mini-maps** directly onto the watch without modifying watch firmware.

---

## Standout Highlights

- **Wrist Navigation & `360×360` Mini-Map Projection:** Built-in OpenStreetMap + OSRM navigation tab on your phone that projects both **instant Turn-by-Turn wrist alerts (`0xC5`)** and a **1-Second Vector Mini-Map Watch Face (`0x26`/`0x27`)** onto your wrist — plus a **Google Maps Notification Bridge**.
- **On-Device Watch Face Studio (`360×360`):** Compiles custom watch faces, animated GIFs, and edited photos directly on your phone into RGB565 + Row-RLE `.bin` dials with CRC32 verification — no cloud server required.
- **Zero Fake Data:** Every step count, heart rate, SpO2, sleep stage, stress/fatigue/mood reading, and workout comes from real BLE packets and local Room persistence.

---

## Complete Feature Guide

### 1. Summary Dashboard & Home-Screen Widget
- **Daylight Apple Fitness / Zepp UI:** Concentric 3-ring Activity hero (**Steps**, **Calories**, **Distance**) + 7-day activity chart.
- **Customizable Bento Grid:** Tap **Customize** on Summary to reorder or show/hide Heart Rate, Sleep, Blood Oxygen, Stress & Mood, Weather, and Latest Workout cards.
- **Android Home-Screen Widget:** `DWearWidgetProvider` displays live **Steps**, **Heart Rate**, **Watch Battery %**, and **Connection Status** right on your phone home screen.

### 2. Navigate & Watch Map Projection
- **5 In-App Map Styles (`osmdroid`):** Switch between **Voyager**, **Dark**, **Satellite** (Esri World Imagery), **Terrain** (OpenTopoMap), and **Standard** (OSM).
- **Interactive Controls:** Expandable map (`360dp` ↔ `540dp`), **Follow-Me** heading-up camera, **Zoom +/-**, **Long-Press Pin Drop**, **Nearby Quick POIs** (Fuel, Food, Hospital, Parking, Cafe), **Recent Places**, and an expandable **Turn-by-Turn Step List**.
- **Drive / Walk / Cycle Routing:** Powered by **Nominatim** search and **OSRM** turn-by-turn routing (zero API keys).
- **1-Second Vector Mini-Map (`0x26`/`0x27`):** Renders a pure AMOLED `#000000` heading-up mini-map with radar range rings, glowing cyan route polyline, amber next-turn target ring, green heading chevron, `Xh Ym` ETA, and a compact bottom clock (~15% height, freeing ~85% of the screen for the map) compressed to ~15–25 KB for fast BLE sync.
- **Auto-Wake Before Every Turn (`0xC5`):** Pushes directional Unicode alerts (`↱`, `↰`, `⬆`, `↺`, `🏁`) at `500m / 250m / 100m / 30m` milestones and refreshes every 14s when within `300m` of a turn so the watch screen wakes automatically.
- **Google Maps Notification Bridge (`0xC5`):** Automatically forwards ongoing Google Maps turn-by-turn notifications to your watch.

### 3. Watch Face Studio (`360×360`)
- **Pinned Live Preview:** `172dp` circular watch bezel stays pinned at the top while scrolling controls, displaying your **real Steps, HR, Battery %, and 12h/24h time**.
- **Store & Animated Presets:** Curated digital Store faces (*Metal 157*, *Super Terminal*, *Steampunk Brass*, *Gani 13 Tactical*, *V2 Digital Amber*) and 5 animated presets (*Static Power*, *Neon Pulse*, *Radar Sweep*, *Starfield*, *Ocean Wave*).
- **Compact 3-Tab Photo & GIF Editor:** **Crop & Filter** (drag-to-pan, `1.0×–3.0×` zoom, `90°` rotation, dim, GIF speed, color filters), **Clock & Font** (position, font style, independent **Clock Color**, 12h/24h preview), and **Widgets** (Date, Steps, HR, Battery, Vignette, Ticks) with automatic GIF frame-cap compression under the watch's `1 MiB` dial limit.
- **Recent Watch Faces History:** Auto-saves uploaded dials locally (`filesDir/watchfaces/`). **Tap** for 1-click re-upload, or **long-press** to **Pin to Front**, **Rename**, **Edit** (reloads photo/GIF frames & adjustments), or **Delete**.
- **Smart Upload / Stop / Retry Button:** Single action button switches cleanly between **Upload to Watch**, **Stop (XX%)**, and **Retry Upload** if rejected, plus `XX / 1024 KB` size readout and **Save PNG** export.

### 4. Health, Vitals, Sleep & 15 Workouts
- **Vitals (`Heart Rate`, `SpO2`, `Stress/Fatigue/Mood`):** On-demand measurements, 24-hour history charts, **Stress/Fatigue/Mood (`0x44`)** trend tracking with a 1-tap **"Start 1-min Breath Training"** prompt on high stress, and **CSV / JSON** export.
- **Guided 4-4-6 Breath Training:** Live heart rate tracking with **Before / Lowest / After BPM** comparison and persistent **Session History** showing BPM drop across sessions.
- **15 Watch Workout Modes (`0xFD`):** Start/stop from phone or watch across Outdoor Walk, Run, Cycle, Jump Rope, Swimming, Badminton, Table Tennis, Mountaineering, Basketball, Football, Yoga, Gymnastics, Freestyle, Skiing, and Strength — with **Long-Press Pinned Favorites**, **Sport Filter**, **Avg / Max HR**, and **4-Zone HR breakdown** (`Light / Moderate / Vigorous / Peak`).
- **Sleep & Packet Diagnostics:** Sleep stages breakdown + **Sleep Sync Diagnostics** card displaying raw captured `0x31`/`0x32` packets and manual sync trigger.

### 5. Watch & Companion Controls
- **Unified Watch Card:** Single top card showing **Start Scan / Reconnect** when disconnected and Watch Name, Battery %, and **Disconnect** when paired, with **Auto-Reconnect** in background and auto-hidden Connection Help once paired.
- **Quick Watch Toggles:** 1-tap switches for **DND**, **Wake Alarm**, **Drink Water**, and **Sedentary Alert**, plus **Find Watch**, **Find Phone**, and **Sync Now**.
- **Per-App Notification Filter:** Choose exactly which installed apps forward notifications to the watch (`0xC5`).

---

## Reverse-Engineered BLE Protocol (`DIZO Watch R Talk Go`)

| Service / Characteristic | Opcode | Purpose |
|---|---|---|
| `000055ff` (`33f1` / `33f2`) | `0xA1`, `0xA2`, `0xF9` | Real-time HR, battery, device info & capability bitmap |
| `000055ff` (`33f1` / `33f2`) | `0xB1`, `0xB2`, `0xF7`, `0x34` | Hourly steps, 24h HR history & 24h SpO2 history |
| `000055ff` + `000056ff` (`34f2`) | `0x31`, `0x32` | Sleep session headers & sleep stage packets |
| `000055ff` (`33f1`) | `0x44` | Stress, fatigue & mood telemetry + on-demand scan |
| `000055ff` (`33f1`) | `0xFD` | 15 sport workout start/stop & live 14-byte telemetry |
| `000055ff` (`33f1`) | `0xC5` | Chunked UTF-16BE notifications & Turn-by-Turn alerts |
| `000055ff` + `000056ff` (`34f1`) | `0x26`, `0x27` | `360×360` RLE watch face & mini-map dial upload (`4 KiB` block-acked) |

> **Safety Guardrail:** Firmware OTA (`00006287`) and factory reset (`0xAD`) commands are intentionally excluded to prevent bricking the watch.

---

## Technical Architecture

| Layer | Implementation |
|---|---|
| **UI** | Jetpack Compose, Material 3, Navigation Compose |
| **State & DI** | ViewModel, Kotlin `StateFlow`, Dagger Hilt |
| **Local Storage** | Room Database v2 (`heart_rate`, `steps`, `sleep`, `spo2`, `workouts`, `breath_sessions`, `stress_records`, `devices`) |
| **BLE Stack** | Serialized `BluetoothGatt` command queue + foreground `BleConnectionService` + `OpenWearNotificationListener` |
| **Maps & Routing** | `osmdroid` (`6.1.18`), Nominatim Geocoding, OSRM Turn-by-Turn API |
| **Watch Face Engine** | On-device `Canvas` → RGB565 → Row-RLE `.bin` builder with CRC32 |
| **CI / CD** | GitHub Actions automated signed builds published to `latest-dev` |

### Verified Hardware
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
