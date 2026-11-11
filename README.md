# Jio Remote

Native Kotlin / Jetpack Compose / Material 3 remote for a JioAirFiber STB. The phone talks **directly to the STB's TCP ADB daemon**. Windows is used only to build, install, and observe tests; no server or bridge is part of normal operation.

## Use

1. Install `artifacts/jio-remote-debug.apk` on the phone.
2. Keep the STB connected to the phone's hotspot. Verify its current IP; DHCP can change it.
3. Open Jio Remote → settings gear. Enter the IP and TCP ADB port (initial values: `10.0.0.10:5555`). **Check TCP** tests reachability only.
4. Choose **Connect**, watch the TV, and approve the new `JioRemote@Android` ADB key. Use the physical remote to approve if necessary. The authorization dialog may show a fingerprint instead of the client name.
5. The app reports connected only after the ADB handshake and a shell echo succeed. Use the circular D-pad, OK, Home, Back, volume and play/pause buttons. Settings offers disconnect and reconnect.

First authentication allows up to 30 seconds for the STB response. Network operations run on `Dispatchers.IO`; controls are disabled while an operation runs to avoid stale queued presses. Connect replaces an existing session. Settings are saved on Check TCP or Connect. A changed address is used only after reconnecting. The indicator reflects the last verified session; an idle network loss is detected by the next command, not by background polling.

## Authorization and troubleshooting

- The app generates its own RSA-2048 client identity. **Windows ADB authorization does not transfer to the phone.** No Windows keys are imported.
- TCP failure: verify hotspot membership, current STB IP, port, and whether TCP ADB is still enabled. The app cannot turn on a disabled STB ADB daemon remotely.
- TCP succeeds but ADB fails/times out: check the TV for a debugging authorization dialog. A timeout alone cannot distinguish a pending approval, a daemon problem, and a network interruption.
- If JioOS never exposes an authorization prompt or rejects new clients, direct control is blocked until the STB provides a supported way to authorize this key. The app does not bypass that policy or silently use a laptop bridge.
- ADB shell success proves the command was accepted by `input`; some apps may ignore individual media/volume keys. It does not prove the visible TV action occurred.
- This MVP supports legacy TCP ADB (normally 5555), not Android wireless-debugging TLS pairing ports.
- Clearing app storage or uninstalling removes the identity and requires a new STB approval. Encrypted identity corruption or a missing Keystore key is reported; identity is not silently replaced.

## Build and test

Prerequisites: JDK 21, Android SDK platform 35 / build tools 35, internet for first dependency resolution. Create an untracked `local.properties` with `sdk.dir=/path/to/Android/Sdk` (adjust locally).

```powershell
.\gradlew.bat :app:assembleDebug :remote-core:test :app:lintDebug
.\gradlew.bat :app:assembleDebugAndroidTest
adb -s PHONE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s PHONE_SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s PHONE_SERIAL shell am instrument -w in.jioremote.app.test/androidx.test.runner.AndroidJUnitRunner
```

An explicitly enabled real-STB test sends Home, all four D-pad directions, OK, Back, Home, then reconnects using the persisted identity:

```powershell
adb -s PHONE_SERIAL shell am instrument -w -e realStb true -e realUi true -e stbHost 10.0.0.10 in.jioremote.app.test/androidx.test.runner.AndroidJUnitRunner
```

Watch the TV and approve the phone key. The `realUi` flag additionally drives the app's buttons, saves `remote-connected.png` under its external files directory, and checks disconnect. It uses the saved UI endpoint (default 10.0.0.10); `stbHost` applies to the backend test only. This test uses the Android app's own network stack and storage; ADB on Windows only launches instrumentation. It does **not** send remote commands through Windows. Avoid `connectedAndroidTest` without selecting the phone: it can run on every attached Android device, including the STB.

## Architecture

- `remote-core`: platform-independent domain types, `RemoteBackend`, RSA public-key encoding, direct `AdbRemoteBackend`; a coroutine mutex serializes connection and shell operations.
- `app/data`: Preferences DataStore and `SecureIdentity`. Private key bytes are AES-256-GCM encrypted using a non-exportable Android Keystore wrapping key, written atomically under `noBackupFilesDir`. RSA signing material exists in app memory during use. Backup is disabled.
- `app/ui`: MVVM, immutable StateFlow state, lifecycle-aware Compose collection, accessible labeled controls and a scrolling diagnostics view.
- Only production permission: `INTERNET`. No root, Shizuku, STB modifications, background service, key export, discovery scanning, or telemetry.

Minimum Android 8 / API 26. Compile and target API 35 use the installed, supported AGP 8.9.2 toolchain. Android 17 grants local-network access to this target through INTERNET; when migrating to target 37, implement `ACCESS_LOCAL_NETWORK` runtime permission before network access. See [Android's local-network permission guidance](https://developer.android.com/privacy-and-security/local-network-permission).

## Library decision

Pinned dependency: `implementation("dev.mobile:dadb:2.0.0")`, resolved from Maven Central. Investigated the released sources and POM, not just examples on the development branch. Direct `Dadb.create(host, port, explicitKeyPair, ...)` performs the ADB CNXN/AUTH exchange and shell-v2 commands. Its Java sockets, JCA RSA and Okio APIs are compatible with this app's API 26 minimum; on-device evidence is recorded separately in the report. We never call its host-server discovery APIs or default Windows/home-directory key loader. Connect timeout is 4 seconds; socket reads have a 30-second timeout and the library bounds stalled writes to 10 seconds.

The library is Apache-2.0 licensed. See [upstream](https://github.com/mobile-dev-inc/dadb), [released Maven metadata](https://repo.maven.apache.org/maven2/dev/mobile/dadb/maven-metadata.xml) and [license](https://github.com/mobile-dev-inc/dadb/blob/master/LICENSE.txt). Comparison: [Tananaev AdbLib](https://github.com/tananaev/adblib) is a BSD-3-Clause Java implementation but its older stream-wait API needs extra timeout care; [LibADB Android](https://github.com/MuntashirAkon/libadb-android) provides additional pairing support via JitPack with dual Apache/GPL licensing and an LGPL dependency. Pairing is unnecessary for this legacy TCP endpoint. No unsupported Android compatibility claim is inferred from library naming.

See [implementation and test report](IMPLEMENTATION_REPORT.md) for actual results and remaining limitations.
