# qBitDash Changelog

## v1.5.6 (2026-12-07)
**Version Code:** 36 | **APK:** `qBitDash-v1.5.6-universal.apk`
**SHA-256:** `9d7dbea356537e05b98db57c745cad9d3dcdfb55457a8e1f89f6ad4734a340e8`

### Security & Improvements
- **Encrypted On-Device Password Storage:** Saved PC WebUI passwords and custom auth header values are now encrypted on-device using Android Keystore (AES-256-GCM) before being stored in DataStore, with automatic startup migration of any previously saved plaintext passwords.

## v1.5.5 (2026-12-07)
**Version Code:** 35 | **APK:** `qBitDash-v1.5.5-universal.apk`

### Improvements
- **More Realistic Demo Speed Simulation:** Replaced the smooth sine-wave speed generator in Demo Mode with organic mean-reverting swarm fluctuations, independent upload/download dynamics, peer choke dips/bursts, and realistic speed-cap oscillation.

## v1.5.4 (2026-12-07)
**Version Code:** 34 | **APK:** `qBitDash-v1.5.4-universal.apk`

### Fixes
- **PCs Tab Graph Visibility with 1 Device:** Fixed an issue where removing all paired computers and adding a single new device caused the Fleet Overview card and live speed graph under the **PCs** tab to stay hidden. The overview card and graph now display whenever at least 1 PC is paired (`servers.isNotEmpty()`), showing *"PC Fleet Overview"* for 1 PC and *"Combined Multi-PC Fleet Overview"* for 2+ PCs.
