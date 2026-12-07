# qBitDash Changelog

## v1.5.4 (2026-12-07)
**Version Code:** 34 | **APK:** `qBitDash-v1.5.4-universal.apk`

### Fixes
- **PCs Tab Graph Visibility with 1 Device:** Fixed an issue where removing all paired computers and adding a single new device caused the Fleet Overview card and live speed graph under the **PCs** tab to stay hidden. The overview card and graph now display whenever at least 1 PC is paired (`servers.isNotEmpty()`), showing *"PC Fleet Overview"* for 1 PC and *"Combined Multi-PC Fleet Overview"* for 2+ PCs.

### Repository & Release Packaging
- Synced the clean GitHub `upload/` directory and `upload-release-apk/qBitDash-v1.5.4-universal.apk`.
- Updated `README.md` ADB install command to reference `qBitDash-v1.5.4-universal.apk`.
