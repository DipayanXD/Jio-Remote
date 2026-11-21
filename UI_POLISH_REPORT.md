# UI polish & Layout Consistency — 22 November 2026

Unified remote layout and responsive viewport fixes for the Compose remote. The Apple TV-inspired aesthetic, light/dark palettes, pad styling, haptics and gesture implementations are retained.

## Changes & Corrections

### 1. Dedicated Reference Remote Architecture
- **Clickpad Mode (Apple TV Reference):**
  - Circular Apple TV-style directional clickpad (15% outer ring with 4 indicator dots + 70% inner select disc).
  - Top row: Wide Back (`<`) and TV/Home (`[ ]`) keys.
  - Bottom section: Split 2-column layout with stacked Play/Pause and Apps keys on the left, and a continuous Vertical Volume Rocker (`+` on top, `-` on bottom) spanning the full height on the right.
- **Touchpad Mode (Media Remote Reference):**
  - Rounded rectangular touch surface with 4 alignment dots.
  - Row 1: Back, TV (Home), Play/Pause, Apps.
  - Row 2: Previous, Rewind (Seek -15s), Forward (Seek +15s), Next.
  - Row 3: Horizontal volume rocker (`-` VOLUME `+`).
- **Layout Consistency:** Both modes share identical outer stage dimensions (`control-surface` height: `256.dp` normal / `220.dp` compact; `secondary-controls` height: `168.dp` normal / `148.dp` compact; fixed width: `334.dp`). Switching modes transitions smoothly without shifting the top bar, controls container, or mode toggle pill.

### 2. Disconnected State Fixes (Critical)
- **Header stability:** The header (`RemoteTopBar`) remains pinned below the Android status bar and no longer shifts or scrolls out of view when disconnected.
- **Status bar overlap eliminated:** `statusBarsPadding()` and `navigationBarsPadding()` are strictly enforced. The connection status badge and button never collide with system chrome or the camera notch.
- **Excessive spacing removed:** Removed the hardcoded `stageHeight = 612.dp` and 99 dp top spacer. Replaced dynamic vertical bloat in `ConnectionStatusSection` with a compact, vertically-constrained badge and "Connect to STB" button.
- **Viewport containment:** Total screen height is constrained (~616 dp disconnected, ~578 dp connected), well within standard phone viewports (~706 dp+), completely eliminating unnecessary vertical scrolling or clipping.
- **Identical layout structure:** The remote layout remains identical between connected and disconnected states.

### 3. Consistent Interaction States
- When disconnected (`input.enabled == false`):
  - Clickpad, Touchpad, secondary keys, seek keys, and horizontal volume rocker are visually dimmed (`alpha = 0.38f - 0.4f`, muted shadows).
  - Power button tint shifts to `palette.contentMuted` with accessibility `disabled()` semantics.
  - Controls declare `disabled()` in semantics to prevent false accessibility interactions.
- When connected:
  - Full opacity, vibrant accent highlights, and elevated drop shadows are restored.
- Connection status, device selector, and power button remain strictly synchronized with ADB connection state.

### 4. Responsive Design
- Adaptive sizing across screen heights: `compact` mode engages on viewports `< 740.dp`, scaling pad height (`220.dp`), key heights (`46.dp`), row gaps (`8.dp`), and bottom padding while maintaining standard 48 dp minimum touch targets.
- Preserves all safe-area insets without edge-to-edge clipping.

No production changes to `remote-core`, `app/data`, identity storage, discovery, retry policy, or command serialization.

## Verification

- **Code Inspection & Compilation:** `compileDebugSources` and `compileDebugAndroidTestSources` passed.
- **Unit Tests:** All unit tests in `:remote-core:test` and `:app:testDebugUnitTest` passed (24 core tests).
- **Static Analysis:** `:app:lintDebug` passed with **0 errors**.
- **Hardware Test Execution:** Built and installed APKs on connected OnePlus CPH2691 (`<PHONE_SERIAL>`, 1264x2780, Android 14) and verified against live Jio STB (`192.0.2.12:5555`):
  - `RemoteUiTest`: **All 5 tests passed** (53.8s)
    - `remoteAndDiagnosticsAreAccessible`
    - `themeAndLayoutSurviveActivityRecreation`
    - `modesKeepTheSameControlAndChromePositions`
    - `capturePolishComparison`
    - `realStbThroughBothLayouts`
  - `DeviceSmokeTest`: **All 2 tests passed** (15.9s)
  - `DiscoveryTest`: **All 2 tests passed** (12.9s)
  - `DeviceManagementTest`: **Passed** (6.5s)
- **Visual Verification:** Captured device screenshots in light and dark themes across both modes, Apps sheet, and Devices sheet. Rebuilt `polish-comparison.png` composite.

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
