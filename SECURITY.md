# Security Policy

## Supported Versions

| Edition | Module | Android Support | Version | Supported |
| :--- | :--- | :--- | :--- | :--- |
| **Onyx StandBy** | `:app` | Android 8.0–17 (API 26–36+) | `v2.6.x` | Yes |
| **Onyx StandBy Classic** | `:classic` | Android 4.4–7.1 (API 19–25) | `classic-v1.x` | Yes |

## Privacy & Security Architecture

- **Zero Analytics / Zero Telemetry:** Neither edition includes ad SDKs, crash reporters, or tracking libraries.
- **Minimal Permissions:**
  - `:classic` requests **no `INTERNET` permission** and works 100% offline.
  - `:app` uses `INTERNET` solely for checking official GitHub Releases (`api.github.com` / `github.com`) and verifies downloaded APKs against `SHA256SUMS.txt` before prompting installation.
- **Zero Storage Permissions:** Photo Frame backgrounds use Android's Storage Access Framework (`ACTION_OPEN_DOCUMENT` / `ACTION_OPEN_DOCUMENT_TREE`) with read-only persistable URI grants.
- **Lockscreen Privacy Shield:** Interactive notification previews are hidden when the keyguard is locked.

## Reporting a Vulnerability

If you discover a security or privacy vulnerability, please **do not** open a public issue with exploit details.

Instead, report it privately via GitHub:
- **[Open a Private Security Advisory](https://github.com/caca0638/onyx-standby/security/advisories/new)**

Please include:
- Which edition (`:app` or `:classic`) and version you tested
- Device model and Android version
- Steps to reproduce or proof of concept

We will acknowledge your report as quickly as possible and work on a verified fix and release.
