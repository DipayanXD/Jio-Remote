# Jio Remote

[![Release](https://img.shields.io/github/v/release/DipayanXD/Jio-Remote?include_prereleases)](https://github.com/DipayanXD/Jio-Remote/releases/latest)
[![License](https://img.shields.io/github/license/DipayanXD/Jio-Remote)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF)](build.gradle.kts)

**Jio Remote** is an open-source, native Android remote control app for JioAirFiber Set-Top Boxes with authorized wireless TCP ADB enabled. Built with Kotlin, Jetpack Compose, and Material 3, your phone communicates **directly with the STB over TCP port `5555`** — no Windows bridge, relay server, root, Shizuku, or firmware modification required.

> **Disclaimer:** Jio Remote is an independent, community-built open-source utility and is **not** affiliated with, endorsed by, or sponsored by Reliance Jio. It does **not** enable ADB on a locked box or bypass STB authorization prompts — you must have authorized wireless ADB enabled on your own hardware.

---

## Screenshots

| Clickpad (Light) | Touchpad (Light) | Apps Sheet |
| :---: | :---: | :---: |
| <img src="screenshots/clickpad-light.png" width="230" alt="Clickpad remote layout in light theme" /> | <img src="screenshots/touchpad-light.png" width="230" alt="Touchpad remote layout in light theme" /> | <img src="screenshots/apps-light.png" width="230" alt="4-column Apps launcher sheet" /> |

<p align="center">
  <img src="screenshots/launcher-icon.png" width="72" alt="Jio Remote launcher icon" />
</p>

*Both **Dark** and **Light** themes are supported. Screenshots were captured on an Android phone with status bar icons cropped out.*

---

## Features

- **Direct phone-to-STB TCP ADB**: Uses [`dev.mobile:dadb:2.0.0`](https://github.com/mobile-dev-inc/dadb) (Apache-2.0) to perform the ADB `CNXN`/`AUTH` handshake and send shell-v2 commands directly from your phone.
- **Two interchangeable layouts**:
  - **Clickpad**: Apple TV-style circular directional ring (15% outer ring with 4 directional dots, 70% center select disc with tap/swipe gestures), wide Back and Home keys, stacked Play/Pause and Apps keys, and a vertical volume rocker.
  - **Touchpad**: Large rounded gesture surface with tap/swipe navigation, two rows of media/navigation keys (Back, Home, Play/Pause, Apps, Previous, Next), and a horizontal volume rocker.
  - Both modes share identical stage dimensions for smooth switching without shifting chrome.
- **Dark & Light themes**: Persisted across restarts alongside your chosen layout via Preferences DataStore.
- **Haptics & responsive sizing**: Physical-style press feedback, 48 dp+ touch targets, edge-to-edge inset handling, and a compact layout for shorter screens (`< 740.dp`).
- **Power confirmation**: Prompts before sending `KEYCODE_POWER` so accidental taps don't put the box to sleep.
- **TV App Launcher**: Queries `LEANBACK_LAUNCHER` activities directly from the STB into a 4-column grid, resolves icons locally when matching packages exist on the phone, uses clean category pictograms otherwise, and filters out internal system components.
- **Honest discovery (no background scanning)**:
  - Passive mDNS (`NsdManager`) search for `_adb._tcp` when **Your devices** opens or when you tap **Scan Again** — never opens an ADB session during scanning.
  - Optional, explicitly confirmed **one-time TCP `5555` probe** scoped strictly to the phone's current private IPv4 `/24` when mDNS returns nothing.
  - Manual IPv4/port entry fallback in Settings.
- **Saved devices & reliability**:
  - Saved device list with rename, forget, and tap-to-reconnect actions.
  - Reads the real STB name (`device_name`, `net.hostname`, `ro.product.model`) over ADB.
  - Bounded reconnect (immediate, `1 s`, `2 s`, `4 s` — 4 attempts total), 8-second stalled-command watchdog, serialized command lane + mutex, and an `ON_RESUME` health check (`echo JIO_REMOTE_ALIVE`).
- **Encrypted app-local identity**: Generates its own RSA-2048 ADB key (`JioRemote@Android`) encrypted with AES-256-GCM via a non-exportable Android Keystore wrapping key under `noBackupFilesDir`. Never imports desktop ADB keys, and backups are disabled.

---

## Supported Devices

| Platform | Compatibility |
| --- | --- |
| **Controller phone/tablet** | Android **8.0+ (API 26)**, compiled & targeted for **API 35**. Tested on physical OnePlus CPH2691 hardware (prior dev/polish runs). |
| **Verified STB hardware** | **Reliance JioAirFiber STB `JMSC200A` v1 (`4KOTTSTB` / `MSTB`)**, Android TV 11 (API 30), JioOS `25.1.9`, with authorized wireless TCP ADB enabled on port `5555`. |
| **Other Jio STB / Android TV models** | **Not yet verified.** Any Android TV / set-top box exposing legacy plain TCP ADB (`port 5555`) *may* work, but compatibility is not guaranteed. |

Android TV Remote v2 (`ports 6466/6467`) and Android TLS wireless-debugging pairing (`_adb-tls-connect._tcp`) are **not** supported.

---

## Installation

1. Download the latest signed release APK (`Jio-Remote-v0.3.0.apk`) from the [Latest GitHub Release](https://github.com/DipayanXD/Jio-Remote/releases/latest).
2. Verify the SHA-256 checksum listed in the release notes (optional but recommended).
3. Install the APK on your Android phone (enable *Install unknown apps* if prompted).

> **Upgrading from a personal debug build?** The official GitHub Release APK is signed with a dedicated release certificate, so Android will reject an in-place upgrade over a debug-signed install. Uninstall the debug build first, install the release APK, and re-approve `JioRemote@Android` once on the TV.

---

## Connection & Setup

1. Ensure **authorized wireless TCP ADB** (port `5555`) is already active on your STB.
2. Connect your STB to your **phone's Wi-Fi hotspot** (recommended) or the same trusted private LAN.
3. Open **Jio Remote** and tap **Connect to STB** (or the top device selector) to open **Your devices**.
   - One passive mDNS scan runs automatically when the sheet opens. Tap **Scan Again** to repeat.
   - If mDNS returns nothing, confirm the optional **Probe `<subnet>/24`** dialog to scan TCP port `5555` on your phone's active Wi-Fi/hotspot subnet.
   - Alternatively, tap **Connect by IP address** to enter your STB's IPv4 address and port manually (default `5555`).
4. Watch the TV screen and approve the new **`JioRemote@Android`** RSA debugging prompt (use the physical remote if needed; Android may display a fingerprint instead of the name).
5. The status dot turns **green (`Connected`)** only after both the ADB handshake and a shell echo succeed.

---

## Required Permissions

| Permission | Why it is needed |
| --- | --- |
| `android.permission.INTERNET` | Opens direct TCP sockets to the STB's ADB daemon and performs optional user-confirmed hotspot TCP probes. |
| `android.permission.CHANGE_WIFI_MULTICAST_STATE` | Acquires a short-lived `MulticastLock` during passive mDNS discovery so Android delivers `_adb._tcp` responses. |

Package `<queries>` entries declare `LAUNCHER` and `LEANBACK_LAUNCHER` solely so `InstalledAppIcon` can render icons for TV apps that are also installed on your phone.

No root, no Shizuku, no accessibility service, no location permission, no background service, no telemetry, and no cloud servers.

---

## Troubleshooting

- **TCP connection fails immediately**: Confirm the phone and STB share the same hotspot/LAN, verify the STB's current IP address (DHCP leases can drift after reconnects), and verify TCP ADB on port `5555` is still enabled. Jio Remote cannot turn on a disabled ADB daemon remotely.
- **TCP reachable, but ADB times out or fails**: Look at the TV for an unapproved RSA debugging dialog. Desktop ADB authorization does **not** carry over to this app.
- **mDNS finds nothing**: Phone-hosted hotspots sometimes drop multicast packets. Use the confirmed `/24` **Probe** button or **Connect by IP address**.
- **Keys tap cleanly but a TV app ignores media/volume keys**: Shell exit `0` confirms `input keyevent` was accepted by Android; individual TV apps decide how to handle media and volume events.
- **Reinstalling or clearing app data**: Wiping app storage removes the encrypted identity (`adb-identity-v1.enc`) and requires re-approving `JioRemote@Android` on the TV.
- **Lost connection after standby**: Putting the STB to sleep with **Power** may drop its Wi-Fi link; use the physical remote to wake it.

---

## Known Limitations

- **Keyboard / text input** is not implemented yet (the icon in the Apps sheet is visibly disabled).
- **15-second seek buttons** in Touchpad mode are intentionally disabled because JioOS `25.1.9` does not expose reliable seek keycodes.
- **No Android TV Remote v2** support (`com.google.android.tv.remote.service` is absent on stock JioOS `25.1.9`; ports `6466`/`6467` are closed).
- **No TLS wireless-debugging pairing** (`_adb-tls-connect._tcp` entries are counted for diagnostics but not offered as connectable).
- **No DHCP auto-tracking**: Bounded reconnect retries the last verified IP; if the STB's IP changes, re-scan or probe from **Your devices**.
- **Target SDK 35**: Upgrading to target API 37 (Android 17) will require implementing the `ACCESS_LOCAL_NETWORK` runtime permission.
- **No R8 shrinking yet**: Release builds keep `isMinifyEnabled = false` and `isShrinkResources = false` until shrunk bytecode (`dadb` / Okio / JCA) is verified end-to-end on live STB hardware.

---

## Build From Source

Prerequisites: **JDK 21**, **Android SDK Platform `35`**, and **Build Tools `35.0.0`**.

1. Clone the repository:
   ```bash
   git clone https://github.com/DipayanXD/Jio-Remote.git
   cd Jio-Remote
   ```
2. Create an untracked `local.properties`:
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
3. Build, test, and lint:
   ```bash
   ./gradlew :remote-core:test :app:lintDebug :app:assembleDebug
   ```
   (Use `.\gradlew.bat` on Windows.)

### Signed Release Builds

Copy `keystore.properties.example` to `keystore.properties` (gitignored) — or export `JIO_REMOTE_STORE_FILE`, `JIO_REMOTE_STORE_PASSWORD`, `JIO_REMOTE_KEY_ALIAS`, and `JIO_REMOTE_KEY_PASSWORD` — then run:

```bash
./gradlew :app:assembleRelease
```

The signed APK is written to `app/build/outputs/apk/release/app-release.apk`. **Keep your keystore outside Git and backed up securely** so future releases can upgrade seamlessly.

---

## Project Structure

```text
Jio-Remote/
├── app/                      # Android app module (Compose UI, DataStore, Keystore, NsdManager)
├── remote-core/              # Pure Kotlin core (AdbRemoteBackend, models, discovery, unit tests)
├── docs/                     # Sanitized engineering, discovery, and UI polish reports
├── gradle/                   # Gradle 8.11.1 wrapper (SHA-256 verified)
├── licenses/                 # Third-party license texts
├── screenshots/              # Privacy-safe UI screenshots and launcher icon
├── CHANGELOG.md
├── CONTRIBUTING.md
├── LICENSE                   # Apache License 2.0
├── SECURITY.md
├── THIRD_PARTY_NOTICES.md
├── keystore.properties.example
├── build.gradle.kts
├── settings.gradle.kts
├── gradlew
└── gradlew.bat
```

Additional documentation:
- [Implementation report](docs/implementation-report.md)
- [Phase 4 discovery & protocol matrix report](docs/discovery-report.md)
- [UI polish report](docs/ui-polish-report.md)
- [Changelog](CHANGELOG.md)
- [Contributing](CONTRIBUTING.md)
- [Security policy](SECURITY.md)
- [Third-party notices](THIRD_PARTY_NOTICES.md)

---

## License & Credits

Licensed under the **Apache License 2.0** — see [LICENSE](LICENSE).

Key open-source dependencies (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [`licenses/dadb-Apache-2.0.txt`](licenses/dadb-Apache-2.0.txt)):
- [`dev.mobile:dadb`](https://github.com/mobile-dev-inc/dadb) (`2.0.0`, Apache-2.0) — direct Kotlin/JVM ADB protocol client
- AndroidX, Jetpack Compose, and Material 3 (Apache-2.0)
- Kotlin and `kotlinx.coroutines` (Apache-2.0)
- Okio (Apache-2.0)
