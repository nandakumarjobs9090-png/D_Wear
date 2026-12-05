# Security Policy

## Supported Versions

| Version | Supported |
|---|---|
| `main` (latest) | Yes |

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub Issues.**

If you discover a security or privacy issue in **D Wear**, please contact the repository maintainer privately via GitHub with:

1. A description of the vulnerability.
2. Steps to reproduce it.
3. Potential impact.

## Scope

D Wear communicates directly with personal health wearables over Bluetooth Low Energy (BLE) and stores data locally on-device. Security-relevant areas include:

- BLE communication integrity and watch command safety (never sending destructive/DFU commands unintentionally)
- Local health data storage and export handling
- Android permissions handling (Bluetooth, Location, Notification Access)
