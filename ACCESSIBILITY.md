# Accessibility Statement

## Our Commitment

**Onyx StandBy** aims to provide a calm, legible, low-glare bedside and desk experience across both modern Android devices (`:app`, Android 8.0–17) and older reused hardware (`:classic`, Android 4.4–7.1).

## Accessibility Features

- **High-Contrast Typography:** Large, high-contrast clock numerals (`StandBy Bold`, `Swiss Analog`, `Mechanical Flip`, `Retro VFD`, etc.) designed for legibility at a distance or in low light.
- **Eye-Comfort Night Mode & Custom Tints:** Reduces blue light and screen glare with customizable dim tints (Ember Red, Dim Amber, Warm Gold, Moon Blue, Soft Sage, or custom 360° hue) and adjustable brightness down to `1.5%`.
- **Instant Multi-Language Support (`EN · TR · ES`):** Switch between English, Turkish, and Spanish immediately without restarting the app.
- **Generous Touch Targets:** Interactive notification badges, playback controls, and Pomodoro buttons use padded touch targets for comfortable bedside interaction.
- **Zero Flashing Animations:** No strobing, rapid flashing, or continuous idle animations.

## Known Limitations

- **Custom Canvas Clock Faces & `:classic` UI:** Several clock faces, sliders, and `:classic` custom views are drawn directly on Android `Canvas` for zero-idle-frame AMOLED efficiency, which currently provides limited TalkBack semantic granularity compared to standard platform widgets.
- **Optional System Permissions:** Features such as Notification Badges, Media Controls, and Auto-AOD require explicit user-granted system permissions (`Notification Access`, `Display over other apps`).

## Reporting Accessibility Barriers

If you encounter an accessibility barrier or legibility issue, please open an issue using our **[Bug Report template](.github/ISSUE_TEMPLATE/bug_report.yml)** and mention your device model, Android version, and assistive technology (such as TalkBack or font scaling settings).
