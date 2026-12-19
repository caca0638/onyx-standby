# Onyx StandBy QA device test

This is an internal, debug-key-signed, release-like test build. Its application ID is
`com.standby.amoled.qa` and it has no network or package-install permission.
It is not an update to the official application; do not uninstall your production copy.

Before testing, turn off Auto-AOD in the production app (or use a spare device).
Do not run both Auto-AOD listeners at the same time. Set up QA independently.
When finished, disable Auto-AOD in QA and restore your original app settings.

Test checklist:
- Confirm both apps can coexist and production settings are unchanged.
- Confirm QA opens and the update-check UI is unavailable.
- Stationary landscape while charging: screen-off should trigger only after the confirmed hold.
- Portrait, motion or covered proximity sensor: no unexpected wake.
- Repeat screen-off/exit cycles at least 10 times; check for unwanted wake/exit loops.
- Check Samsung and POCO/HyperOS independently; report Android/OEM version, charging state,
  Auto-AOD settings, expected and actual result. Use no private notifications in screenshots.
- Verify the QA screen saver configuration and Quick Settings tile identify QA, not production.

An automated build does not prove the device bug is fixed. Keep the regression PR
in draft until physical-device results are available.
