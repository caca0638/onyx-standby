# Onyx StandBy

> Pure-black (`#000000`), zero-idle-frame **StandBy / Auto-AOD** bedside and desk hub for **all Android 8.0–16 (API 26–36)** smartphones — built in Kotlin & Jetpack Compose with instant **EN · TR · ES** in-app language switching, a **~1.3 MB** release APK, and **zero `INTERNET` permission**.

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
- **Eye-Comfort AMOLED Color Studio:** 12 curated low-glare silk AMOLED tones + an interactive **360° custom hue spectrum bar** with live preview.
- **4 Smooth Pages:**
  1. **Clock + Music:** Clock/date, battery & charging ring, next alarm badge, clickable notification icons, and live media controls (Spotify, YouTube Music, Apple Music, Samsung Music, etc.).
  2. **Giant Clock:** Frameless whisper-minimal top status strip with ~70–78% vertical clock presence.
  3. **Music Spotlight:** Album-art focused full-screen player.
  4. **Focus (Pomodoro):** `25/5`, `50/10`, `15/5` presets, drift-free `elapsedRealtime` timer, minute-aligned ticks in dimmed AOD (toggleable in Settings).
- **Instant Multi-Language Support (`EN · TR · ES`):** Launches in English by default with a minimal segmented **EN | TR | ES** switcher on the first-launch welcome card and inside Settings — updates every screen, date format, clock face name, notification sheet, foreground service notification, and Quick Settings tile instantaneously without restarting the app.
- **Calm First-Launch Setup Card:** One-time pure-black welcome sheet that lets you pick your language and optionally grant permissions (or skip straight into StandBy).
- **Interactive Notification Badges:** Borderless monochrome app icons with generous invisible touch targets; tap any badge to open a calm **AMOLED Quick Notification Sheet** with **Open**, **Dismiss**, and automatic **lockscreen privacy shield** (`KeyguardManager.requestDismissKeyguard`).
- **Pocket Protection 2.0 & Automation:**
  - Triggers dimmed Auto-AOD only after **1.2s of stationary sideways placement** (prevents false wakeups while pocketing or walking).
  - Multi-signal pocket detection combining accelerometer stillness + proximity + ambient light.
  - Auto-closes and drops `FLAG_KEEP_SCREEN_ON` when held upright, placed face-down, or pocketed.
  - **15% Low-Battery Guard**, **Quick Settings Tile** (*Auto-AOD*), **Android Screen Saver (`DreamService`)**, **vertical drag brightness gesture**, and **AOD double-tap exit**.

---

## Battery, AMOLED & Performance Engineering

- **Zero Idle GPU Frames:** No `rememberInfiniteTransition` or continuous animations. Clock ticks strictly on minute boundaries whenever seconds are hidden or AOD is dimmed.
- **Offscreen Clock Isolation:** Offscreen pager pages skip clock recompositions while idle (~75% fewer redraws) and refresh seamlessly on swipe start.
- **True `#000000` AMOLED & Burn-In Protection:** Pure black background everywhere; cards collapse to `#000000` in AOD dimmed mode. Subtle `<= 8 dp` pixel shift every 60s via `graphicsLayer` (zero layout passes).
- **Smart Refresh Rate Cap:** Prefers the lowest smooth refresh mode (`>= 58 Hz`, i.e., `60 Hz` on `120 Hz` / LTPO displays) for smooth swipes with minimal display power.
- **Zero Continuous Background Sensors:** `0` sensors registered while idle; only opens a brief timeout-bounded window after `ACTION_SCREEN_OFF` with ~0.35–1.35s early exit. All `WakeLock`s carry finite timeouts.
- **Ultra-Lightweight APK:** R8 minification + resource shrinking produces a **~1.31 MB** release APK with zero heavy third-party libraries.

---

## Device Setup Guide (Android 8.0–16)

1. Open **Settings (⚙)** inside the app and grant:
   - **Display over other apps** — required for Auto-AOD when the screen turns off.
   - **Notification access** — required for media controls and clickable notification icons.
   - **Unrestricted battery** — prevents aggressive OEMs from killing the screen-off listener.
2. **OEM-Specific Tips:**
   - **Samsung (One UI):** Optionally select *Settings → Display → Screen saver → Onyx StandBy*, or automate via *Modes and Routines*.
   - **Xiaomi / Redmi / Poco (HyperOS / MIUI):** Enable *Autostart*, *Show on Lock screen*, and *Battery: No restrictions* in App Info.
   - **Google Pixel / Motorola / Nothing:** Set battery usage to *Unrestricted*.
   - **OnePlus / Oppo / Realme / Honor:** Enable *Allow background activity* and *Auto-launch* in App Info.
3. *(Optional)* Add the **Auto-AOD** tile via your Android Quick Settings editor.

---

## Building & Release Signing

Requirements: **JDK 17**, **Android SDK 36** (`minSdk 26`, `targetSdk 36`).

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build R8-minified release APK
./gradlew assembleRelease
```

### Signing with Your Own Release Keystore

Add the following properties to `local.properties` (or pass them as environment variables in CI). If omitted, `assembleRelease` automatically falls back to the debug keystore so fresh clones build out-of-the-box:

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
| `RECEIVE_BOOT_COMPLETED` | Restore Auto-AOD listener & sync Quick Settings tile after reboot |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevent OEM background battery killers from terminating Auto-AOD |
| `POST_NOTIFICATIONS` | Silent ongoing notification channel required for foreground service on Android 13+ |

> **100% Offline & Private:** No `INTERNET` permission, no telemetry, no analytics, no data collection.

---

## License

Released under the **MIT License** — see [LICENSE](LICENSE).  
Bundled **Poppins** and **Bebas Neue** display fonts are licensed under the **SIL Open Font License 1.1 (OFL-1.1)** — see [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
