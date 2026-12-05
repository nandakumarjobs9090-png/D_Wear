<div align="center">

<img src="docs/d_wear_logo.png" alt="D Wear Logo" width="140" />

# D Wear

**A modern, open-source Android companion app built to bring discontinued smartwatches back to life.**

[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-00BFA5?style=for-the-badge&logo=android&logoColor=white)](https://github.com/nandakumarjobs9090-png/D_Wear)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![BLE](https://img.shields.io/badge/Bluetooth-BLE%20GATT-0082FC?style=for-the-badge&logo=bluetooth&logoColor=white)](https://github.com/nandakumarjobs9090-png/D_Wear)
[![Latest Release](https://img.shields.io/github/v/release/nandakumarjobs9090-png/D_Wear?include_prereleases&label=Latest%20APK&color=00D4FF&style=for-the-badge)](https://github.com/nandakumarjobs9090-png/D_Wear/releases/tag/latest-dev)

</div>

---

## Why D Wear Exists

When smartwatch brands discontinue their official companion apps or pull them from app stores, perfectly good hardware is left stranded without time sync, notifications, health tracking, or custom watch faces.

**D Wear** was built from the ground up via Bluetooth Low Energy (BLE) packet reverse engineering to rescue the **DIZO Watch R Talk Go** (`RH304V001797`) — giving a watch that no longer had any official support app a fast, private, ad-free, 100% local companion app with **no accounts, no cloud servers, and no tracking**.

---

## Key Features

### Health & Activity Sync
- **Daily Activity:** Automatic sync of hourly step counts, total steps, calories burned, and distance traveled.
- **Sleep Tracking:** Deep sleep, light sleep, awake intervals, and sleep session timelines.
- **24-Hour Heart Rate & SpO2:** Continuous 24-hour heart rate history, daily min/max/avg summary, and blood oxygen (`SpO2`) tracking.
- **Weather Push:** Syncs current conditions and multi-day weather forecasts directly to the watch.
- **Auto Sync:** Synchronizes watch time, 12/24h format, metric/imperial units, user profile, and live battery level on connect.

### Live Health & Workouts
- **On-Demand Measurements:** Start/stop live **Heart Rate** and **SpO2** readings directly from the app with real-time watch telemetry.
- **Watch Workouts:** Trigger and monitor live workout sessions from your phone with real-time duration, heart rate, steps, and calorie updates.
- **Data Export:** Export your local health history anytime to **CSV** or **JSON** with one tap.

### Watch Face Studio (`360×360`)
A complete on-device watch face compiler that generates native RGB565 + row-RLE `.bin` dials with CRC32 verification and uploads them over BLE:
- **Watch Face Store:** Curated digital designs with live watch data (Time, Date, Steps, Heart Rate, Battery %):
  - *Metal 157 (Retro LCD)* — brushed gunmetal bezel, hex mesh, 7-segment cyan LCD digits, and fuel-gauge battery bar
  - *Super Terminal* — OLED black monospace terminal HUD with live telemetry
  - *Steampunk Brass* — layered bronze/gold gears, rivets, and LED meter window
  - *Gani 13 Tactical* — pixel world-map tactical HUD with crisp data boxes
  - *V2 Digital Amber* — warm radial military display with serif digits
- **Animated Watch Faces:** *Static Power*, *Neon Pulse*, *Radar Sweep*, *Starfield*, and *Ocean Wave* — automatically frame-capped to fit safely under the watch's 1 MiB dial limit.
- **Custom Photo & GIF Editor:** Turn any picture or animated GIF from your phone into a live watch face:
  - Drag-to-pan & zoom (`1.0× – 3.0×`), `90°` rotation, background dim & vignette
  - Color filters (*Original*, *B&W*, *Vivid*, *Warm*, *Cool*)
  - Clock position (*Top*, *Center*, *Bottom*), digit styles (*Bold*, *Terminal*, *Classic*, *7-Seg LCD*), and individual widget toggles (*Date*, *Steps*, *HR*, *Battery*, *Ticks*)
  - Adjustable GIF playback speed (`80–450 ms/frame`)

### Smart Companion & Diagnostics
- **App Notifications:** Real-time notification forwarding over BLE (`0xC5` UTF-16BE chunked) for calls, messages, WhatsApp, Instagram, Email, Telegram, and more.
- **Find Watch & Find Phone:** Ring/vibrate your watch from the app, or trigger a phone ringtone + vibration from your watch.
- **Reminders & Controls:** Configurable Alarms, Sedentary reminders, Drink Water reminders, and Do Not Disturb (DND) schedule.
- **BLE Packet Logger:** Built-in real-time GATT traffic inspector with one-tap **CSV log export** for debugging and protocol research.
- **In-App OTA Updater:** Check for new GitHub Actions builds and install updates directly inside **Settings**.

---

## Architecture & Tech Stack

| Layer | Technology |
|---|---|
| **UI** | Jetpack Compose + Material 3 + Navigation Compose |
| **State & DI** | ViewModel + StateFlow + Hilt |
| **Persistence** | Room Database (local-only storage) |
| **BLE Stack** | Custom Android `BluetoothGatt` command queue (`000055ff` / `000056ff` UTE/GloryFit GATT channels) |
| **Dial Engine** | On-device Kotlin `Canvas` + RGB565 packer + Row-RLE compressor + `CRC32` |
| **CI / CD** | GitHub Actions (`assembleDebug` + cached signing + `latest-dev` release) |

### Supported Device
| Device | Firmware Tested | Screen | Status |
|---|---|---|---|
| **DIZO Watch R Talk Go** | `RH304V001797` | `360×360` AMOLED | Fully Supported |

---

## Download & Installation

1. Go to the [**Latest Release (`latest-dev`)**](https://github.com/nandakumarjobs9090-png/D_Wear/releases/tag/latest-dev) page.
2. Download `app-debug.apk` and install it on your Android phone (Android 8.0+).
3. Grant **Bluetooth / Nearby Devices**, **Location** (for BLE scan & weather), and **Notification Access** when prompted.
4. Connect to your **DIZO Watch R Talk Go** from the **Device** tab — future updates can be installed directly from **Settings → Check for Updates**.

---

## Building from Source

```bash
git clone https://github.com/nandakumarjobs9090-png/D_Wear.git
cd D_Wear
./gradlew assembleDebug
```

The compiled APK will be output to:
`app/build/outputs/apk/debug/app-debug.apk`
