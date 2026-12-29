# Security Policy

## Scope

Jio Remote is a local-network Android remote control app that communicates directly with an owner-controlled set-top box over legacy TCP ADB (`port 5555`).

## Security Design

- **App-isolated RSA identity**: On first use, the app generates a dedicated RSA-2048 keypair (`JioRemote@Android`). It never imports desktop `~/.android/adbkey` files or transmits keys off-device.
- **Encrypted key storage**: The RSA private key is encrypted at rest with AES-256-GCM using a non-exportable Android Keystore wrapping key and stored atomically under `noBackupFilesDir/adb-identity-v1.enc`. Android Auto Backup and device transfer are disabled (`android:allowBackup="false"`, `data_extraction_rules.xml` excludes all domains).
- **Explicit TV authorization**: Jio Remote never bypasses ADB RSA authorization prompts (`ro.adb.secure=1`). A discovered device is marked **TCP reachable** only — never **Connected** — until the ADB handshake and shell echo succeed.
- **Strict shell input validation**: TV app components launched via `am start -n` are restricted to packages returned by the STB and validated against a shell-safe character allowlist (`[A-Za-z][A-Za-z0-9_.$]*/[A-Za-z0-9_.$]+`).
- **Narrow, opt-in network discovery**: Passive mDNS opens no ADB sessions. The optional TCP `5555` hotspot probe runs once only after explicit user confirmation and is restricted to a single private IPv4 `/24` while excluding cellular, VPN, loopback, point-to-point, and phone-own interfaces.
- **No telemetry or backend servers**: All traffic stays between your phone and the target STB on your local network.
- **Minimal permissions**: Only `INTERNET` and `CHANGE_WIFI_MULTICAST_STATE`.

## Transport Considerations

Legacy TCP ADB on port `5555` is **not TLS-encrypted** (`_adb._tcp`, unlike Android wireless-debugging TLS pairing). Only use Jio Remote on a **trusted private network** such as your own mobile hotspot or isolated home Wi-Fi, and keep ADB disabled on the STB when not needed if your threat model requires it.

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities.

Instead, report issues privately via GitHub Security Advisories on this repository:
<https://github.com/DipayanXD/Jio-Remote/security/advisories/new>

Include:
1. Affected version (`versionName` / commit hash)
2. Steps to reproduce
3. Potential impact and suggested fix (if any)

Please redact private IP addresses, serial numbers, key material, and personal identifiers from reports.

## Supported Versions

Only the latest published release on the `main` branch receives security updates.
