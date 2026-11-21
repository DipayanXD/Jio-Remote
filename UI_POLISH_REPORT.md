# UI polish — 22 November 2026

Focused polish of the existing Compose remote. The light/dark palettes, pad styling, haptics and gesture implementation are retained.

## Changes

- Both modes now share a fixed 612 dp stage (540 dp compact) with a fixed 218 dp control area and a fixed 334 dp width, so the top bar, control area, mode pill and bottom spacing never move when switching modes. Clickpad is a circular Apple-style directional pad with a 15% ring, 70% centre disc and four 5 dp indicator dots; Touchpad is a distinct tall rounded-rectangle surface with its own four dots. Clickpad uses a rounded-rect Back/Home row plus a Play/Pause + Apps column beside a vertical volume rocker; Touchpad uses two rows of round keys plus a horizontal volume rocker. Only the pad and its mode-specific controls change when switching.
- Mode tabs have fixed widths and selected accessibility semantics. A regression check caught and eliminated a one-pixel pill-width shift from changing font weight. Compact clickpad direction targets are at least 48 dp.
- Removed persistent command captions and gesture hints. Navigation/media commands retain haptics and press feedback. Successful launches, command errors and queue-full feedback use one-shot snackbars. Connection/reconnection phases remain visible while relevant; detailed diagnostics stay in Settings.
- Simplified the connected row to one short label, with one status dot beside the device name. IP/port details remain in Devices and Settings. Long device names truncate within the top bar.
- Unsupported seek buttons retain disabled button semantics and descriptive accessibility labels, with muted surfaces/glyphs and no raised shadow.
- Apps use exact-package icons from Android's PackageManager when that package is also installed on the phone. JioHotstar's real icon was visible on the test phone. TV-only packages use neutral category pictograms instead of colored letter tiles. No APK download, icon web service, or additional ADB operation was added.
- Added an original adaptive launcher icon and monochrome layer: charcoal circular pad, pale background and a green connection accent. Inspected the extracted Just Remote launcher WebP and vector resources in `design_reference/apks`; used the general visual language without copying its artwork or code.

No production changes to `remote-core`, `app/data`, identity storage, discovery, retry policy, command serialization or `RemoteGestures.kt`.

## Verification

- Built debug and instrumentation APKs; installed and ran on the connected OnePlus CPH2691.
- **24 core tests passed** in a fresh run.
- Hardware checks passed for direct ADB commands, persistent identity, session health checks, bounded reconnect, mDNS, hotspot probing, and saved-device rename/forget (the disposable test record only).
- The first 10-test device run passed 9 tests and caught the pill-width shift. After fixing it, **all 5 UI tests passed in 51.25 seconds**: repeated layout bounds, disabled semantics, theme/layout persistence, both modes' keys/gestures, top-bar actions, Devices/Apps sheets, Flow Launcher launch and snackbar expiry. The five non-UI/device-management checks had already passed; the final change was limited to tab width.
- Lint: **0 errors, 6 existing dependency-version warnings**, no new warnings. `git diff --check` passed.
- The hotspot address had changed to `192.0.2.11:5555`; verification used that live endpoint through the phone's own ADB backend. The previous saved record was retained.
- Real transport success confirms command acceptance; individual TV apps may choose how to handle media keys. Remote APK icon extraction is intentionally outside this UI-only pass; unmatched packages use fallbacks.

Final APK: `artifacts/jio-remote-debug.apk` (local build artifact, not committed).

## Screenshots

Before images were captured from the original installed app in this session. After images are from the final installed build. Both use the same phone and light theme. Full-resolution originals are retained; the overview only resizes and labels them.

![Clickpad and Touchpad before/after](docs/screenshots/polish-comparison.png)

| View | Before | After |
| --- | --- | --- |
| Clickpad | [Before](docs/screenshots/polish-before-clickpad-light.png) | [After](docs/screenshots/polish-after-clickpad-light.png) |
| Touchpad | [Before](docs/screenshots/polish-before-touchpad-light.png) | [After](docs/screenshots/polish-after-touchpad-light.png) |
| Apps | [Before](docs/screenshots/polish-before-apps-light.png) | [After](docs/screenshots/polish-after-apps-light.png) |
| Devices | [Before](docs/screenshots/polish-before-devices-light.png) | [After](docs/screenshots/polish-after-devices-light.png) |

![Launcher icon rendered by Android](docs/screenshots/polish-after-launcher.png)

Reproduce on the selected phone (keep it unlocked):

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :remote-core:test :app:lintDebug
adb -s PHONE_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s PHONE_SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s PHONE_SERIAL shell am instrument -w -e realStb true -e realUi true -e realDiscovery true -e realProbe true -e polishCapture true -e stbHost CURRENT_STB_IP in.jioremote.app.test/androidx.test.runner.AndroidJUnitRunner
```
