# Phase 4 - Discovery, reconnection and device management

Date: 12 November 2026 (Asia/Kolkata)

Baseline: commit `bcb5cf2` (`phase3-verified-baseline`). Phase 4 keeps the working direct-ADB transport, the encrypted app-specific identity, gestures, themes, layouts, app launcher, manual IP fallback and target SDK 35.

## 1. Delivered behaviour

- Automatic, user-visible discovery through passive mDNS when the Devices sheet opens, plus an explicit **Scan Again** action.
- A confirmed, one-time TCP 5555 probe of the phone's current private `/24` when mDNS yields no usable ADB endpoint.
- Separate **Discovered** and **Saved** sections with method (`mDNS`, `Hotspot probe`, `Manual`), transport, live status, rename, forget and reconnect.
- Bounded automatic reconnection, an 8-second stalled-command watchdog, a serialized command lane, and a real shell health check when the app returns to the foreground.
- Accurate phase reporting: `Connected`, `Connecting`, `Reconnecting`, `Not connected` and `Connection needs attention`.
- No background scanning, no background service, no periodic polling, and no ADB session opened merely to list candidates.

## 2. What was preserved

- `AdbRemoteBackend` remains the control path. No unverified replacement backend was added.
- `SecureIdentity` and the existing RSA-2048 identity were not regenerated; `adb install -r` preserved app data and `/data/data/in.jioremote.app/noBackupFilesDir/adb-identity-v1.enc`.
- Manual IPv4/port entry, **Check TCP**, **Connect**, **Disconnect**, both layouts, Dark/Light themes, gestures, haptics, app launching and the power confirmation still work.
- `compileSdk 35`, `targetSdk 35`, `minSdk 26` and dadb 2.0.0 are unchanged.
- No root, Shizuku, Windows bridge, STB firmware change, keyboard input or custom-layout feature was added.

## 3. Discovery design

### 3.1 Passive mDNS

`AndroidDeviceDiscovery.discoverMdns()` uses `NsdManager` with a multicast lock and browses:

| Service type | Purpose |
| --- | --- |
| `_adb._tcp` | Plain legacy ADB endpoints (the only ADB transport this app can use) |
| `_adb-tls-connect._tcp` | Counted for honesty; TLS wireless debugging is not offered as connectable |
| `_androidtvremote2._tcp` | Counted only to detect Android TV Remote v2; never offered as a control endpoint |

The search window is 5.5 seconds. Each candidate is resolved, restricted to IPv4, excluded if it is one of the phone's own addresses, and TCP-verified before it is listed. The phone's own addresses are filtered so the app cannot list itself. mDNS does **not** open an ADB session, so it cannot trigger an authorization prompt.

### 3.2 Narrow hotspot probe

When mDNS produces no usable ADB endpoint, the sheet offers a probe of the current phone subnet. The exact scope is displayed in a confirmation dialog before anything runs. On the test phone the hotspot interface was `wlan2` at `10.0.0.16/24`, so the scope was `10.0.0.0/24`.

The probe:

- is limited to one private IPv4 `/24`; public, cellular, VPN and point-to-point interfaces are excluded by `selectHotspotSubnet`;
- probes hosts `.1` through `.254`, never the network or broadcast address, and excludes the phone's own addresses;
- tests TCP 5555 only, with 32 concurrent sockets and a 900 ms connect timeout;
- does not open an ADB session and does not send credentials;
- runs only after the user confirms, and is cancelled when the sheet closes.

### 3.3 Saved records

`ConnectionSettings` stores `SavedDevice` records in Preferences DataStore under `saved_devices_v1`, migrating the Phase 3 endpoint history once. The migration runs inside one DataStore transaction together with the initialized flag, so a concurrent `saveEndpoint()` cannot be overwritten by a stale read-then-write pair. A saved record is created by **Check TCP** or a connection attempt; it is updated with the real name and timestamp only after a successful ADB handshake and shell verification. Records round-trip through a versioned, Base64-name encoding, tolerate awkward characters, and are deduplicated and sorted by last connection time. Forget removes only the selected record and never deletes the ADB identity; forgetting the active endpoint also cancels its reconnect/health jobs and clears auto-reconnect.

