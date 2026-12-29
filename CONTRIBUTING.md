# Contributing to Jio Remote

Thanks for helping improve **Jio Remote**!

## Scope & Principles

- **Authorized control only**: Jio Remote connects over standard TCP ADB using an app-generated RSA identity approved on the TV. Contributions must not bypass ADB authorization, rooting restrictions, or platform security.
- **No silent background behavior**: Keep network discovery user-initiated and avoid adding background services, telemetry, or hidden polling.
- **Honest UI**: Every visible control must either execute a real command or be clearly disabled and labeled as unsupported.
- **Minimal dependencies**: Prefer existing AndroidX, Compose, Coroutines, and `dadb` APIs before introducing new libraries.
- **Privacy first**: Never commit personal IP addresses, Wi-Fi SSIDs, MAC addresses, ADB keys, device serials, keystores, passwords, raw logs, or screenshots containing personal data. Use RFC 5737 (`192.0.2.0/24`) or generic RFC 1918 placeholders (`10.0.0.x`, `192.168.1.x`) in tests and docs.

## Development Setup

### Prerequisites
- **JDK 21** (configured for the `:remote-core` Kotlin toolchain)
- **Android SDK** Platform `35` and Build Tools `35.0.0`
- An Android device (API `26`+) or emulator

### Local configuration
Create an untracked `local.properties` file in the repository root:

```properties
sdk.dir=/path/to/Android/Sdk
```

(On Windows, use forward slashes, e.g. `sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk`.)

### Build, Test, and Lint

```bash
./gradlew :remote-core:test :app:lintDebug :app:assembleDebug :app:compileDebugAndroidTestKotlin
```

On Windows PowerShell:

```powershell
.\gradlew.bat :remote-core:test :app:lintDebug :app:assembleDebug :app:compileDebugAndroidTestKotlin
```

### Hardware-Gated Instrumentation Tests

Default instrumentation runs skip real-STB assertions using JUnit assumptions. To run tests against your own STB (keep the phone unlocked):

```bash
adb -s <PHONE_SERIAL> install -r app/build/outputs/apk/debug/app-debug.apk
adb -s <PHONE_SERIAL> install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s <PHONE_SERIAL> shell am instrument -w \
  -e realStb true -e realUi true -e realDiscovery true -e realProbe true \
  -e stbHost <YOUR_STB_IP> \
  in.jioremote.app.test/androidx.test.runner.AndroidJUnitRunner
```

Never run `connectedAndroidTest` without targeting your phone specifically, because ADB may also have a TV/STB attached.

## Signing Release Builds Locally

Never commit `keystore.properties`, `*.jks`, `*.keystore`, or `*.p12` files. Copy `keystore.properties.example` to `keystore.properties` (gitignored) or export the `JIO_REMOTE_*` environment variables documented in the README.

## Reporting Bugs & Sending Changes

- Include your **phone model & Android version**, **STB model & firmware version**, **Jio Remote version**, and **exact error message** (redacting any private IPs, serials, or hostnames).
- Keep pull requests focused and include unit tests in `:remote-core` for transport, parsing, or discovery changes.
- Do not claim hardware compatibility with STB or Android TV models you have not tested directly.
