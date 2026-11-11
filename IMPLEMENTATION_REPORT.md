# Implementation and test report

Date: 12 November 2026 (Asia/Kolkata).

## Delivered implementation

The requested `D:\jio-stb\jio-remote` directory did not exist. A new repository was initialized there; existing sibling STB tools, backups, configuration and apps were preserved. No `design_reference` directory was available in the workspace scan, so the first UI uses an original dark Material 3 layout.

Implemented two Gradle modules: `remote-core` for the transport/domain layer and `app` for Compose, ViewModel and Android persistence. The MVP includes editable IP/port, a separate TCP check, meaningful connection failures, connect/disconnect/reconnect, all requested keys, a circular D-pad and a connection indicator. Commands and session changes are serialized with a coroutine mutex. Blocking operations use IO dispatchers and socket timeouts. Preferences DataStore persists the endpoint.

Authentication is real ADB CNXN/AUTH using `dev.mobile:dadb:2.0.0`, an explicit app-specific RSA identity and shell-v2 verification. Private key material is encrypted at rest with AES-GCM and an Android Keystore wrapping key. The encrypted identity lives in `noBackupFilesDir`; cloud/device transfer exclusions are explicit. No Windows identity was copied. No laptop service, root, Shizuku, firmware modification or background service was introduced.

## Build and automated checks

- `:app:assembleDebug`: passed.
- `:app:assembleDebugAndroidTest`: passed.
- `:remote-core:test`: **6 tests passed**, zero failures. Tests cover endpoint validation, ADB public-key encoding, challenge signature and public-key offer, all command codes over a simulated ADB daemon, rejected-key handling, refusal handling, and TCP reachability without falsely claiming ADB connectivity.
- `:app:lintDebug`: passed. Remaining warnings concern newer dependency versions; they do not indicate a runtime API violation. The deliberately pinned API-35 toolchain remains compatible with the installed SDK. Directional icon deprecation warnings are harmless: physical left/right actions must retain their directions.
- The first build ran into Windows memory pressure; Gradle is now limited to two workers and 1536 MiB, with Kotlin compiling in-process.
- Initial test harness issues were corrected: JUnit void-return signatures and the older Espresso reflective InputManager call removed by Android 17. Espresso 3.7.0 contains the upstream fix ([AndroidX release notes](https://developer.android.com/jetpack/androidx/releases/test#espresso-3.7.0)). An API-27-only style attribute was removed for the API-26 minimum.

## Real device evidence

- Phone: USB device `<PHONE_SERIAL>`, model CPH2691 (OnePlus 13R), reported Android **17**.
- STB: `10.0.0.10:5555`, model **JMSC200A**, `ro.adb.secure=1`.
- Final debug APK installed successfully on the phone.
- On-phone instrumentation generated/reloaded the app's identity, established direct TCP/ADB to the STB and passed a shell verification.
- The user explicitly confirmed: **“Approved a prompt; controls responded.”** This establishes that this STB can authorize the phone's new app key. There is no current authentication blocker.
- The phone executed Home, Up, Down, Left, Right, OK/Select, Back and Home with successful shell results, then disconnected and reconnected with the same stored identity. Windows only launched the instrumentation and observed the STB; command transport ran on the phone.
- Key persistence was verified by independently loading the encrypted identity twice and comparing the reconstructed key material.

The final instrumentation run passed **all 4 tests** in 35.537 seconds: identity persistence, direct backend commands/reconnect, remote/diagnostics accessibility, and real STB control through Compose buttons including disconnect. Output is recorded in `artifacts/device-final-test.txt`. The connected-screen screenshot (`artifacts/remote-connected.png`) was visually inspected: title, status, circular D-pad, OK, navigation, media and volume controls render without clipping on the OnePlus. The UI test used the app's Connect button and the same independently authorized identity.

## Artifact

`artifacts/jio-remote-debug.apk` (17,580,361 bytes).

SHA-256: `f577ae2db1cc2423677e2d4c0eb9086ad4f3d9ffed526e040caf7ffd6c5f56aa`

Debug-signed for personal installation, not a release-store package. Generated binaries, raw test logs and rendered screenshots are excluded from Git; source, build wrapper, docs and tests are committed. The artifact folder includes the unit-test XML, lint report and APK checksum.

## Scope and limits

- Volume and play/pause are implemented and protocol-tested; their audible/media effects have not been verified against a playing TV app.
- The connected indicator represents the last verified session; idle disconnects surface on the next command. No background keep-alive service is used.
- During a blocking operation, controls are disabled, including disconnect; a stalled read may take up to 30 seconds to fail. The UI thread remains responsive.
- IPv4 and legacy TCP ADB are supported. TLS wireless-debugging pairing, discovery, macros, apps grids, casting and other advanced features are deliberately outside this MVP.
- Android 17 local-network permission enforcement applies at target 37; this app targets 35 and uses INTERNET. A future target-37 upgrade requires runtime permission work ([platform documentation](https://developer.android.com/privacy-and-security/local-network-permission)).
- Long-duration operation, hotspot address changes, process-death scenarios, and other phone/STB models have not been exhaustively tested.

Library selection, license links and reproducible commands are in `README.md` and `THIRD_PARTY_NOTICES.md`.
