# Contributing to D Wear

Thank you for your interest in contributing to **D Wear**! Contributions are welcome—from bug fixes and Watch Face Studio presets to new smartwatch protocol support.

---

## Reporting Bugs

1. Check [Issues](https://github.com/nandakumarjobs9090-png/D_Wear/issues) first to see if the issue is already tracked.
2. Open a new issue with:
   - Phone model and Android version.
   - Watch model and firmware version (if known).
   - Steps to reproduce.
   - **BLE CSV packet log** exported from D Wear's Developer Debug screen (if Bluetooth-related).

---

## Proposing Features or New Watches

Open an issue describing:
- The feature or smartwatch model you want to support.
- Any BLE service/characteristic UUIDs or packet logs you have captured.

---

## Submitting Pull Requests

1. Fork the repository and create a branch from `main`:
   ```bash
   git checkout -b feature/your-feature-name
   ```
2. Verify the Android build compiles cleanly:
   ```powershell
   .\gradlew.bat clean assembleDebug
   ```
3. Open a Pull Request against `main` with a clear summary of your changes.

---

## Code Style

- Follow standard Kotlin and Jetpack Compose conventions.
- Keep BLE GATT operations queued cleanly through `BleManager`.
- Use `@HiltViewModel` for ViewModels and Room for local-only persistence.
