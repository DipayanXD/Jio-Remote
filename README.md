# Jio Remote

Native Kotlin / Jetpack Compose / Material 3 remote for a JioAirFiber STB. The phone talks **directly to the STB's TCP ADB daemon**. Windows is used only to build, install, and observe tests; no server or bridge is part of normal operation.

Version 0.3.0 adds automatic discovery, bounded reconnection, a resume health check, and saved-device management while keeping the direct-ADB transport, encrypted identity, gestures, themes, layouts and app launcher from earlier phases.

## Use

1. Install `artifacts/jio-remote-debug.apk` on the phone.
2. Keep the STB connected to the phone's Wi-Fi hotspot.
3. Open Jio Remote. Choose **Connect** for the saved/default endpoint, or tap the device selector to open **Your devices**. Opening that sheet starts one passive mDNS scan automatically; **Scan Again** repeats it.
4. If mDNS finds no ADB endpoint, the sheet can run an explicitly confirmed **Probe** of the phone's current private `/24` (for example `10.0.0.0/24`). **Connect by IP address** opens the manual IP/port fields and remains the final fallback.
5. Watch the TV and approve the new `JioRemote@Android` ADB key. Use the physical remote to approve if necessary. The authorization dialog may show a fingerprint instead of the client name.
6. The app reports connected only after the ADB handshake and a shell echo succeed. Use the circular Clickpad or the large Touchpad, switch layouts with the pill under the pad, and open **Apps** to launch a TV app. Power asks for confirmation first.

## Interface

Two remote styles are available and both are saved across restarts:

- **Clickpad**: tap the circular pad's top/bottom/left/right zones to navigate, tap the large center for OK, or swipe on the center.
- **Touchpad**: a rectangular gesture surface with the same tap/swipe semantics. Both modes share a fixed-height, centered pad container, two rows of round keys (Back, Home, Play/Pause, Apps, Previous, two disabled 15-second seek keys, Next), a horizontal volume rocker and the mode pill. Only the pad changes when switching modes.
- **Dark / Light** appearance is selectable in Settings. Light mode keeps charcoal physical keys on a pale background, matching the light reference.
- The **Apps** sheet lists launchable STB packages with friendly names, four-column tiles with exact-package installed phone icons where available and category pictograms otherwise, a refresh action, and an explicit "Keyboard unavailable" state. Internal/system leanback components are filtered out.
- The top bar shows the real saved device name (for example `JioSTB`), and the current phase. Endpoint details remain in Devices and Settings. Green means **Connected**; amber with a pulse means **Connecting** or **Reconnecting**; red means the connection needs attention; grey means **Not connected**. Connections are never shown green merely because TCP is reachable.
- The **Devices** sheet has separate **Discovered** and **Saved** sections, a scan result message, the discovery method (`mDNS`, `Hotspot probe` or `Manual`), the transport and live status, **Connect** for a discovered device, and **Rename device** / **Forget device** actions for saved records. Tapping a saved row connects to it. **Reconnect** in Settings uses the bounded retry policy.
- Every visible key either sends a command or is visibly disabled (for example, the unsupported 15-second seeks and keyboard icon). Touch targets are at least 48 dp, with haptics and press animations.

The focused UI polish and on-device before/after comparisons are documented in [UI_POLISH_REPORT.md](UI_POLISH_REPORT.md). Ordinary navigation/media keys use haptics without persistent captions; launch and command-error feedback uses a transient snackbar.

Phase 4 screenshots are committed under `docs/screenshots/` (`phase4-*.png`). The earlier `phase3-*` images are retained for comparison.

## Discovery and connection behavior

