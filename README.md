# LTPO-X (COS)

Adaptive refresh-rate and Always-On Display (AOD) controls designed specifically for OnePlus and OPPO devices running OxygenOS 16 or ColorOS 16/17. LTPO-X combines smooth interaction with native LTPO downshifting to balance responsiveness and battery efficiency.

**Version:** `1.1.0` · **Package:** `com.ltpoxcos`

[Download latest release](https://github.com/xizt159/LTPO-X-COS/releases/latest) · [Releases](https://github.com/xizt159/LTPO-X-COS/releases) · [Changelog](CHANGELOG.md)

## Compatibility

- Rooted OnePlus or OPPO device with an Xposed-compatible runtime supporting libxposed API 102. Magisk or KernelSU alone is not sufficient.
- **Target firmware:** OxygenOS 16 and ColorOS 16/17.
- **Tested:** OnePlus 15 CPH2747 on OxygenOS 16.1.0, firmware `CPH2747_16.0.10.601(EX01)`. ColorOS 17 on CPH2745 is the original reference platform; full v1.1.0 regression testing on other firmware is pending.
- Feature availability depends on the native display and AOD implementation. Other devices are not verified; experimental adapters may remain inactive on unsupported firmware.
- LTPO-X does not modify the kernel or install new panel timings.

## Features

### Display

| Feature                   | Description                                                                                                                                     |
| ------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| Default maximum           | Adaptive ceiling of 60, 90, 120, 144 or 165 Hz (185 Hz where supported).                                                                        |
| Surface & Animation Rates | Independent rates for the launcher, lock screen, active camera, notification shade and supported animations, including Recents.                 |
| Unlock boost              | Optional temporary refresh-rate and performance boost after authentication; Off leaves native behavior intact.                                  |
| LTPO & Interactions       | Native adaptive idle, shorter idle timeout, low-brightness idle, keyboard 60 Hz ceiling and System / Battery / Cinema video refresh-rate modes. |
| Experimental 144 Hz idle  | Temporarily uses the native 120 Hz timing for low idle rates, then restores 144 Hz on interaction.                                              |
| Battery Saver Cap         | Optional 60 Hz ceiling while Android Battery Saver is active. Native Battery Saver may enforce a cap even when this option is off.              |
| Per-app policies          | Individual adaptive ceilings or native system behavior.                                                                                         |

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
| Battery     |           90 Hz |          90 Hz |        90 Hz |
| Balanced    |          120 Hz |         120 Hz |       120 Hz |
| Performance |          165 Hz |         165 Hz |       165 Hz |
| Custom      |    User-defined |   User-defined | User-defined |

Presets retain adaptive idle and preserve settings outside their display configuration. **Save as Custom** stores a restorable configuration, including AOD and the display master switch. **Unsaved changes** shows relevant differences from the selected profile; inactive AOD brightness values remain remembered. The per-app list, Android refresh-rate overlay and boot notification are managed separately.

### Always-On Display (AOD)

AOD has an independent master switch.

| Feature                                             | Behavior                                                                                                                                                                            |
| --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Hide AOD wallpaper                                  | Uses a black backdrop in full-screen AOD; the lock-screen wallpaper returns on wake. Wallpaper-derived clock colors may remain.                                                     |
| Brightness mode                                     | Choose **System default**, **Adaptive** or **Fixed**.                                                                                                                               |
| Two-stage tap wake                                  | Double-tap to reveal AOD, then tap once to open the lock screen. Disable the native **Double-tap to wake** setting for this feature.                                                |
| Prevent hiding in darkness / Block lift-to-show AOD | Optional controls for native AOD hiding and motion-based reveals.                                                                                                                   |
| Experimental: Partial AOD brightness                | Selects between existing native dark/light levels on supported firmware; not continuous brightness control.                                                                         |
| Experimental: Shorten initial AOD                   | Reduces the initial transition delay after power-button lock in partial, power-saving AOD on supported firmware. Does not skip the initial phase or shorten the normal AOD timeout. |
| Experimental: Full-screen / All-day AOD support     | Requests native capability support; select the actual style or schedule in system settings. May have no visible effect if already supported.                                        |

**Brightness modes**

- **System default:** Native brightness with no module brightness override.
- **Adaptive:** Running brightness multiplier (25–300%, 100% = unchanged), plus optional dark/bright initial brightness overrides with an Auto position.
- **Fixed:** One fixed level overrides initial and running brightness. Absolute brightness sliders use 10–300% in 10% steps (100% = native level 80, not measured luminance). Previously saved valid off-grid values are retained.

Full-screen brightness control is verified on the tested device. Partial AOD brightness is experimental: supported hardware uses two native levels, and Fixed partial-AOD behavior needs further validation. Use the system AOD settings for native battery percentage and clock/widget colors.

### Monitoring

- **Show refresh rate:** Toggle Android’s refresh-rate overlay (root required); a small loading indicator is shown until the current system state is available.
- **Startup → Boot notification:** Optional, off by default and independent of profiles. Allow notifications before rebooting; a quiet, dismissible message appears after confirmed settings loading, at most once per boot. Tap it to open Monitoring. If notification permission or the startup channel is disabled, the toggle turns off when the app returns to the foreground. Allow notifications in Android settings and explicitly enable the feature again.
- **Diagnostics:** View rate limits, active policies, hook status and loaded build identity without root. **Refresh** reloads stored reports; **Export** saves a complete timestamped TXT file. No extra panel polling is started by Refresh.

The interface supports Material You colors on Android 12 and newer, consistent feature rows and a short per-switch cooldown to prevent accidental repeated changes. Badges identify features needing direct root access, Accessibility or notification permission, and experimental features.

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

**Restart scopes** requires root and does not restart `system_server`; it is not a substitute for rebooting after an APK update. Root is also required for the Android refresh-rate overlay control and for opening the dedicated native refresh-rate and Supported apps screens directly. If direct opening fails, LTPO-X falls back to general Display settings.

## Known limitations

- Native LTPO downshifting depends on content, brightness and firmware. A 1 Hz idle rate is not guaranteed; 144 Hz to 1 Hz remains experimental, and 165 Hz has a firmware-dependent idle floor.
- Selected rates are ceilings, not guaranteed frame rates. Thermal limits, video playback and native display restrictions may lower them.
- Video modes: System default adds no video-specific ceiling; Battery keeps the original up-to-60 Hz idle playback policy; experimental Cinema chooses a cadence-compatible ceiling from confirmed seamless physical modes. Unsupported or uncertain cadence falls back to normal policy; native limits and touch restoration still apply.
- Some video surfaces, transitions and AOD features may not be recognized on every firmware.
- Rendered frame rate and physical panel refresh can differ. Diagnostics reports policy limits, not physical panel measurements.
- Earlier development builds exhibited occasional display/boot freezes. Recent device tests passed, but the cause has not been conclusively isolated; longer-term stability testing is pending.
- Avoid overlapping refresh-rate or AOD controls from other modules. The standby optimizations reduce unnecessary work; actual battery and deep-sleep improvements have not yet been quantified.

## Troubleshooting and reporting issues

Use **Profile → Troubleshooting → Reapply LTPO-X settings** to request a configuration reload. This does not guarantee that an OEM-side restriction will reset. To recover from recurring boot or display instability, disable the module in your Xposed manager and reboot if possible; do not repeatedly reproduce a freeze.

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
