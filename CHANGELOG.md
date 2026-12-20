# qBitDash Changelog

## v1.5.12 (2026-12-20)
**Version Code:** 42 | **APK:** `qBitDash-v1.5.12-universal.apk`
**SHA-256:** `a43b0d2be5132d1e71497edc16ad27136dddcddfe6b8b7bb13871956b7ca9d6b`

### Improvements
- **Major Performance Overhaul:**
  - Cached Android Keystore keys, decrypted server credentials, and settings snapshots in memory to eliminate repeated hardware Keystore IPC and JSON re-parsing on every poll tick.
  - Added instant optimistic UI updates for torrent actions (Pause, Resume, Force Start, Delete, Alt Speed, limits, categories, tags, rename, move, and behavior flags).
  - Switched multi-PC fleet overview polling to differential sync with a shared HTTP connection pool and avoided redundant back-to-back active server polling.
  - Parallelized all 5 Torrent Inspector endpoints and switched live inspector polling to update only the active tab.
  - Offloaded torrent filtering, sorting, and single-pass status group counting onto background threads, with `@Immutable`/`@Stable` model annotations, `LazyColumn` slot reuse, and flattened card layouts for smoother scrolling.
  - Reused `Canvas` `Path` buffers and cached dash effects in live speed graphs, downsampled large piece maps, and replaced slow `String.format` / `SimpleDateFormat` allocations with fast arithmetic and cached formatters.
  - Added ART baseline profile installation (`profileinstaller`) and unlocked broader R8 optimization.

## v1.5.11 (2026-12-13)
**Version Code:** 41 | **APK:** `qBitDash-v1.5.11-universal.apk`
**SHA-256:** `11d313801ba2b8c5844894fb2df5752602a6b4942447000d06c8ed5a85ce4646`

### Improvements
- **Exponential Connection Retry Backoff:** After 3 consecutive connection or authentication failures, both foreground and background polling now back off exponentially (`30s → 1m → 2m → 4m → 5m` max) to prevent triggering qBittorrent's WebUI IP ban during outages or credential errors, resetting immediately on reconnection.

## v1.5.10 (2026-12-08)
**Version Code:** 40 | **APK:** `qBitDash-v1.5.10-universal.apk`
**SHA-256:** `371d59cc25dc32258993744c4a81f06656d7256bc92afdc2e02a9b5b6ec85db4`

### New Features & Improvements
- **Scroll-to-Top Button:** Added a floating scroll-to-top (`↑`) button above the Add button on the Torrents screen that appears automatically after scrolling down.
- **Scroll-Locked Torrent Swipe Gestures:** Disabled horizontal swipe-to-pause/delete gestures while the torrent list is actively scrolling (plus a `220ms` settle cooldown and `65%` drag threshold) so fast scrolling through long torrent lists won't accidentally trigger actions.

## v1.5.9 (2026-12-08)
**Version Code:** 39 | **APK:** `qBitDash-v1.5.9-universal.apk`
**SHA-256:** `02504e3867d7e9b39a4a092849117d3caec3eef34ec0c528c68e7766be1f5f7d`

### Changes
- **Removed Daily & Rolling Transfer Totals:** Removed the client-side Daily (`00:00`) and rolling window (`3h`/`6h`/`12h`/`24h`) transfer total counters, as qBittorrent's WebUI API does not provide native time-bucketed transfer history without protocol-overhead and partial-sync artifacts. Native **Session Upload & Download Totals** remain available.

## v1.5.8 (2026-12-08)
**Version Code:** 38 | **APK:** `qBitDash-v1.5.8-universal.apk`
**SHA-256:** `385569a88edd30684359b718e8b121ce9c9b98fda079d3c0a7cd8f569cd401d3`

### Fixes
- **Accurate Payload-Only Daily & Rolling Transfer Totals:** Switched the Today (`00:00`) and rolling window (`3h`/`6h`/`12h`/`24h`) counters from raw `alltime_dl` / `alltime_ul` socket totals to actual per-torrent payload deltas, preventing BitTorrent TCP/uTP ACK and DHT protocol overhead while seeding from counting as downloaded MiB when nothing is downloading.

## v1.5.7 (2026-12-07)
**Version Code:** 37 | **APK:** `qBitDash-v1.5.7-universal.apk`
**SHA-256:** `d51b1e008499f1eb27faadc7aac94d858b16b9682395050f1214de91abbc2bf6`

### New Features & Improvements
- **Collapsible Settings Search Bar:** Added a search toggle icon next to the help (`?`) icon in App Settings so the search bar starts hidden and expands on tap, matching the Torrents tab.
- **Notification Priority Option:** Added a **Priority Notification** toggle under **Background Service & Live Speed Tray** to choose between a minimized low-priority tray notification or a silent priority notification kept near the top of the shade and status bar.
- **Daily (Since 00:00) & Rolling Window Transfer Totals:** Added toggles in **Advanced Card Telemetry & Graph** to display today's upload/download since midnight (`00:00`) and/or a configurable rolling window (`3h`, `6h`, `12h`, or `24h`) tracked from qBittorrent's lifetime transfer counters.
- **Setup Wizard Typography Polish:** Matched the Method B instructions font and contrast to Method A while keeping it collapsed by default.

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
