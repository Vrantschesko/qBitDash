# qBitDash — Remote qBittorrent Dashboard for Android

**qBitDash** turns any **Android phone or tablet (Android 8.0–15+)** into a full desktop-grade control center for your PC's qBittorrent client; complete with a guided in-app setup wizard, multi-PC fleet overview, 1-tap Magnet & `.torrent` link handling, a persistent live `↓ DL / ↑ UL` transfer speed notification tray, interactive expandable & fullscreen speed graphs, automatic PC-offline alerts, and remote editing of qBittorrent preferences.

> [!WARNING]
> **This project is vibecoded.** The code was written almost entirely by AI coding assistants, with me directing, testing and fixing things along the way, not by an experienced Android developer. It works well for me day to day, but it has not had a professional code or security review. Expect rough edges, and use it at your own risk. Bug reports, feature requests and pull requests are welcome.

---
## Screenshots

<table align="center">
  <tr>
    <td align="center"><img src="screenshots/dashboard.jpg" width="280" alt="Torrent dashboard with live speed graph"><br><b>Dashboard</b></td>
    <td align="center"><img src="screenshots/psc.jpg" width="280" alt="Multi-PC fleet overview"><br><b>Multi-PC overview</b></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/inspector.jpg" width="280" alt="Torrent inspector"><br><b>Torrent inspector</b></td>
    <td align="center"><img src="screenshots/settings.jpg" width="280" alt="App settings"><br><b>Settings</b></td>
  </tr>
</table>

## Key Features

- **Guided 4-Step Setup & Live 5-Stage Connection Diagnostics**: Walks you through enabling qBittorrent WebUI, allowing Windows Firewall, finding your PC IP, and testing reachability + authentication with actionable fix hints.
- **Multi-Computer Fleet Hub (`PCs` Tab)**: Pair as many computers, laptops, NAS boxes, or seedboxes as you like. View all paired PCs in one live list with a combined multi-PC speed graph, online status, ping latency, live `↓ DL / ↑ UL` speeds, active torrent counts, and free drive space — then tap any computer for full lifetime stats and `libtorrent`/`Qt` build info.
- **Interactive Speed Graphs**: Tap any speed graph to expand it (or rotate sideways for true fullscreen landscape mode). Includes persistent 300-sample history (collected in the background too), qBittorrent-style Y-axis scale, optional stock-style latest speed badges, Peak/Average stats, custom Upload/Download color picker, and adjustable length/height/thickness.
- **Interactive Demo PC Mode**: Test-drive live speed graphs, notification tray speeds, file priority controls, search, RSS, and settings before connecting a PC.
- **Native Magnet Link & `.torrent` Handler**: Tap any `magnet:?` link or `.torrent` file in Chrome, Brave, Firefox, or Android's Share Sheet to choose save path, category, tags, sequential mode, or paused start directly on your PC.
- **Persistent Live Speed Notification Tray (Android 8.0–15+ Ready)**: Runs a foreground service (using Android 14/15 `specialUse` on modern devices with automatic fallback on Android 8–13) displaying live `↓ Download • ↑ Upload` speeds, active torrent counts, free PC disk space, session totals, and quick `Pause/Resume All`, `Alt Speed`, and `Stop Monitor` buttons — and automatically restores itself if accidentally swiped away until explicitly stopped.
- **Smart Alerts**: Optional notifications when your PC/qBittorrent goes offline (with configurable retry threshold), when it reconnects, when a torrent finishes or errors, or when PC disk space runs low, with Quiet Hours support.
- **Automatic Home Wi-Fi → Remote/Tailscale Failover**: Configure both your local LAN IP (`192.168.x.x`) and a Tailscale/remote fallback URL (`http://100.x.y.z:8080`) in one profile — qBitDash switches seamlessly when you leave home.
- **qBittorrent v4.x & v5.x Dual Compatibility**: Automatically supports both legacy `pause`/`resume` and qBittorrent 5.0+ `stop`/`start` WebAPI v2.11+ endpoints, plus automatic `Referer`/`Origin` CSRF headers and optional self-signed LAN SSL trust.
- **5-Tab Live-Updating Torrent Inspector**:
  1. **Overview**: Pause/Resume, Force Start, Recheck, Reannounce, Queue Priority, Rename, Move PC Folder, Per-torrent Speed & Ratio/Time Limits, Sequential, First/Last Piece Priority, Super Seeding, Auto TMM, Category & Tags.
  2. **Files**: Inspect individual file progress and set per-file priority (`Skip`, `Normal`, `High`, `Maximum`).
  3. **Trackers**: View tracker status, seeds/peers/leeches, add new tracker URLs, or remove trackers.
  4. **Peers**: Live-updating connected peers with persistent sorting (`Down Speed`, `Up Speed`, `Most Downloaded`, `Most Uploaded`), total transferred bytes, manual `IP:Port` connect, and ban controls.
  5. **Piece Map & Properties**: Visual piece bitmap canvas + piece size, wasted data, connections, and hashes.
- **Remote Search Plugins, RSS Feeds & Searchable Timestamped PC Logs**: Trigger remote qBittorrent search plugins, manage RSS feeds/articles, and search live PC execution logs by message, level, or timestamp.
- **Searchable Settings + Full Remote PC qBittorrent Config Editor**: Customize every detail (Material You dynamic colors on Android 12+, Pure `#000000` AMOLED black mode, dual speeds like `MiB/s (Mbps)`, custom Normal/Alt speed emojis, session upload/download totals, comma-separated multi-keyword search, persistent sort/filter bars, swipe gestures, JSON export/import) and edit your PC's desktop qBittorrent settings (`/api/v2/app/preferences`) remotely.

---

## Step-by-Step PC Setup

### Part 1: Enable Remote Control in qBittorrent on Your PC (2 Minutes)

