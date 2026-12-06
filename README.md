<div align="center">

<img src="docs/banner.svg" alt="D Wear: the brand left, your watch didn't" width="100%" />

<br/>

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
  <img src="https://img.shields.io/badge/Maps-OpenStreetMap%20%2B%20OSRM-00BFA5?style=flat-square" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20Local%20%7C%20No%20Cloud-059669?style=flat-square" />
</p>

</div>

---

## What is D Wear?

When a smartwatch brand shuts down its companion app, perfectly good AMOLED hardware loses time sync, notifications, health history, weather, workouts and watch faces.

**D Wear** is a free, open-source Android app that replaces the discontinued companion app for the **DIZO Watch R Talk Go** (`RH304V001797`). It was built from BLE packet reverse engineering, runs **100% offline-first** with no ads and no account, and goes further than the factory app ever did: it puts **live map navigation on a watch that has no GPS**.

<div align="center">
<img src="docs/watch-faces.gif" alt="D Wear watch faces cycling every few seconds" width="300" />
<br/>
<sub>Real screenshots from the watch. Faces built on your phone with Watch Face Studio.</sub>
</div>

---

## Download & Quick Start

> **[Download D Wear APK (direct link)](https://github.com/nandakumarjobs9090-png/D_Wear/releases/download/latest-dev/app-debug.apk)**, signed with a permanent certificate so in-app OTA updates work smoothly.

1. Install `app-debug.apk` on a phone running Android 8.0 or newer.
2. Allow **Bluetooth / Nearby Devices**, **Location** (needed for BLE scanning, GPS navigation and weather) and **Notification Access**.
3. Open **Watch → Start Scan** and connect to your **DIZO Watch R Talk Go**.
4. Future releases install from inside the app: **Settings → Check for Updates**.

---

## Wrist Navigation: a map on a watch with no GPS

Your phone does the positioning and routing. D Wear draws a heading-up mini-map every second and sends it to the watch face over Bluetooth, with no change to the watch firmware.

<div align="center">
<img src="docs/navigation.svg" alt="Route on the phone and the mini-map on the watch, with turn alerts at 500, 250, 100 and 30 metres" width="640" />
<br/>
<sub>Illustration of the Navigate tab and the mini-map watch face.</sub>
</div>

<br/>

**Phone GPS → OSRM route → mini-map render → Bluetooth → your wrist**

| | |
|---|---|
| **1-second vector mini-map** (`0x26` / `0x27`) | Pure AMOLED `#000000`, heading-up, with radar range rings, a glowing cyan route line, an amber next-turn ring, a green heading arrow, `Xh Ym` ETA and a compact clock. Each frame is compressed to about 15–25 KB so it syncs fast. |
| **Auto-wake before every turn** (`0xC5`) | Directional alerts (`↱` `↰` `⬆` `↺` `🏁`) at `500 m / 250 m / 100 m / 30 m`, refreshed every 14 s within `300 m` of a turn so the screen wakes on its own. |
| **Google Maps notification bridge** | Forwards the ongoing Google Maps turn-by-turn notification to your watch automatically. |
| **Drive, walk and cycle routing** | Nominatim search and OSRM turn-by-turn routing. No API keys. |
| **5 map styles** (`osmdroid`) | Voyager, Dark, Satellite (Esri World Imagery), Terrain (OpenTopoMap) and Standard (OSM). |
| **Phone map controls** | Expandable map (`360dp` ↔ `540dp`), Follow-Me heading-up camera, zoom, long-press pin drop, nearby POIs (Fuel, Food, Hospital, Parking, Cafe), recent places and a turn-by-turn step list. |

---

## Health, Vitals & Workouts

<div align="center">
<img src="docs/health.svg" alt="Activity rings, sleep and heart rate" width="100%" />
</div>

- **Summary dashboard:** three concentric Activity rings (Steps, Calories, Distance) and a 7-day chart. Tap **Customize** to reorder or hide the Heart Rate, Sleep, Blood Oxygen, Stress & Mood, Weather and Latest Workout cards.
- **Home-screen widget:** live Steps, Heart Rate, Watch Battery % and Connection Status on your phone's home screen.
- **Vitals:** on-demand Heart Rate and SpO2, 24-hour history charts, Stress / Fatigue / Mood trends (`0x44`), and **CSV / JSON** export.
- **Guided 4-4-6 breath training:** live heart rate with Before / Lowest / After BPM and a session history. A 1-tap prompt appears when stress runs high.
- **15 workout modes** (`0xFD`): Outdoor Walk, Run, Cycle, Jump Rope, Swimming, Badminton, Table Tennis, Mountaineering, Basketball, Football, Yoga, Gymnastics, Freestyle, Skiing and Strength. Start from phone or watch, pin favourites, filter by sport, and see Avg / Max HR and a 4-zone breakdown (Light / Moderate / Vigorous / Peak).
- **Sleep:** stage breakdown plus a diagnostics card showing the raw `0x31` / `0x32` packets and a manual sync button.
- **Zero fake data:** every number comes from real BLE packets and local Room storage.

---

## Watch Face Studio (`360×360`)

Compile custom faces, animated GIFs and edited photos on your phone into RGB565 + Row-RLE `.bin` dials with CRC32 verification. No cloud server involved.

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/faces/metal-157.png" width="150" alt="Metal 157" /><br/><sub><b>Metal 157</b><br/>Retro LCD</sub></td>
    <td align="center"><img src="docs/faces/super-terminal.png" width="150" alt="Super Terminal" /><br/><sub><b>Super Terminal</b><br/>OLED HUD</sub></td>
    <td align="center"><img src="docs/faces/gani-13-tactical.png" width="150" alt="Gani 13 Tactical" /><br/><sub><b>Gani 13 Tactical</b><br/>Pixel-map HUD</sub></td>
    <td align="center"><img src="docs/faces/photo-face-1.png" width="150" alt="Custom photo face" /><br/><sub><b>Your photo</b><br/>Custom face</sub></td>
    <td align="center"><img src="docs/faces/photo-face-2.png" width="150" alt="Custom photo face" /><br/><sub><b>Your photo</b><br/>Custom face</sub></td>
  </tr>
</table>
</div>

- **Pinned live preview:** a `172dp` circular bezel stays at the top while you scroll, showing your real Steps, HR, Battery % and 12h/24h time.
- **Store faces:** *Metal 157*, *Super Terminal*, *Steampunk Brass*, *Gani 13 Tactical* and *V2 Digital Amber*.
- **Online Digital Store (`D_Wear_Faces`):** browse `360×360` digital watch face previews hosted on [D_Wear_Faces](https://github.com/nandakumarjobs9090-png/D_Wear_Faces) and download + sync any dial on demand over BLE (without cluttering Recent Photo & GIF faces).
- **Animated presets:** *Static Power*, *Neon Pulse*, *Radar Sweep*, *Starfield* and *Ocean Wave*, automatically frame-capped to stay under the watch's `1 MiB` dial limit.
- **3-tab photo & GIF editor:**
  - **Crop & Filter:** drag-to-pan, `1.0×–3.0×` zoom, `90°` rotation, dim, GIF speed (`80–450 ms`) and colour filters.
  - **Clock & Font:** position, font style, independent clock colour and a 12h/24h preview.
  - **Widgets:** Date, Steps, HR, Battery, Vignette and Ticks.
- **Recent Photo & GIF faces:** custom Photo/GIF and imported `.bin` dials are saved locally (`filesDir/watchfaces/`). Tap to re-upload in one step, or long-press to **Pin**, **Rename**, **Edit**, **Share `.bin`**, **Set Day/Night Face**, or **Delete**.
- **Import `.bin` & Auto Day/Night Switcher:** import any compatible `360×360` `.bin` watch face and automatically switch between your Day Face (`07:00–19:59`) and Night Face (`20:00–06:59`) on connect.
- **Smart upload button:** switches between **Upload to Watch**, **Stop (XX%)** and **Retry Upload**, with an `XX / 1024 KB` size readout and **Save PNG** export.

---

## Watch, Health, Workouts & Backup

- **Unified watch card:** Start Scan / Reconnect when disconnected, and watch name, battery and Disconnect when paired. It reconnects in the background.
- **5 Watch Alarms & Phone Media Remote:** configure up to 5 independent alarms (`0xAB`), **DND**, **Drink Water**, **Sedentary Alert**, **Find Watch/Phone**, and control phone media (Play/Pause, Next, Previous).
- **Per-app notification filter:** choose exactly which installed apps forward notifications to the watch (`0xC5`).
- **Morning Readiness, Sleep Goal & Hydration:** daily **Readiness Score (`0–100`)**, **Hydration (`0/8 glasses`)** tracker on Summary, configurable **Sleep Goal (`4–12h`)** with surplus/debt, **GPX** workout export, **Saved Places (`Home / Work / Gym`)** on Navigate, and one-tap **Full `.zip` Backup & Restore** in Settings.

---

## Privacy

No account, no ads, no tracking, and no D Wear servers. Your health data lives in a local Room database on your phone. The only network requests are map search and routing, which go to free OpenStreetMap services (Nominatim and OSRM) without an API key.

---

## Reverse-Engineered BLE Protocol (`DIZO Watch R Talk Go`)

| Service / Characteristic | Opcode | Purpose |
|---|---|---|
| `000055ff` (`33f1` / `33f2`) | `0xA1`, `0xA2`, `0xF9` | Real-time HR, battery, device info & capability bitmap |
| `000055ff` (`33f1` / `33f2`) | `0xB1`, `0xB2`, `0xF7`, `0x34` | Hourly steps, 24h HR history & 24h SpO2 history |
| `000055ff` + `000056ff` (`34f2`) | `0x31`, `0x32` | Sleep session headers & sleep stage packets |
| `000055ff` (`33f1`) | `0x44` | Stress, fatigue & mood telemetry + on-demand scan |
| `000055ff` (`33f1`) | `0xFD` | 15 sport workout start/stop & live 14-byte telemetry |
| `000055ff` (`33f1`) | `0xC5` | Chunked UTF-16BE notifications & turn-by-turn alerts |
| `000055ff` + `000056ff` (`34f1`) | `0x26`, `0x27` | `360×360` RLE watch face & mini-map dial upload (`4 KiB` block-acked) |

> **Safety guardrail:** firmware OTA (`00006287`) and factory reset (`0xAD`) commands are intentionally excluded so the app can't brick your watch.

---

## Technical Architecture

| Layer | Implementation |
|---|---|
| **UI** | Jetpack Compose, Material 3, Navigation Compose |
| **State & DI** | ViewModel, Kotlin `StateFlow`, Dagger Hilt |
| **Local storage** | Room Database v2 (`heart_rate`, `steps`, `sleep`, `spo2`, `workouts`, `breath_sessions`, `stress_records`, `devices`) |
| **BLE stack** | Serialized `BluetoothGatt` command queue, foreground `BleConnectionService` and `OpenWearNotificationListener` |
| **Maps & routing** | `osmdroid` (`6.1.18`), Nominatim geocoding, OSRM turn-by-turn API |
| **Watch face engine** | On-device `Canvas` → RGB565 → Row-RLE `.bin` builder with CRC32 |
| **CI / CD** | GitHub Actions signed builds published to `latest-dev` |

### Verified hardware

| Device | Verified firmware | Display | Status |
|---|---|---|---|
| **DIZO Watch R Talk Go** | `RH304V001797` | `360×360` AMOLED (`1 MiB` dial limit) | Fully supported |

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

<sub>D Wear is an independent open-source project and is not affiliated with DIZO.</sub>