- **Passive mDNS first.** The app browses `_adb._tcp` and `_adb-tls-connect._tcp`, and observes `_androidtvremote2._tcp` only to detect Android TV Remote v2 advertising. It opens no ADB session during discovery and never triggers an authorization prompt just to build a list. A discovered endpoint is shown only after its TCP port answers.
- **Honest labels.** "TCP reachable" means exactly that. ADB authorization is confirmed only by the handshake and shell echo when the user connects. A discovered row is never presented as authorized or connected in advance.
- **Narrow, opt-in probe.** If mDNS yields no usable ADB endpoint, the sheet offers a one-time TCP 5555 probe of the phone's current private `/24` (up to 254 unicast addresses, excluding the phone's own addresses). The exact scope is shown in a confirmation dialog; the probe does not run in the background and never scans cellular, VPN or point-to-point interfaces.
- **No background scanning.** A scan starts when the Devices sheet opens or when the user taps Scan Again / confirms Probe. Closing the sheet cancels an active scan.
- **Saved records.** Only endpoints the user checked or connected to are saved. Records persist in Preferences DataStore and migrate the Phase 3 endpoint history once. A saved record does not imply that ADB authorization is still valid.
- **Bounded reconnection.** The first reconnect attempt is immediate, followed by 1 s, 2 s and 4 s delays (four attempts total). Every shell operation has an 8 s watchdog that closes the stalled socket, marks the session lost and hands control back to the UI. Commands are queued through one serialized lane, and the backend mutex prevents concurrent ADB operations.
- **Resume health check.** Returning to the app verifies the existing session with a real shell echo. A lost session becomes **Reconnecting** instead of leaving a stale green indicator. There is no background keep-alive service or periodic polling.
- **IP changes.** Auto-reconnect uses the last verified endpoint. If DHCP gives the STB a new address, open **Devices**, run **Scan Again** or the confirmed probe, then connect to the new endpoint. The old saved record remains until the user forgets it; the app never silently substitutes a different discovered device.

Android TV Remote v2 is **not supported by this app on this STB**. The STB exposes no `com.google.android.tv.remote.service` package and listens only on TCP 52235, 5555 and 7547; ports 6466/6467 are not open. There is therefore no pairing UI for v2 and no fallback that pretends v2 works. See `PHASE4_DISCOVERY_REPORT.md` for the protocol matrix and evidence.

## Authorization and troubleshooting

- The app generates its own RSA-2048 client identity. **Windows ADB authorization does not transfer to the phone.** No Windows keys are imported.
- TCP failure: verify hotspot membership, current STB IP, port, and whether TCP ADB is still enabled. The app cannot turn on a disabled STB ADB daemon remotely.
- TCP succeeds but ADB fails/times out: check the TV for a debugging authorization dialog. A timeout alone cannot distinguish a pending approval, a daemon problem, and a network interruption.
- If JioOS never exposes an authorization prompt or rejects new clients, direct control is blocked until the STB provides a supported way to authorize this key. The app does not bypass that policy or silently use a laptop bridge.
- ADB shell success proves the command was accepted by `input`; some apps may ignore individual media/volume keys. It does not prove the visible TV action occurred.
- This app supports legacy TCP ADB (normally 5555), not Android wireless-debugging TLS pairing ports. mDNS TLS entries are counted but never offered as connectable.
- Clearing app storage or uninstalling removes the identity and requires a new STB approval. Encrypted identity corruption or a missing Keystore key is reported; identity is not silently replaced.
- mDNS on a phone-hosted hotspot is not guaranteed. If it returns nothing, the confirmed hotspot probe and manual IP path are the supported fallbacks.

## Build and test

Prerequisites: JDK 21, Android SDK platform 35 / build tools 35, internet for first dependency resolution. Create an untracked `local.properties` with `sdk.dir=/path/to/Android/Sdk` (adjust locally).

```powershell
.\gradlew.bat :app:assembleDebug :remote-core:test :app:lintDebug
.\gradlew.bat :app:assembleDebugAndroidTest
adb -s PHONE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s PHONE_SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s PHONE_SERIAL shell am instrument -w in.jioremote.app.test/androidx.test.runner.AndroidJUnitRunner
```

The default instrumentation run skips hardware-gated tests with assumptions. To run everything against the real STB and hotspot:

```powershell
adb -s PHONE_SERIAL shell svc power stayon true
adb -s PHONE_SERIAL shell am instrument -w `
  -e realStb true -e realUi true -e realDiscovery true -e realProbe true `
  -e stbHost 10.0.0.10 `
  in.jioremote.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s PHONE_SERIAL shell svc power stayon false