### 3.4 UI

- Opening the Devices sheet triggers exactly one scan and refreshes saved records.
- **Scan Again** starts another passive scan. **Probe** appears only when no discovered endpoint is listed and a private `/24` is available.
- Discovered endpoints already present in Saved are not duplicated; the sheet reports how many discovered endpoints are already saved.
- Rows show the endpoint, source, transport and status. Saved rows have **Rename device** and **Forget device** actions and are clickable for connection. The sheet closes after a device is selected so the connection state is visible in the top bar.
- Selecting a saved row performs a real ADB connect; the Settings **Reconnect** button uses the bounded retry path.

## 4. Android TV Remote v2 feasibility

The STB was queried over its existing ADB connection on 12 November 2026:

| Fact | Observed value |
| --- | --- |
| Android version / SDK | 11 / 30 |
| Model | JMSC200A |
| Product / device | 4KOTTSTB / MSTB |
| Hostname | SetTopBox-0001 |
| Device name | JioSTB |
| `pm path com.google.android.tv.remote.service` | empty (package absent) |
| Listening TCP ports | 52235, 5555, 7547 |
| Ports 6466 and 6467 | not listening |

**Conclusion:** Android TV Remote v2 is not present or usable on this STB. The app therefore does not show pairing UI for v2 and does not pretend that a v2 endpoint is connectable. ADB over TCP 5555 remains the supported control protocol.

## 5. Reconnection and reliability

- **Phases:** `DISCONNECTED -> CONNECTING -> CONNECTED`, with `RECONNECTING -> CONNECTED` or `ERROR`. The UI derives its dot and label from the phase, never from a stale TCP result.
- **Policy:** first attempt immediately, then delays of 1 s, 2 s and 4 s, for four attempts total. Delays are produced by `ReconnectPolicy` and bounded.
- **Watchdog:** each shell operation gets an 8-second deadline. A watchdog coroutine closes the socket, which aborts a blocked Dadb read immediately. The session becomes `RECONNECTING` and the serialized command lane drops stale queued commands. Cancelling the calling coroutine also aborts the socket.
- **Serialization:** all ADB operations pass through a mutex in `AdbRemoteBackend`; rapid UI taps enter a `Channel<RemoteCommand>` and are sent one at a time. The Compose UI stays responsive while a command is in flight.
- **Health check:** `ON_RESUME` calls `verifySession()`, which runs `echo JIO_REMOTE_ALIVE` on the existing session. A lost session marks the connection lost and starts the bounded reconnect path; a healthy session stays Connected.
- **Lost-session detection:** a command failure or failed health check closes the client and publishes `Connection lost: â€¦ Reconnectingâ€¦`. A shell command that is refused while the socket is still alive is reported as a STB refusal, not as a network loss.
- **IP changes:** bounded reconnect targets the last verified endpoint. If DHCP changes the STB address, the user opens Devices, scans or probes, and connects to the new endpoint. The app does not silently switch to a different discovered device.

## 6. Protocol matrix

| Capability | Status on this app/STB | Evidence / reason |
| --- | --- | --- |
| Legacy ADB over TCP 5555 | **Supported and used** | Real CNXN/AUTH, shell echo, key events and app launch on `10.0.0.10:5555` |
| ADB shell `input keyevent` | **Supported and used** | Backend and UI tests; all commands return shell exit 0 |
| ADB app query/launch | **Supported and used** | Apps sheet lists and launches installed leanback apps |
| Passive mDNS discovery | **Supported** | `_adb._tcp` search found `10.0.0.10:5555`; every listed endpoint was TCP-verified |
| Confirmed private `/24` TCP probe | **Supported** | `10.0.0.0/24` found the same STB; no other endpoint |
| Manual IPv4/port entry | **Supported** | Settings fields; **Check TCP** and **Connect** remain available |
| Bounded reconnect + watchdog | **Supported** | Production implementation; fake-server tests and hardware session checks |
| ADB over TLS / wireless debugging | **Unsupported** | Dadb 2.0 is used with plain ADB; `_adb-tls-connect._tcp` entries are counted but not offered |
| Android TV Remote v2 control (6466) | **Unsupported** | Service package absent; port 6466 not listening |
| Android TV Remote v2 pairing (6467) | **Unsupported** | Port 6467 not listening; no pairing UI is shown |
| Android TV Remote v2 mDNS observation | **Passive only** | Used to explain absence of a usable ADB result; never exposed as connectable |
| Keyboard / text input | **Not implemented** | Deliberately out of scope; keyboard affordance is visibly disabled |
| Root / Shizuku / Windows bridge | **Not used** | Direct phone-to-STB TCP ADB only |

