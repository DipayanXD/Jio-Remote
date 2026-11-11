# Implementation and test report

Date: 12 November 2026 (Asia/Kolkata).

## Delivered implementation

Phase 3 rebuilds the Compose interface around the six supplied app screenshots while keeping the existing direct-ADB transport intact. The app now has:

- **Clickpad layout** (from the circular light reference): a large circular pad with four edge navigation zones and a center OK zone, plus Back, Home, Play/Pause, Apps and a vertical volume rocker.
- **Touchpad layout** (from the dark media reference): a large rectangular gesture surface, two rows of round keys (Back, Home, Play/Pause, Apps, Previous, two intentionally disabled 15-second seek keys, Next) and a horizontal volume rocker.
- **Dark and Light themes.** Light mode reproduces the reference's pale background with charcoal physical keys; dark mode follows the media-remote reference. The choice survives process/activity recreation.
- **Sheet navigation**: Settings (appearance, diagnostics, IP/port, Check TCP, Reconnect, Disconnect), Devices (saved endpoints with green active-device check), Apps (four-column grid, friendly names, refresh, explicit keyboard-unavailable state) and a power confirmation dialog.
- **Real controls only.** Every visible key sends a command through `RemoteInputController`, or is visibly dimmed and marked disabled (the 15-second seeks, the keyboard icon, and all keys while disconnected/busy). Swipe/tap gestures map to the same commands.

Input handling is separated from presentation: `RemoteGestures.kt` owns gesture recognition, haptics and the enabled gate; `RemoteComponents.kt` and `RemoteSheets.kt` are stateless UI, and `RemoteViewModel` performs persistence and commands. Theme and layout writes use a process-lifetime IO scope so they survive the immediate activity recreation exercised by the test.

Transport is unchanged from phase 2: real ADB CNXN/AUTH with `dev.mobile:dadb:2.0.0`, an app-specific RSA-2048 identity encrypted at rest with an Android Keystore wrapping key, and shell-v2 verification. No Windows identity, root, Shizuku, bridge or background service is involved. `MEDIA_PREVIOUS` (keycode 88) and `MEDIA_NEXT` (87) were added so the media keys are functional.

## Reference decisions and visual corrections

- Ref 3 (light circular pad) drives the light theme and Clickpad geometry; ref 4 (dark media remote) drives the dark theme and Touchpad layout.
- Ref 5 (apps sheet) drives the four-column app grid. An earlier 3-column `Adaptive(76.dp)` grid was corrected to `Fixed(4)` with 48 dp tiles and 10 sp labels to match the reference.
- Ref 6 (text input) remains deliberately deferred; the keyboard affordance is visible but disabled rather than pretending to work.
- Refs 7 and 8 were used only as inspiration for the device selector and customization; the white/yellow styling was intentionally not copied.
- Apps use friendly package names and known brand colors, with internal/system leanback components filtered (`RemoteInput.HIDDEN_PACKAGES`).

## Build and automated checks

- `:remote-core:test`: **11 tests passed**, zero failures (`AdbRemoteBackendTest` 6, `RemoteInputTest` 5).
- `:app:assembleDebug`: passed.
- `:app:assembleDebugAndroidTest`: passed.
- `:app:lintDebug`: passed, **0 errors, 6 warnings**; all warnings are newer-dependency notices, not runtime/API issues.
- On-device instrumentation: **all 5 tests passed in 53.147 s** with `-e realStb true -e realUi true -e stbHost 10.0.0.10`.
- One test-only flake was fixed: `waitText` now matches case-insensitively because section labels render uppercase (`CONNECTION DIAGNOSTICS`). The UI was already opening correctly; the old exact-case matcher timed out. Sheet screenshots now use `UiAutomation.takeScreenshot()` after a short settle delay, so they no longer catch a mid-fade sheet window.

## Real device evidence

- Phone: USB device `<PHONE_SERIAL>`, OnePlus 13R (CPH2691), 1264×2780 px at 560 dpi = 361×794 dp, Android 17.
- STB: `10.0.0.10:5555`, model JMSC200A, `ro.adb.secure=1`.
- The final instrumentation run exercised identity persistence, the backend command sequence and reconnect, both layouts through the real UI, the power dialog, the devices sheet, the apps sheet (including launching Flow Launcher), theme/layout persistence across activity recreation, disconnect, and all disabled states.
- Commands executed over the app's own network stack: Home, Up, Down, Left, Right, OK/Select, Back, Volume up, Volume down, Play/Pause, Media Previous, Media Next.
- Screenshots were pulled from the phone and visually compared with the references:
  - `docs/screenshots/phase3-clickpad-dark.png`
  - `docs/screenshots/phase3-touchpad-dark.png`
  - `docs/screenshots/phase3-apps-dark.png`
  - `docs/screenshots/phase3-devices-dark.png`
  - `docs/screenshots/phase3-touchpad-light.png`
  - `docs/screenshots/phase3-clickpad-light.png`
- The dark Clickpad and Touchpad follow the references' rounded key styling and muted gradients; the Touchpad is sized to fill the tested viewport without scrolling. Light mode matches the charcoal-on-pale reference. The sheets are fully opaque at rest; the earlier apparent bleed-through was a screenshot captured during the sheet window fade.
- Connected touchpad content fits the 361×794 dp viewport without scrolling at the tested density; the column remains scrollable as a fallback on smaller displays.

## Artifact

`artifacts/jio-remote-debug.apk` (17,387,552 bytes).

SHA-256: `d73fda5aeb48c2f3c783c04e64640e78c79b73ca5bc1b9d3b9e99a348c32cc51`

Debug-signed for personal installation, not a release-store package. Generated binaries, raw test logs, lint HTML and pulled screenshots live under ignored `artifacts/`; curated comparison screenshots are committed under `docs/screenshots/`. Source, build wrapper, docs, references and tests are committed.

## Scope and limits

- Volume and Play/Pause are implemented and protocol-tested, but their audible/media effect depends on the focused TV app.
- The 15-second seek buttons are permanently disabled because JioOS does not expose a reliable seek key; they are dimmed and announced as unsupported.
- Text/keyboard input is not implemented; the Apps sheet states this explicitly.
- The connected indicator reflects the last verified session; idle network loss surfaces on the next command. No background keep-alive service is used.
- While a blocking operation runs, controls (including Disconnect) are disabled; a stalled read can take up to 30 seconds to fail. The UI thread stays responsive.
- IPv4 and legacy TCP ADB are supported. TLS wireless-debugging pairing, discovery scanning, macros, a custom remote builder and casting remain outside this phase.
- Android 17 local-network permission enforcement applies at target 37; this app targets 35 and uses INTERNET. A future target-37 upgrade requires runtime permission work ([platform documentation](https://developer.android.com/privacy-and-security/local-network-permission)).
- Long-duration operation, hotspot address changes, process-death scenarios, and other phone/STB models have not been exhaustively tested.

Library selection, license links and reproducible commands are in `README.md` and `THIRD_PARTY_NOTICES.md`.
