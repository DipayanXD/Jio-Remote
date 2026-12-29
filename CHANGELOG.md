# Changelog

All notable changes to **Jio Remote** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.3.0] — 2026-12-30 (First Public Release)

### Added
- **Dedicated Clickpad and Touchpad layouts**: Apple TV-style circular Clickpad (15% outer ring with 4 directional dots, 70% center select disc, vertical volume rocker) and rounded rectangular Touchpad with media transport row and horizontal volume rocker, sharing unified stage dimensions across mode switches.
- **Responsive compact mode**: Adaptive sizing for shorter phone viewports (`< 740.dp`) with enforced status bar and navigation bar insets.
- **Passive mDNS device discovery**: Searches `_adb._tcp` without opening ADB sessions or triggering authorization prompts; passively counts `_adb-tls-connect._tcp` and `_androidtvremote2._tcp` for accurate diagnostics.
- **Opt-in hotspot subnet probe**: Confirmed, one-time TCP port `5555` scan restricted to the phone's current private IPv4 `/24` (excluding cellular, VPN, loopback, point-to-point, and own addresses).
- **Saved device management**: Versioned Preferences DataStore persistence with one-time transactional migration, rename, forget, and live status display.
- **Connection reliability**: Bounded automatic reconnect (immediate, `1 s`, `2 s`, `4 s`), 8-second stall watchdog, serialized command lane with coroutine mutex, and `ON_RESUME` shell health check (`echo JIO_REMOTE_ALIVE`).
- **Real device names**: Reads `device_name`, `net.hostname`, and `ro.product.model` over ADB after successful handshake.
- **Release signing setup**: Gradle release signing wired via untracked `keystore.properties` or `JIO_REMOTE_*` environment variables, plus `keystore.properties.example`.
- **Open-source documentation**: Added `LICENSE` (Apache-2.0), `CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md`, and sanitized screenshots.

### Changed
- Removed hardcoded default STB IP address from production code (`Endpoint`, `ConnectionSettings`, `RemoteViewModel`) and hardware-gated instrumentation tests. On first launch, tapping **Connect to STB** opens **Your devices** directly so users can discover or enter their own STB IP.
- Added placeholder hints (`192.168.1.50` / `5555`) and a clear `"No IP configured"` state in Settings.
- Updated `colorAccent` in `styles.xml` to match the app's green accent (`#5BD98C`).
- Sanitized historical reports, test fixtures, and screenshots to remove personal network addresses, device serials, hostnames, and local machine paths.

### Removed
- Removed private reference screenshots and screenshots containing personal LAN IP addresses from the public repository history.

## [0.2.0] — 2026-11-12 (Phase 3 Baseline)

### Added
- Rebuilt Jetpack Compose / Material 3 UI with Clickpad and Touchpad modes, Dark and Light themes, and persistent appearance/layout selection.
- Settings, Devices, and 4-column Apps bottom sheets with installed-package icon resolution and category fallbacks.
- Power button confirmation dialog and `MEDIA_PREVIOUS` / `MEDIA_NEXT` key codes.
- Visibly disabled controls for unsupported 15-second seek buttons and keyboard/text input.

## [0.1.0] — 2026-11-12 (Initial MVP)

### Added
- Direct phone-to-STB TCP ADB transport using `dev.mobile:dadb:2.0.0` (CNXN/AUTH + shell-v2).
- App-generated RSA-2048 ADB client identity (`JioRemote@Android`) encrypted at rest with AES-256-GCM via a non-exportable Android Keystore wrapping key under `noBackupFilesDir`.
- Core remote navigation, media, volume, power, and TV app query/launch commands.
- Unit test suite against a local fake ADB server in `:remote-core`.
