# LTPO-X (COS)

Adaptive refresh-rate and Always-On Display (AOD) controls designed specifically for OnePlus and OPPO devices running OxygenOS 16 or ColorOS 16/17. LTPO-X combines smooth interaction with native LTPO downshifting to balance responsiveness and battery efficiency.

**Development version:** `1.1.0` (unreleased) · **Package:** `com.ltpoxcos`

[Download latest release](https://github.com/xizt159/LTPO-X-COS/releases/latest) · [Releases](https://github.com/xizt159/LTPO-X-COS/releases) · [Changelog](CHANGELOG.md)

## Compatibility

- Rooted device with an Xposed-compatible runtime supporting libxposed API 102. Magisk or KernelSU alone is not sufficient.
- **Target firmware:** OxygenOS 16 and ColorOS 16/17 on OnePlus and OPPO devices.
- **Tested:** OnePlus 15. The v1.1.0 refresh-rate baseline has been tested on CPH2747 (OxygenOS 16, 16.0.10.601(EX01)); CPH2745 (ColorOS 17) is the original reference device.
- **Expected to work, but not tested:** OnePlus 16, OPPO Find X9 series and OPPO Find X10 series, when running the target firmware.
- **Other devices:** Untested; compatibility is unknown.
- Feature availability depends on firmware and native display/AOD support. The module does not modify the kernel or install new panel timings.

## Features

### Display

| Feature                   | Description                                                                                                                                                        |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Default maximum           | Adaptive ceiling of 60, 90, 120, 144 or 165 Hz (185 Hz where supported).                                                                                           |
| Surface & Animation Rates | Independent rates for the launcher, lock screen, active camera, notification shade and supported animations, including Recents.                                    |
| Unlock boost              | Optional independent refresh-rate and performance boost during unlock.                                                                                             |
| LTPO & Interactions       | Native adaptive idle, faster idle entry, low-brightness idle, keyboard and passive-video controls; the experimental 144 → 120 Hz idle path is marked with a badge. |
| Battery Saver             | Optional 60 Hz ceiling while Android Battery Saver is active.                                                                                                      |
| Per-app policies          | Individual adaptive ceilings or native system behavior.                                                                                                            |

Explicit app and surface rates can exceed the default maximum. Thermal, biometric and other native safety restrictions remain applicable. Recents browsing follows the launcher rate; supported entry animations follow the animation rate.

### Per-app refresh policies

Enable per-app policies in LTPO-X, then open **Settings → Display & brightness → Screen refresh rate → Supported apps**.

| Policy                       | Behavior                                                       |
| ---------------------------- | -------------------------------------------------------------- |
| Follow default (x Hz)        | Follows the configured default maximum dynamically.            |
| System                       | Preserves native app policy.                                   |
| 60 / 90 / 120 / 144 / 165 Hz | Sets an adaptive ceiling while retaining native idle behavior. |

The three-dot menu applies policies to all listed apps. Legacy fixed selections migrate to adaptive ceilings. The Settings Xposed scope is required.

### Profiles

| Profile     | Default maximum | Animation rate | Unlock boost |
| ----------- | --------------: | -------------: | -----------: |
| Battery     |           90 Hz |          90 Hz |       120 Hz |
| Balanced    |          120 Hz |         120 Hz |       165 Hz |
| Performance |          165 Hz |         165 Hz |       165 Hz |
| Custom      |    User-defined |   User-defined | User-defined |

Presets retain adaptive idle. Manual edits switch to Custom; **Save Current** stores a restorable configuration, including AOD and the display master switch. Presets preserve settings outside their display configuration. Per-app selections and the Android refresh-rate overlay are managed separately.

### Always-On Display

AOD has an independent master switch and supports the following controls where available:

- Full-screen and all-day AOD, wallpaper backdrop and status bar visibility.
- Tap gestures and lift-to-show behavior. Two-stage tap wake requires the system **Double-tap to wake** setting to be disabled so the native wake gesture does not bypass AOD.
- Fixed and initial brightness (10–300%, in 10% steps; 100% = native value 80), plus running brightness multiplier.
- Use the system AOD settings for the native battery percentage, where available.

### Monitoring

Use **Show refresh rate** to toggle Android’s refresh-rate overlay (requires root). In the **Diagnostics** card, view rate limits, active policies, hook status and loaded build information without root. Use **Refresh** to reload stored reports or **Export** to save a timestamped TXT file. The interface supports Material You colors on Android 12 and newer.

**Startup → Boot notification** in Monitoring is off by default and independent of profiles. Enable it and allow app notifications to receive a quiet, dismissible message on the next boot once the system-server adapter reports that settings have loaded. Tap it to open Monitoring.

## Installation

1. Remove any older `com.refresh165` installation (settings do not migrate).
2. Install the APK and enable **LTPO-X (COS)** in your Xposed-compatible module manager.
3. Enable the recommended scopes:
   - Android/System (`android` or `system`)
   - Settings (`com.android.settings`)
   - SystemUI (`com.android.systemui`)
   - System Launcher (`com.android.launcher`)
   - OPlus AOD (`com.oplus.aod`)
4. Reboot after installation or an APK update.
5. Configure the desired display and AOD policies in LTPO-X.

Notification shade detection is native on compatible firmware. If unavailable, enable **LTPO-X - Notification shade** in Android Accessibility settings as an optional fallback. It uses window metadata, not notification contents.

**Restart scopes** requires root and does not restart `system_server`; it is not a substitute for rebooting after an APK update. Root is also required for the Android refresh-rate overlay control.

## Known limitations

- Native LTPO downshifting depends on content, brightness and firmware. A 1 Hz idle rate is not guaranteed; 144 Hz to 1 Hz remains experimental, and 165 Hz has a firmware-dependent idle floor.
- Selected rates are ceilings, not guaranteed frame rates. Thermal limits, video playback and native display restrictions may lower them.
- Some video surfaces, transitions and AOD features may not be recognized on every firmware.
- Rendered frame rate and physical panel refresh can differ. Diagnostics reports policy limits, not physical panel measurements.
- Avoid overlapping refresh-rate or AOD controls from other modules. Battery savings vary with usage and have not been quantified across devices.

## Troubleshooting and reporting issues

Use **Profile → Troubleshooting → Reapply LTPO-X settings** to request a configuration reload. This does not guarantee that an OEM-side restriction will reset.

When reporting an issue, include the device model, complete firmware version, module/runtime versions, relevant settings, other active display modules, reproduction steps and a diagnostics export. Opening LTPO-X can change the foreground scene; check report timestamps. If needed, capture `adb shell dumpsys display` while the affected app is in the foreground. Redact private information before sharing logs.

## Builds and releases

- **Test APK:** Run **Verify and build test APK** in GitHub Actions for a trusted branch. The signed APK is uploaded as an artifact without creating a release.
- **Public release:** Update `version.properties` and the matching changelog heading, commit to the default branch and run **Build and publish release APK**, or push the matching version tag.

Updates require a compatible version code and the same signing key. Only build trusted code with release signing secrets.

### Source layout

Java files are grouped beneath `module/src/com/ltpoxcos/` into `policies/{display,aod,interaction}`, `config`, `diagnostics`, `lifecycle`, `integrations`, `ui`, and the existing `components`, `panels`, `texts` and `xp` folders. Physical moves intentionally preserve the Java package and Xposed/manifest class identities.

## Credits and license

- [MaZaGnGy](https://github.com/MaZaGnGy/Screen-Tuner) — previous maintainer; credited for the project's earlier work.
- [Refresh165 / wanwei1028](https://github.com/wanwei1028/Refresh165) — original project foundation. The original MIT notice is retained in [LICENSE](LICENSE).
- [Force165hz / tryptz](https://github.com/tryptz/Force165hz-Oneplus-15-NoRoot) — refresh-rate implementation reference.
- **FreshShift** and **ColorOS AOD** — references for display, Settings, and AOD integration.
- [murongchaopin / murongruyan](https://github.com/murongruyan/murongchaopin) — display-policy research reference.
- [libxposed](https://github.com/libxposed/api) — module API dependency.

**Maintainer:** [xizt159](https://github.com/xizt159)