## 7. Automated evidence

### 7.1 Commands

```powershell
.\gradlew.bat :remote-core:test --rerun-tasks --console=plain
.\gradlew.bat :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest --console=plain
adb -s <PHONE_SERIAL> install -r app\build\outputs\apk\debug\app-debug.apk
adb -s <PHONE_SERIAL> install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb -s <PHONE_SERIAL> shell svc power stayon true
adb -s <PHONE_SERIAL> shell am instrument -w `
  -e realStb true -e realUi true -e realDiscovery true -e realProbe true `
  -e stbHost 10.0.0.10 `
  in.jioremote.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s <PHONE_SERIAL> shell svc power stayon false
```

The phone must stay unlocked for the whole run. `svc power stayon true` keeps the screen alive while USB is connected; without it, the lock screen can appear mid-test and Compose reports `No compose hierarchies found in the app`. This is a test-host condition, not an app crash.

### 7.2 Results

| Check | Result |
| --- | --- |
| `:remote-core:test` | **24 passed, 0 failed** (`AdbRemoteBackendTest` 11, `DeviceModelsTest` 8, `RemoteInputTest` 5) |
| `:app:lintDebug` | **0 errors, 6 warnings** (newer-dependency notices only) |
| `:app:assembleDebug` | Passed |
| `:app:assembleDebugAndroidTest` | Passed |
| Full instrumentation with all real flags | **OK (8 tests) in 80.835 s** |
| Discovery-only instrumentation | **OK (2 tests) in 12.993 s** |
| Device management + smoke class run | **OK (3 tests) in 22.108 s** |
| Standalone real-STB smoke run | **OK (2 tests) in 15.945 s** |

Instrumentation coverage:

- `DeviceManagementTest.renameForgetSavedDeviceAndResumeHealthCheck` - renames the saved STB and restores it, forgets a disposable TEST-NET-1 placeholder through the UI, connects from a saved row, backgrounds/foregrounds the activity, and sends Home after the resume health check.
- `DeviceSmokeTest.identityPersists` - the encrypted identity is stable and does not expose a plaintext private key.
- `DeviceSmokeTest.realStbCommands` - TCP check, real ADB connect, Home/Up/Down/Left/Right/OK/Back/Home, live health check, disconnect, bounded reconnect and post-reconnect health check.
- `DiscoveryTest.mdnsDiscoveryOnlyReturnsReachableAdbEndpoints` - every listed mDNS endpoint must answer TCP; the message must be non-blank.
- `DiscoveryTest.hotspotProbeFindsTheConfiguredStbInsideOnePrivate24` - scope is exactly one private `/24`; every result is inside it, on port 5555 and TCP-reachable; the configured STB must be found when it is in scope.
- `RemoteUiTest.remoteAndDiagnosticsAreAccessible` - disabled controls, Devices sections, Scan Again, manual IP fields and theme controls; no fake active device.
- `RemoteUiTest.themeAndLayoutSurviveActivityRecreation` - Light/Touchpad choices survive recreation.
- `RemoteUiTest.realStbThroughBothLayouts` - real commands in both layouts, power dialog, Devices sheet, Apps sheet and Flow Launcher, theme screenshots, disconnect, and an `ON_STOP`/`ON_RESUME` health-check cycle.

### 7.3 Discovery log (12 November 2026, 12:28)

```text
mDNS: 1 usable, 0 v2, 0 TLS; Found 1 reachable ADB endpoint(s) via mDNS.
mDNS outcome: ... name=Android ADB device, endpoint=10.0.0.10:5555, source=MDNS ...
Probe scope: 10.0.0.0/24
Probe 10.0.0.0/24: [10.0.0.10:5555]
Probe outcome: Probed 10.0.0.0/24 - 1 endpoint(s) with TCP 5555 open.
```

The mDNS service name was generic (`Android ADB device`); the real `JioSTB` name is read over ADB after connection. The probe took about 7.3 seconds for the full `/24`.

### 7.4 Hardware session log (12 November 2026, 12:32)

Final post-fix full run: **OK (8 tests) in 80.835 s**.

```text
TCP reachable at 10.0.0.10:5555. ADB authorization has not been checked.
HOME/UP/DOWN/LEFT/RIGHT/SELECT/BACK/HOME: shell exit 0
verifySession: live session healthy
verifySession: disconnected backend not healthy
bounded reconnect: CONNECTED
verifySession: reconnected session healthy
forget: placeholder removed through the Devices UI
rename: JioSTB -> Jio Living Room
rename: Jio Living Room -> JioSTB
saved-row connect: 10.0.0.10:5555
resume health check: HOME accepted after ON_STOP/ON_RESUME
```

## 8. Hardware observations and limitations

- **Observed on hardware:** mDNS found the STB on the OnePlus hotspot; the confirmed probe found the same endpoint; the Devices sheet opened, scanned and rendered; rename/forget worked and were reverted; a saved row connected; a lifecycle stop/resume kept the session healthy and accepted Home; both layouts, themes, Apps, Flow Launcher and disconnect still worked; all 8 instrumentation tests passed in the final post-fix run (80.835 s).
- **Observed by protocol inspection:** Android 11 / SDK 30, model JMSC200A, product 4KOTTSTB, hostname SetTopBox-0001, device name JioSTB; no `com.google.android.tv.remote.service`; listeners only 52235/5555/7547, so 6466/6467 are closed.
- **Simulated in unit tests (not a real network outage):** watchdog expiry, socket closure, session-loss detection, bounded retry and recovery against a fake ADB server. The hardware reconnect run explicitly disconnected the app session and reconnected; the hotspot and STB network were intentionally not disrupted, to preserve the only working ADB link.
- **Limitations:** mDNS on a phone-hosted hotspot is not guaranteed; discovery is point-in-time and does not continuously re-verify old results; the probe is IPv4 `/24` only; auto-reconnect does not search for a new DHCP address; there is no background keep-alive; Android TV Remote v2 is not supported on this STB; keyboard/text input remains out of scope; volume and media effects depend on the focused TV app; long-duration operation and other phone/STB models were not exhaustively tested. The instrumentation suite requires the phone to stay unlocked; use `svc power stayon true` while it runs.

## 9. Artifact

- Version: `0.3.0` (`versionCode 3`)
- File: `artifacts/jio-remote-debug.apk`
- Size: **17,416,388 bytes**
- SHA-256: `7051e5eb4682179ce4ffea572688e9ed9f5d59635347c346c154ad30e9621c72`
- Debug-signed for personal installation, not a release-store package.
- Historical Phase 3 and Phase 4 raw screenshots were omitted from the public repository because they displayed personal LAN IP addresses; clean cropped screenshots are available under `../screenshots/`.
- Raw evidence under ignored `artifacts/`: `phase4-unit-test.txt`, `phase4-build-lint.txt`, `phase4-device-test.txt`, `phase4-discovery-test.txt`, `phase4-discovery-logcat.txt`, `phase4-management-test.txt`, `phase4-management-logcat.txt`, `phase4-smoke-test.txt`, `phase4-smoke-logcat.txt`, `phase4-stb-protocol.txt`, lint HTML/TXT and test APKs' outputs.

## 10. Non-goals

No Android TV Remote v2 pairing UI, no TLS wireless-debugging pairing, no root/Shizuku, no Windows bridge, no STB firmware changes, no background service, no periodic network sweep, no keyboard/text entry, and no custom remote builder.
