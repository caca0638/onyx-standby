# Onyx StandBy

> Pure-black (`#000000`), zero-idle-frame **StandBy / Auto-AOD** bedside and desk hub for **all Android 8.0–17 (API 26–36+)** smartphones — built in Kotlin & Jetpack Compose with instant **EN · TR · ES** in-app language switching, a **~1.5 MB** release APK, **SHA-256 verified in-app updates**, and **zero analytics or tracking**. *(Older Android 4.4–7.1 phones are supported via the standalone **~364 KB** **Onyx Classic** Reuse Edition.)*

---

## Download & Install on Android (No PC Required)

1. On your Android phone, open **[Latest GitHub Release](https://github.com/caca0638/onyx-standby/releases/latest)** and tap **`OnyxStandBy-v*.apk`** to download and install directly.
   - **Samsung One UI Note (Galaxy A25 / S24 / S25 etc.):** If your phone blocks the installation, Samsung's **Auto Blocker** is turned on (it blocks all apps outside Play Store / Galaxy Store). Go to **Settings → Security and privacy → Auto Blocker**, turn it off temporarily while installing, and turn it right back on afterward.
2. **Automatic In-App Updates:** Once installed, Onyx StandBy silently checks GitHub Releases on launch, notifies you when a new version arrives (*Update Now* / *Dismiss* / *Skip until next update*), verifies `SHA256SUMS.txt`, and installs directly inside the app — or track releases via **[Obtainium](https://github.com/ImranR98/Obtainium)**.
3. **Android 13–17 Note ("Restricted Settings"):** When installing an APK from a browser (outside Play Store), Android initially locks **Notification Access** for security. To unlock it in 5 seconds:
   - Open **Phone Settings → Apps → Onyx StandBy** *(on Xiaomi / POCO / Redmi MIUI 14 & HyperOS, go to **Apps → Manage apps → Onyx StandBy**)*
   - Tap the **⋮** menu in the top-right corner → **Allow restricted settings** *(on Xiaomi / POCO / Redmi, scroll to the **bottom** of the App Info page if ⋮ is absent)*
   - Return to Onyx StandBy Settings and enable **Notification Access** for live music & badges.
4. **Older Android 4.4–7.1 Phones (Reuse Edition):** Looking to turn a spare old phone into a bedside clock? Open **[GitHub Releases](https://github.com/caca0638/onyx-standby/releases)** and install **`OnyxClassic-v*.apk`** (~364 KB) from the **`classic-v*`** release (built from the `:classic` module — lightweight offline-only `Canvas` app, zero internet permission).

---

## Screenshots

| StandBy Bold | Swiss Analog | Mechanical Flip |
| :---: | :---: | :---: |
| ![StandBy Bold](docs/screenshots/standby_dev.png) | ![Swiss Analog](docs/screenshots/swiss_analog.png) | ![Mechanical Flip](docs/screenshots/mechanical_flip.png) |

| Dot-Matrix | Hollow Outline | Orbital |
| :---: | :---: | :---: |
| ![Dot-Matrix](docs/screenshots/dot_matrix.png) | ![Hollow Outline](docs/screenshots/neon_outline.png) | ![Orbital](docs/screenshots/orbital.png) |

| Retro VFD | Eye-Comfort Color Studio | AMOLED Focus (Pomodoro) |
| :---: | :---: | :---: |
| ![Retro VFD](docs/screenshots/retro_vfd.png) | ![Color Studio](docs/screenshots/color_studio.png) | ![Pomodoro](docs/screenshots/pomodoro.png) |

---

## Features

- **8 Flagship AMOLED Clock Faces:**
  - **StandBy Bold** — sculptural geometric display (`Poppins Black`) with subtle static vertical depth gradient.
  - **Swiss Analog** — frameless pure-black dial with full 1–12 numerals, 60 precision ticks, 3 o'clock date badge, and two-layer lume-filled watchmaker hands.
  - **Mechanical Flip** — tall Solari/Twemco split-flap proportions (`Bebas Neue`) with dark recessed edge hinges.
  - **Gallery Thin** — editorial circular thin numerals (`Poppins ExtraLight`).
  - **Dot-Matrix** — Nothing OS-inspired proportional LED matrix (3-column `1`, zero dormant dots in AOD).
  - **Hollow Outline** — pure `#000000` interior single-contour vector outline (zero overlapping strokes, ~75% fewer lit pixels).
  - **Orbital** — concentric hour & minute orbital progress rings with planet nodes and constellation ticks.
  - **Retro VFD** — mathematically exact 45° mitred hexagonal 7-segment display with 6.3° italic slant.
- **Photo Frame Optical Depth, Unlimited Albums & Adaptive Harmony *(Zero Storage Permission)*:** Pick up to 50 photos or link an entire gallery **Album / Folder** (`OpenDocumentTree`, unlimited photos, zero disk copies), customize **1 / 5 / 15 / 30 min** persistent slideshow intervals with optional **Shuffle**, plus multi-zone atmospheric vignette, subtle swipe parallax, frosted obsidian glass cards, **adaptive harmonic clock & accent color matching**, and automatic `#000000` collapse in dimmed AOD.
- **Eye-Comfort AMOLED Color Studio 2.0 & Customizable Night Mode:** 3-tab minimal selector (**Accent · Clock · Backdrop**) with 12 silk tones, 8 deep dark AMOLED backdrop presets (`#000000` default) + custom 360° dark spectrum, custom clock numeral colors, customizable **Night Mode** color tones (**Ember Red**, **Dim Amber**, **Warm Gold**, **Moon Blue**, **Soft Sage**, **My Colors**, or 360° custom dim hue with a 9% ceiling), and configurable **Auto Night Schedule** start/end hours with zero sensors.
- **4 Smooth Pages (Giant Clock First):**
  1. **Clock + Smart Right Panel:** Clock/date, battery & charging ring, next alarm badge, clickable notification icons, and a pure-black **Minimal Monthly Calendar** that automatically switches to a live **Music Card** (Spotify, YouTube Music, Apple Music, Samsung Music, etc.) the moment playback starts.
  2. **Giant Clock *(Default)*:** Frameless whisper-minimal top status strip with ~70–78% vertical clock presence.
  3. **Music Spotlight:** Album-art focused full-screen player.
  4. **Focus (Pomodoro):** `25/5`, `50/10`, `15/5` presets plus **custom hour + minute** focus (`1m–12h`) & break (`0m–4h`, including single-focus mode), zero-asset synthesized completion chimes (**Zen Bell · Soft Chime · System**) with music ducking & vibration, off-page/AOD completion alerts, optional auto-continue, and drift-free `elapsedRealtime` minute-aligned ticks in dimmed AOD (toggleable in Settings).
- **Instant Multi-Language Support (`EN · TR · ES`):** Launches in English by default with a minimal segmented **EN | TR | ES** switcher on the first-launch welcome card and inside Settings — updates every screen, date format, clock face name, notification sheet, foreground service notification, and Quick Settings tile instantaneously without restarting the app.
- **Calm First-Launch Setup Card:** One-time pure-black welcome sheet that lets you pick your language and optionally grant permissions (or skip straight into StandBy).
- **Interactive Notification Badges:** Borderless monochrome app icons with generous invisible touch targets; tap any badge to open a calm **AMOLED Quick Notification Sheet** with **Open**, **Dismiss**, and automatic **lockscreen privacy shield** (`KeyguardManager.requestDismissKeyguard`).
- **Pocket Protection 2.0 & Automation:**
  - Triggers dimmed Auto-AOD only after **1.2s of stationary sideways placement** (prevents false wakeups while pocketing or walking).
  - Multi-signal pocket detection combining accelerometer stillness + proximity + ambient light.
  - Auto-closes and drops `FLAG_KEEP_SCREEN_ON` when held upright, placed face-down, or pocketed.
  - **15% Low-Battery Guard**, **Quick Settings Tile** (*Auto-AOD*), **Android Screen Saver (`DreamService`)**, **vertical drag brightness gesture**, and **AOD double-tap exit**.
- **In-App Self-Updater *(SHA-256 Verified)*:** Checks GitHub Releases passively on app launch (6-hour cooldown, zero background battery), lets you **Update Now**, **Dismiss**, or **Skip until next update**, verifies the downloaded APK against `SHA256SUMS.txt`, and launches Android's installer directly with no browser needed.

---

## Battery, AMOLED & Performance Engineering

- **Zero Idle GPU Frames:** No `rememberInfiniteTransition` or continuous animations. Clock ticks strictly on minute boundaries whenever seconds are hidden or AOD is dimmed.
- **Offscreen Clock Isolation:** Offscreen pager pages skip clock recompositions while idle (~75% fewer redraws) and refresh seamlessly on swipe start.
- **True `#000000` AMOLED & Burn-In Protection:** Pure black background everywhere; cards collapse to `#000000` in AOD dimmed mode. Subtle `<= 8 dp` pixel shift every 60s via `graphicsLayer` (zero layout passes).
- **Smart Refresh Rate Cap:** Prefers the lowest smooth refresh mode (`>= 58 Hz`, i.e., `60 Hz` on `120 Hz` / LTPO displays) for smooth swipes with minimal display power.
- **Silent Recents-Free System Utility:** Excluded from Android Recents (`excludeFromRecents`) so closing StandBy never leaves an extra background card to swipe away while Auto-AOD continues running quietly in the background.
- **Zero Continuous Background Sensors:** `0` sensors registered while idle; only opens a brief timeout-bounded window after `ACTION_SCREEN_OFF` with ~0.35–1.35s early exit. All `WakeLock`s carry finite timeouts.
- **Ultra-Lightweight APK:** R8 minification + resource shrinking produces a **~1.5 MB** release APK (`:app`) and a **~364 KB** offline APK (`:classic`) with zero heavy third-party libraries.

---

## Device Setup Guide (Android 8.0–17)

1. Open **Settings (⚙)** inside the app and grant:
   - **Display over other apps** — required for Auto-AOD when the screen turns off.
   - **Notification access** — required for media controls and clickable notification icons.
   - **Unrestricted battery** — prevents aggressive OEMs from killing the screen-off listener.
2. **OEM-Specific Tips:**
   - **Samsung (One UI):** Optionally select *Settings → Display → Screen saver → Onyx StandBy*, or automate via *Modes and Routines*.
   - **Xiaomi / Redmi / Poco (HyperOS / MIUI):** Enable *Autostart*, *Show on Lock screen*, *Display pop-up windows while running in the background* (under *Other permissions*), and *Battery: No restrictions* in App Info; turn off *Raise to wake* if it wakes the normal lock screen before Auto-AOD.
   - **Google Pixel / Motorola / Nothing:** Set battery usage to *Unrestricted*.
   - **OnePlus / Oppo / Realme / Honor:** Enable *Allow background activity* and *Auto-launch* in App Info.
3. *(Optional)* Add the **Auto-AOD** Quick Settings tile with one tap from **Settings → Setup & Permissions → Add Tile** (Android 13+), or via your Quick Settings panel **Edit** button on Android 8–12.

---

## Troubleshooting (All Android Brands)

- **Notification Access toggle is greyed out ("Restricted Settings", Android 13–17):**
  Android locks Notification Access for sideloaded APKs until approved once.
  - **Stock Android / Pixel / Samsung One UI:** *Phone Settings → Apps → Onyx StandBy → tap **⋮** (top-right) → **Allow restricted settings**.*
  - **Xiaomi / POCO / Redmi (MIUI 14 & HyperOS):** *Settings → Apps → Manage apps → Onyx StandBy → scroll to the **bottom** → **Allow restricted settings**.*

- **Auto-AOD does not open over the Lock Screen (by brand):**
  - **Xiaomi / POCO / Redmi (MIUI 14 / HyperOS):** In App Info, enable **Autostart**, open **Other permissions** and allow **Show on Lock screen** + **Display pop-up windows while running in the background**, and set **Battery saver** to **No restrictions**. If your device wakes the standard lock screen instead when picked up, turn off *Lock screen → Raise to wake*.
  - **Samsung (One UI):** Exclude Onyx StandBy from *Sleeping / Deep sleeping apps* (set battery to **Unrestricted**). If **Auto Blocker** blocks installing an APK outside the Play Store, temporarily turn off **Settings → Security and privacy → Auto Blocker**, install the APK, and turn it back on afterward. Optionally automate via *Modes and Routines* or Android *Screen saver*.
  - **OnePlus / Oppo / Realme (OxygenOS / ColorOS):** In App Info → Battery usage, enable **Allow auto-launch** and **Allow background activity**, and lock the app in Recents if aggressive RAM cleanup kills the listener.
  - **Vivo / iQOO (FuntouchOS / OriginOS):** Enable **Autostart**, **Allow high background power consumption**, and **Display pop-up window while running in background**.
  - **Honor / Huawei (MagicOS / EMUI):** *Settings → Battery → App launch → Onyx StandBy* → switch to **Manage manually** and enable **Auto-launch**, **Secondary launch**, and **Run in background**.

- **Play Protect, SHA-256 & "App not installed as package appears to be invalid" (Signature Mismatch):**
  - Every official release ships with a **`SHA256SUMS.txt`** checksum that the built-in updater verifies automatically before opening Android's installer.
  - Android only allows in-place upgrades (`adb install -r` or APK updates) when both APKs share the same signing certificate. If you previously installed a local debug/self-built APK, uninstall it once before installing the signed official GitHub Release APK.

- **LCD vs AMOLED Displays:**
  - Onyx StandBy runs smoothly on all **Android 8.0–17** phones (both **AMOLED/OLED** and **LCD**). True pixel-off `#000000` power savings apply specifically to **OLED/AMOLED** panels; on LCD phones the screen remains softly backlit at your chosen AOD brightness ceiling.

---

## Building & Release Signing

Requirements: **JDK 17**, **Android SDK 36** (`:app` uses `minSdk 26`, `targetSdk 36`; `:classic` uses `minSdk 19`, `targetSdk 36`).

```bash
# Run unit tests (both :app and :classic) and Classic lint
./gradlew testDebugUnitTest :classic:lintVitalRelease

# Build R8-minified release APKs (both :app and :classic)
./gradlew assembleRelease
```

### Signing with Your Own Release Keystore

Generate a permanent private release keystore once on your machine (never commit `.jks` files to Git):

```bash
keytool -genkeypair -v -keystore onyx-release.jks -alias onyx-standby -keyalg RSA -keysize 2048 -validity 10000
```

Add the following properties to `local.properties` for local builds (or store `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` in GitHub Repository Secrets for automated tagged releases via `.github/workflows/release.yml` on `v*` and `.github/workflows/release-classic.yml` on `classic-v*`). If omitted, `assembleRelease` automatically falls back to the debug keystore so fresh clones build out-of-the-box:

```properties
RELEASE_STORE_FILE=/path/to/release.jks
RELEASE_STORE_PASSWORD=your_store_password
RELEASE_KEY_ALIAS=your_key_alias
RELEASE_KEY_PASSWORD=your_key_password
```

---

## Permissions Transparency

| Permission | Purpose |
| --- | --- |
| `SYSTEM_ALERT_WINDOW` | Launch dimmed StandBy AOD when the phone is placed sideways with the screen off |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Lightweight `ACTION_SCREEN_OFF` broadcast listener |
| `WAKE_LOCK` | Brief finite-timeout sensor check and dimmed AOD screen wake |
| `VIBRATE` | Gentle double-pulse haptic alert when a Pomodoro focus or break phase ends |
| `RECEIVE_BOOT_COMPLETED` | Restore Auto-AOD listener & sync Quick Settings tile after reboot |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevent OEM background battery killers from terminating Auto-AOD |
| `POST_NOTIFICATIONS` | Silent ongoing notification channel required for foreground service on Android 13+ |
| `INTERNET` | Strictly for checking, SHA-256 verifying, and downloading official GitHub Releases in-app |
| `REQUEST_INSTALL_PACKAGES` | Launches Android's package installer directly when you tap **Update Now** |

> **Zero Telemetry & Open Source:** Internet access in `:app` is used exclusively to fetch GitHub Releases for app updates — zero analytics, zero ads, and zero tracking. **`:classic` (Android 4.4–7.1 Reuse Edition)** requests only `WAKE_LOCK` and `VIBRATE` (zero `INTERNET` permission, 100% offline).

---

## License

Released under the **MIT License** — see [LICENSE](LICENSE).  
Bundled **Poppins** and **Bebas Neue** display fonts are licensed under the **SIL Open Font License 1.1 (OFL-1.1)** — see [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