```

Keep the phone unlocked for the whole run. `svc power stayon true` prevents the lock screen from appearing mid-test; a locked screen detaches the Compose hierarchy and produces a misleading `No compose hierarchies found in the app` failure.

This sends real key events through both layouts, opens the Apps sheet, launches Flow Launcher, exercises rename/forget/reconnect/health-check flows, scans mDNS and optionally probes the hotspot. Watch the TV and approve the phone key. `realDiscovery` and `realProbe` only assert what was actually found; they never invent a device. The UI captures `phase4-*.png` screenshots under the app's external files directory. This test uses the Android app's own network stack and storage; ADB on Windows only launches instrumentation. It does **not** send remote commands through Windows. Avoid `connectedAndroidTest` without selecting the phone: it can run on every attached Android device, including the STB.

Latest recorded results: **24 core unit tests passed**; **8 instrumentation tests passed in 80.835 s** with all real-hardware flags; **2 discovery tests passed in 12.993 s**; lint **0 errors, 6 warnings** (newer-dependency notices only). See `PHASE4_DISCOVERY_REPORT.md` and `IMPLEMENTATION_REPORT.md` for details and limitations.

## Architecture

- `remote-core`: platform-independent domain types, `RemoteBackend`, RSA public-key encoding, `AdbRemoteBackend`, discovery contracts, IPv4 `/24` helpers and reconnect policy. A coroutine mutex serializes connection and shell operations; discovery never opens ADB.
- `app/data`: `AndroidDeviceDiscovery` (NsdManager/mDNS plus the confirmed TCP probe), Preferences DataStore, saved-device encoding/migration, and `SecureIdentity`. Private key bytes are AES-256-GCM encrypted using a non-exportable Android Keystore wrapping key, written atomically under `noBackupFilesDir`. RSA signing material exists in app memory during use. Backup is disabled.
- `app/ui`: MVVM, immutable StateFlow state, lifecycle-aware Compose collection, serialized command lane, resume health check, scan/probe state and saved-device management. Input handling lives in `RemoteGestures.kt` (`RemoteInputController`) and is injected into stateless pad/key composables, so UI components never talk to the network directly. Theme and layout persist through a process-lifetime IO scope.
- Production permissions: `INTERNET` and `CHANGE_WIFI_MULTICAST_STATE` (multicast lock for mDNS). No root, Shizuku, STB modifications, background service, key export or telemetry.

Minimum Android 8 / API 26. Compile and target API 35 use the installed, supported AGP 8.9.2 toolchain. Android 17 grants local-network access to this target through INTERNET; when migrating to target 37, implement `ACCESS_LOCAL_NETWORK` runtime permission before network access. See [Android's local-network permission guidance](https://developer.android.com/privacy-and-security/local-network-permission).

## Library decision

Pinned dependency: `implementation("dev.mobile:dadb:2.0.0")`, resolved from Maven Central. Investigated the released sources and POM, not just examples on the development branch. Direct `Dadb.create(host, port, explicitKeyPair, ...)` performs the ADB CNXN/AUTH exchange and shell-v2 commands. Its Java sockets, JCA RSA and Okio APIs are compatible with this app's API 26 minimum; on-device evidence is recorded separately in the report. We never call its host-server discovery APIs or default Windows/home-directory key loader. Connect timeout is 4 seconds; socket reads have a 30-second timeout, the app's 8-second watchdog aborts stalled shell operations, and the library bounds stalled writes to 10 seconds.

The library is Apache-2.0 licensed. See [upstream](https://github.com/mobile-dev-inc/dadb), [released Maven metadata](https://repo.maven.apache.org/maven2/dev/mobile/dadb/maven-metadata.xml) and [license](https://github.com/mobile-dev-inc/dadb/blob/master/LICENSE.txt). Comparison: [Tananaev AdbLib](https://github.com/tananaev/adblib) is a BSD-3-Clause Java implementation but its older stream-wait API needs extra timeout care; [LibADB Android](https://github.com/MuntashirAkon/libadb-android) provides additional pairing support via JitPack with dual Apache/GPL licensing and an LGPL dependency. Pairing is unnecessary for this legacy TCP endpoint. No unsupported Android compatibility claim is inferred from library naming.

See [implementation and test report](IMPLEMENTATION_REPORT.md) and [Phase 4 discovery report](PHASE4_DISCOVERY_REPORT.md) for actual results and remaining limitations.
