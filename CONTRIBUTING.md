# Contributing to Onyx StandBy

Thank you for your interest in contributing to **Onyx StandBy**!

## Project Structure

This repository contains two independent Android application modules:

- **`:app`** — **Onyx StandBy** for **Android 8.0–17 (API 26–36+)** built with Kotlin and Jetpack Compose.
- **`:classic`** — **Onyx StandBy Classic (Reuse Edition)** for **Android 4.4–7.1 (API 19–25)** built with pure Kotlin `View` / `Canvas` UI, zero Compose dependencies, and zero internet permission.

Please keep changes scoped to the intended module (`:app` or `:classic`) unless a shared fix explicitly applies to both.

## Engineering Principles

Every change must preserve the core design goals of Onyx StandBy:

1. **Zero Idle Frame & GPU Discipline**
   - Avoid infinite or continuous idle animations (`rememberInfiniteTransition`, continuous `invalidate()` loops) on clock/AOD screens.
   - Update clocks on minute boundaries unless seconds are actively shown in non-dimmed mode.
2. **True AMOLED Black & Burn-In Protection**
   - Keep the base background `#000000` in default/AOD modes and preserve burn-in pixel shifting.
3. **Battery & Sensor Hygiene**
   - Never run continuous background sensors; ensure every `WakeLock` uses a finite timeout and is released cleanly.
4. **Minimal APK Size & Dependencies**
   - Avoid adding heavy third-party libraries without clear necessity.
   - Target release APK sizes: `< 2.0 MB` for `:app` and `< 1.0 MB` for `:classic`.
5. **Multi-Language Parity (`EN · TR · ES`)**
   - User-facing strings must be updated across English, Turkish, and Spanish.

## Building & Testing Locally

Before opening a pull request, run the full verification suite:

```bash
./gradlew :app:testDebugUnitTest :classic:testDebugUnitTest :classic:lintVitalRelease --console=plain
./gradlew :app:assembleRelease :classic:assembleRelease --console=plain
```

Please ensure:
- All unit tests pass.
- Kotlin compilation produces zero warnings.
- Release builds succeed with R8 minification and resource shrinking enabled.

## Pull Request Process

1. Fork the repository and create a descriptive branch from `main`.
2. Keep commits focused and clear.
3. Fill out the Pull Request template with test results and screenshots if UI changed.
4. Follow the [Code of Conduct](CODE_OF_CONDUCT.md).