1. Open **qBittorrent** on your PC and go to **Tools → Options** (or press `Alt + O`).
2. Select the **Web UI** tab on the left.
3. Check **Web User Interface (Remote control)**:
   - **IP Address**: `*` (leave as default)
   - **Port**: `8080` (or your preferred port)
4. Under **Authentication**:
   - Enter a **Username** (e.g., `admin`).
   - Enter a strong **Password**. *(Important: On qBittorrent 4.6.1+ and 5.0+, until you type your own password here, qBittorrent uses a random temporary password printed in `View → Execution Log`.)*
5. Click **Apply** and **OK**.

### Part 2: Allow Windows Firewall & Find Your PC's IP

1. Open **PowerShell as Administrator** on your Windows PC and run this command once so Windows Firewall lets your phone connect to port `8080`:
   ```powershell
   New-NetFirewallRule -DisplayName "qBittorrent WebUI" -Direction Inbound -LocalPort 8080 -Protocol TCP -Action Allow
   ```
2. Find your PC's local IP address by running:
   ```powershell
   ipconfig
   ```
   Look for **IPv4 Address** under your Wi-Fi or Ethernet adapter (for example, `192.168.1.50`).

### Part 3 (Optional): Control Your PC From Anywhere Over 5G / Away From Home

To control your PC safely outside your home Wi-Fi **without** opening ports on your router:
1. Install **[Tailscale](https://tailscale.com)** on your PC and install the **Tailscale** app from Google Play on your Android phone.
2. Sign in with the same account on both devices.
3. Copy your PC's `100.x.y.z` Tailscale IP address.
4. In qBitDash's connection screen, keep your LAN IP (`192.168.1.50`) as **Host** and enter `http://100.x.y.z:8080` in **Advanced Connection Options → Remote / Tailscale Fallback URL**. qBitDash will use fast local Wi-Fi at home and automatically fail over to Tailscale when you're away.

---

## Installing on Any Android Phone or Tablet (Android 8.0+)

### Option A: Download from Releases (Easiest)
1. Download the latest APK from the **Releases** page on GitHub.
2. Tap the downloaded APK in your phone's **Files** app and tap **Install** (allow "Install unknown apps" if prompted once).

### Option B: Install Over USB / ADB
1. On your phone, enable **Settings → About phone → tap Build number 7 times**, then enable **Developer options → USB debugging**.
2. Connect your phone via USB and run:
   ```bash
   adb install -r qBitDash-v1.5.10-universal.apk
   ```

### Recommended Android Settings for 24/7 Live Tray Speeds
1. During Step 4 of qBitDash's Setup Wizard, tap **Allow** when Android asks for Notification permission (Android 13+).
2. For uninterrupted 24/7 background tray speeds without Adaptive Battery or OEM battery savers pausing background polls, open **qBitDash → Settings → Background Service & Live Speed Tray → Allow Unrestricted Background Battery**.

---

## Building from Source

Requires **JDK 17** and the **Android SDK (API 35)**.

On Windows:
```powershell
.\gradlew.bat assembleRelease
```

On macOS / Linux:
```bash
./gradlew assembleRelease
```

To run unit tests:
```powershell
.\gradlew.bat testDebugUnitTest
```

> **Signing release builds:** By default, if `keystore.properties` is not present, `assembleRelease` falls back to debug signing so anyone can build out of the box. To sign with your own release keystore, copy `keystore.properties.example` to `keystore.properties` and fill in your keystore details.

---

## Disclaimers

### Legal use only
qBitDash is a remote control for your own qBittorrent client. It does not host, index, search for or provide any content. Only download and share files you have the right to, such as Linux distributions, open-source software, public-domain works or your own files. Downloading or sharing copyrighted material without permission is illegal in many countries and can lead to warnings, fines or legal action. You alone are responsible for what you download and share, and for following the laws where you live.

### Not affiliated with qBittorrent
This is an unofficial, independent project. It is not affiliated with, endorsed by or supported by the qBittorrent project or its developers. qBittorrent, Android, Google Play, Tailscale, Windows and all other product names are trademarks of their respective owners and are mentioned only to describe compatibility.

### Security
- **Your qBittorrent WebUI gives full control of your PC's torrent client**, including where files are saved. Always set a strong, unique WebUI password.
- **Don't expose the WebUI to the internet with router port forwarding.** For remote access, use a private VPN such as Tailscale, as described above.
- **Plain HTTP is not encrypted.** That's fine on your home Wi-Fi or over Tailscale, but your password could be read on other networks. Use HTTPS if you connect any other way.
- **The optional "trust self-signed certificate" setting turns off certificate checks** for that connection. Only enable it for your own PC on networks you trust.
- **Saved PC passwords (and custom auth headers) are encrypted on-device** using Android Keystore (AES-256-GCM) before being written to the app's private storage, with automatic migration of any previously saved passwords. The encryption key stays bound to your device and is not portable across Android backups. A manual settings export can still include plaintext passwords if you explicitly choose that option — keep export files private.

### Privacy
qBitDash has no ads, analytics, tracking or accounts. It only connects to the qBittorrent servers you add yourself. Your settings stay on your phone unless you export them.

### Battery and data use
The live speed notification polls your PC in the background. This uses some battery and, away from home, mobile data. You can change the polling rate or turn the service off in Settings.

### Sideloaded APK
The APK is not distributed through Google Play. Android will ask you to allow installing from unknown sources, and Play Protect may show a warning. Only download the APK from this repository's Releases page.

### No warranty
This software is provided "as is", without warranty of any kind, as stated in the MIT License. The author is not liable for any data loss, damage, legal consequences or other issues that come from using it.

---

## License

MIT License — see [LICENSE](LICENSE) for details.
