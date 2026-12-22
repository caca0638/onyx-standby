# Onyx StandBy

A desk and bedside clock with an AMOLED night mode and Auto-AOD. Built with Kotlin and Jetpack Compose. The APK is about 1.5 MB and includes English, Turkish, and Spanish, with no ads or analytics.

Onyx requires Android 8.0 (API 26) or newer and targets Android 16 (API 36). Auto-AOD has been tested on an Android 16 emulator and a Galaxy S25 FE running Android 17 (API 37).

For Android 4.4–7.1 phones, **Onyx Classic** is a separate offline edition with no internet permission.

## Download & Install

1. Open [Latest GitHub Release](https://github.com/caca0638/onyx-standby/releases/latest) on your phone and install `OnyxStandBy-v*.apk`.
   - **Samsung One UI:** If installation is blocked, Samsung's Auto Blocker is enabled. Temporarily disable it under *Settings → Security and privacy → Auto Blocker*, install the APK, then turn it back on.
2. **Updates:** On launch, the app checks GitHub Releases (at most once every 6 hours), verifies `SHA256SUMS.txt`, and opens the system installer if you choose to update. You can also track releases with [Obtainium](https://github.com/ImranR98/Obtainium).
3. **Android 13–17 ("Restricted Settings"):** Android locks Notification Access for sideloaded APKs until you allow it once:
   - Open *Settings → Apps → Onyx StandBy* (on Xiaomi / POCO / Redmi: *Apps → Manage apps → Onyx StandBy*).
   - Tap the `⋮` menu in the top-right corner and choose **Allow restricted settings** (on Xiaomi / POCO / Redmi, scroll to the bottom of the App Info screen if there is no `⋮` menu).
   - Go back to Onyx StandBy Settings and enable Notification Access for media controls and notification icons.
4. **Android 4.4–7.1 (Onyx Classic):** Download `OnyxClassic-v*.apk` from the newest `classic-v*` tag on [GitHub Releases](https://github.com/caca0638/onyx-standby/releases). It uses standard Android `View`/`Canvas` and works completely offline (no internet permission or in-app updater) — to get notified of new Classic builds, use **Watch → Custom → Releases** on GitHub or track `classic-v*` / `OnyxClassic-.*\.apk` in [Obtainium](https://github.com/ImranR98/Obtainium).

## Screenshots

| StandBy Bold | Swiss Analog | Mechanical Flip |
| :---: | :---: | :---: |
| ![StandBy Bold](docs/screenshots/standby_dev.png) | ![Swiss Analog](docs/screenshots/swiss_analog.png) | ![Mechanical Flip](docs/screenshots/mechanical_flip.png) |

| Dot-Matrix | Hollow Outline | Orbital |
| :---: | :---: | :---: |
| ![Dot-Matrix](docs/screenshots/dot_matrix.png) | ![Hollow Outline](docs/screenshots/neon_outline.png) | ![Orbital](docs/screenshots/orbital.png) |

| Retro VFD | Color Studio | Focus (Pomodoro) |
| :---: | :---: | :---: |
| ![Retro VFD](docs/screenshots/retro_vfd.png) | ![Color Studio](docs/screenshots/color_studio.png) | ![Pomodoro](docs/screenshots/pomodoro.png) |

## Features

- **8 clock faces:**
  - **StandBy Bold:** Heavy geometric numerals (`Poppins Black`) with a subtle vertical gradient.
  - **Swiss Analog:** Full 1–12 dial, 60 ticks, 3 o'clock date badge, and lume-style hands.
  - **Mechanical Flip:** Split-flap style tall numerals (`Bebas Neue`) with recessed center hinges.
  - **Gallery Thin:** Thin circular numerals (`Poppins ExtraLight`).
  - **Dot-Matrix:** Proportional LED dot grid (narrow 3-column `1`, no unlit dots drawn in AOD).
  - **Hollow Outline:** Single-contour outline numerals with black interiors (~75% fewer lit pixels).
  - **Orbital:** Concentric hour and minute progress rings.
  - **Retro VFD:** Italicized 7-segment display with 45° mitred segments.
- **Photo frame (no storage permission):** Pick up to 50 photos or link a folder via `OpenDocumentTree` (unlimited photos, no file copies). Supports 1 / 5 / 15 / 30 minute slideshow intervals, shuffle, vignette, swipe parallax, automatic clock/accent color matching, and automatic switch back to black in dimmed AOD.
- **Colors and Night Mode:** Pick separate Accent, Clock, and Backdrop colors (12 accent presets, 8 dark backdrop presets, or a custom 360° hue). Night Mode supports Ember Red, Dim Amber, Warm Gold, Moon Blue, Soft Sage, your current colors, or a custom dim hue (capped at 9% luminance), plus an optional time-based schedule.
- **4 pages (opens on Giant Clock):**
  1. **Split:** Clock, date, battery/charging ring, next alarm, clickable notification icons, and a monthly calendar that automatically switches to a media card while audio is playing (Spotify, YouTube Music, Apple Music, Samsung Music, etc.).
  2. **Giant Clock (default):** Full-width clock with a minimal top status row.
  3. **Music:** Album-art focused player.
  4. **Pomodoro:** `25/5`, `50/10`, and `15/5` presets plus custom hour/minute focus (`1m–12h`) and break (`0m–4h`) durations. Synthesized completion chimes (Zen Bell, Soft Chime, System) with audio ducking and vibration, optional auto-continue, and `elapsedRealtime` minute-aligned ticks in dimmed AOD.
- **Languages (EN / TR / ES):** Starts in English and switches live between English, Turkish, and Spanish from the welcome sheet or Settings without restarting.
- **Notification badges:** Tap any monochrome app icon to open a quick sheet with Open and Dismiss actions, using `KeyguardManager.requestDismissKeyguard` when locked.
- **Pocket protection and triggers:**
  - Auto-AOD only triggers after 1.2s of stationary landscape placement.
  - Uses accelerometer stillness, proximity, and ambient light to avoid waking up in a pocket.
  - Closes and releases `FLAG_KEEP_SCREEN_ON` when picked up upright, placed face-down, or pocketed.
  - Includes a 15% low-battery cutoff, an *Auto-AOD* Quick Settings tile, Android Screen Saver (`DreamService`) support, vertical drag brightness control, and double-tap to exit AOD.
- **In-app updater:** Passive GitHub Releases check on launch (6-hour cooldown) with *Update Now*, *Dismiss*, and *Skip until next update*. Downloads are verified against `SHA256SUMS.txt` before opening the installer.

## Power, OLED & Performance Notes

- **No idle rendering:** No `rememberInfiniteTransition` or continuous background animations. When seconds are hidden or AOD is dimmed, the clock only redraws once per minute.
- **Offscreen isolation:** Non-visible pager pages skip clock recompositions while idle and refresh when you start swiping.
- **OLED burn-in shift:** True `#000000` background (cards also collapse to black in dimmed AOD). Clock position shifts up to `8 dp` every 60 seconds using `graphicsLayer` so it does not trigger layout passes.
- **Refresh rate cap:** Requests the lowest smooth display mode (`>= 58 Hz`, so `60 Hz` on `120 Hz` / LTPO screens) instead of holding 120 Hz.
- **Excluded from Recents:** Uses `excludeFromRecents` so exiting StandBy does not leave an extra card in the task switcher.
- **No continuous background sensors:** Zero sensors stay registered while idle. After `ACTION_SCREEN_OFF`, a short bounded check runs with ~0.35–1.35s early exit. Every `WakeLock` uses a finite timeout.
- **Small APK size:** Built with R8 minification and resource shrinking (~1.5 MB for `:app`, ~364 KB for `:classic`) without heavy third-party libraries.

## Device Setup (Android 8.0 and newer)

1. Open **Settings (⚙)** inside the app and grant what you need:
   - **Display over other apps:** needed for Auto-AOD to open when the screen turns off.
   - **Notification access:** needed for media controls and notification icons.
   - **Unrestricted battery:** stops OEM battery managers from killing the screen-off listener.
2. **OEM notes:**
   - **Samsung (One UI):** You can also use *Settings → Display → Screen saver → Onyx StandBy*, or trigger it with *Modes and Routines*.
   - **Xiaomi / Redmi / POCO (HyperOS / MIUI):** Enable *Autostart*, *Show on Lock screen*, *Display pop-up windows while running in the background* (under *Other permissions*), and *Battery: No restrictions*. Turn off *Raise to wake* if it wakes the normal lock screen first.
   - **Google Pixel / Motorola / Nothing:** Set battery usage to *Unrestricted*.
   - **OnePlus / Oppo / Realme / Honor:** Enable *Allow background activity* and *Auto-launch* in App Info.
3. *(Optional)* Add the **Auto-AOD** Quick Settings tile from *Settings → Setup & Permissions → Add Tile* (Android 13+), or from the Quick Settings panel's Edit menu on Android 8–12.

## Troubleshooting

- **Notification Access is greyed out (Android 13–17):**
  - **Pixel / Stock Android / Samsung:** *Settings → Apps → Onyx StandBy → ⋮ (top-right) → Allow restricted settings*.
  - **Xiaomi / POCO / Redmi (MIUI 14 / HyperOS):** *Settings → Apps → Manage apps → Onyx StandBy → scroll to the bottom → Allow restricted settings*.
- **Auto-AOD does not open over the lock screen:**
  - **Xiaomi / POCO / Redmi:** Enable *Autostart*, *Show on Lock screen*, *Display pop-up windows while running in the background*, and *No restrictions* battery mode. Disable *Raise to wake* if needed.
  - **Samsung (One UI):** Exclude Onyx StandBy from *Sleeping / Deep sleeping apps* (set battery to *Unrestricted*).
  - **OnePlus / Oppo / Realme:** Enable *Allow auto-launch* and *Allow background activity* under App Info → Battery usage, and lock the app in Recents if RAM management kills it.
  - **Vivo / iQOO:** Enable *Autostart*, *Allow high background power consumption*, and *Display pop-up window while running in background*.
  - **Honor / Huawei:** *Settings → Battery → App launch → Onyx StandBy* → switch to *Manage manually* and enable *Auto-launch*, *Secondary launch*, and *Run in background*.
- **Signature mismatch when updating:**
  - Android only allows in-place upgrades when both APKs share the same signing certificate. If you previously installed a local debug build, uninstall it once before installing the signed GitHub Release APK.
- **LCD vs OLED screens:**
  - Works on OLED and LCD displays. OLED pixels switch off on pure black. LCD displays keep their backlight at the selected AOD brightness.

## Building & Signing

Requires **JDK 17** and **Android SDK 36** (`:app`: `minSdk 26`, `targetSdk 36`; `:classic`: `minSdk 19`, `targetSdk 36`).

```bash
# Run unit tests (both modules) and Classic lint
./gradlew testDebugUnitTest :classic:lintVitalRelease

# Build release APKs (both :app and :classic)
./gradlew assembleRelease
```

### Release Keystore

Generate a keystore once locally (do not commit `.jks` files):

```bash
keytool -genkeypair -v -keystore onyx-release.jks -alias onyx-standby -keyalg RSA -keysize 2048 -validity 10000
```

Add these keys to `local.properties` for local signed builds (or set `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` in GitHub Secrets for `.github/workflows/release.yml` on `v*` and `.github/workflows/release-classic.yml` on `classic-v*`). If omitted, `assembleRelease` falls back to the debug keystore so fresh clones build without extra setup:

```properties
RELEASE_STORE_FILE=/path/to/release.jks
RELEASE_STORE_PASSWORD=your_store_password
RELEASE_KEY_ALIAS=your_key_alias
RELEASE_KEY_PASSWORD=your_key_password
```

## Permissions

| Permission | Purpose |
| --- | --- |
| `SYSTEM_ALERT_WINDOW` | Open dimmed StandBy AOD when placed sideways with the screen off |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Lightweight `ACTION_SCREEN_OFF` broadcast listener |
| `WAKE_LOCK` | Short timeout-bounded sensor check and dimmed AOD wake |
| `VIBRATE` | Haptic alert when a Pomodoro session ends |
| `RECEIVE_BOOT_COMPLETED` | Restore Auto-AOD listener and Quick Settings tile state after reboot |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Keep OEM battery managers from killing Auto-AOD |
| `POST_NOTIFICATIONS` | Ongoing silent notification required for foreground service on Android 13+ |
| `INTERNET` | Check, verify (`SHA256SUMS.txt`), and download GitHub Releases in-app |
| `REQUEST_INSTALL_PACKAGES` | Open Android's package installer when you tap Update Now |

Internet access in `:app` is only used for GitHub Release updates — no ads, analytics, or telemetry. `:classic` (Android 4.4–7.1) only requests `WAKE_LOCK` and `VIBRATE` and has no `INTERNET` permission.

## License

MIT License — see [LICENSE](LICENSE).  
Bundled Poppins and Bebas Neue fonts are licensed under SIL Open Font License 1.1 (OFL-1.1) — see [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
