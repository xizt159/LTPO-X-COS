# LTPO-X (COS)

Adaptive refresh-rate and Always-On Display (AOD) controls for OnePlus and OPPO devices, balancing smooth interaction with native LTPO idle behavior.

**Latest release:** `1.1.0` · **Package:** `com.ltpoxcos`

[Download latest release](https://github.com/xizt159/LTPO-X-COS/releases/latest) · [Releases](https://github.com/xizt159/LTPO-X-COS/releases) · [Changelog](CHANGELOG.md)

## Compatibility

- **Firmware:** OxygenOS 16 and ColorOS 16/17. Device validation is ongoing; feature availability varies by firmware and panel.
- **Requirements:** Root and an Xposed-compatible runtime supporting libxposed API 102. Magisk or KernelSU alone is not sufficient.
- Uses native display capabilities without kernel modifications or new panel timings.

## Features

### Display

| Feature                   | Description                                                                                                                        |
| ------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| Default maximum           | Adaptive ceiling of 60, 90, 120, 144 or 165 Hz (185 Hz where supported).                                                           |
| Surface & Animation Rates | Independent rates for the launcher, lock screen, active camera, notification shade and supported animations, including Recents.    |
| Unlock boost              | Optional temporary refresh-rate and performance boost after authentication; Off leaves native behavior intact.                     |
| LTPO & Interactions       | Native adaptive idle, shorter idle timeout, low-brightness idle, keyboard 60 Hz ceiling and passive-video 30–60 Hz ceiling.        |
| Experimental 144 Hz idle  | Temporarily uses the native 120 Hz timing for low idle rates, then restores 144 Hz on interaction.                                 |
| Battery Saver Cap         | Optional 60 Hz ceiling while Android Battery Saver is active. Native Battery Saver may enforce a cap even when this option is off. |
| Per-app policies          | Individual adaptive ceilings or native system behavior.                                                                            |

Explicit app and surface rates can exceed the default maximum. Thermal, biometric and other native safety restrictions remain applicable. Recents browsing follows the launcher rate; supported entry animations follow the animation rate.

### Per-app refresh policies

Enable per-app policies in LTPO-X, then open **Settings → Display & brightness → Screen refresh rate → Supported apps**.

| Policy                       | Behavior                                                       |
| ---------------------------- | -------------------------------------------------------------- |
| Follow default (x Hz)        | Follows the configured default maximum dynamically.            |
| System                       | Preserves native app policy (including native ceilings).       |
| 60 / 90 / 120 / 144 / 165 Hz | Sets an adaptive ceiling while retaining native idle behavior. |

Requires the Settings Xposed scope. The three-dot menu applies policies to all listed apps; legacy fixed selections migrate to adaptive ceilings. For apps natively capped at 90 Hz, select **Follow default** or an explicit supported rate instead of **System**.

### Profiles

| Profile     | Default maximum | Animation rate | Unlock boost |
| ----------- | --------------: | -------------: | -----------: |
| Battery     |           90 Hz |          90 Hz |        90 Hz |
| Balanced    |          120 Hz |         120 Hz |       120 Hz |
| Performance |          165 Hz |         165 Hz |       165 Hz |
| Custom      |    User-defined |   User-defined | User-defined |

Presets retain adaptive idle. **Save as Custom** stores display and AOD settings; **Unsaved changes** shows differences from the selected profile. Per-app policies, the refresh-rate overlay and boot notification are managed separately.

### Always-On Display (AOD)

AOD has an independent master switch.

| Feature                                             | Behavior                                                                                                                                                                  |
| --------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Hide AOD wallpaper                                  | Uses a black backdrop in full-screen AOD; supported translucent clock colors use solid rendering. Native wallpaper and colors return on wake.                             |
| Brightness mode                                     | Choose **System default**, **Adaptive** or **Fixed**.                                                                                                                     |
| Two-stage tap wake                                  | Double-tap to reveal AOD, then tap once to open the lock screen. Temporarily overrides native **Double-tap to wake** on supported firmware and restores it when disabled. |
| Prevent hiding in darkness / Block lift-to-show AOD | Optional controls for native AOD hiding and motion-based reveals.                                                                                                         |
| Experimental: Partial AOD brightness                | Selects between existing native dark/light levels on supported firmware; not continuous brightness control.                                                               |
| Experimental: Shorten initial AOD                   | Reduces the initial partial-AOD transition to 1200 ms (native: 2200 ms) after power-button lock. Does not shorten the normal AOD timeout.                                 |
| Experimental: Full-screen / All-day AOD support     | Requests native capability support; select the actual style or schedule in system settings. May have no visible effect if already supported.                              |

**Brightness modes**

- **System default:** Native brightness with no module brightness override.
- **Adaptive:** Running brightness multiplier (25–300%, 100% = unchanged), plus optional dark/bright initial brightness overrides with an Auto position.
- **Fixed:** One fixed level overrides initial and running brightness. Absolute brightness sliders use 10–300% in 10% steps (100% = native level 80, not measured luminance). Previously saved valid off-grid values are retained.

Partial AOD brightness uses two native levels; Fixed partial-AOD behavior remains unverified. Use system AOD settings for battery percentage and clock/widget colors.

### Monitoring

- **Show refresh rate:** Android’s refresh-rate overlay (root required).
- **Boot notification:** Optional notification once per boot after settings load; requires notification permission and is independent of profiles.
- **Diagnostics:** View rate limits, policies, hooks and loaded build identity. Refresh or export timestamped TXT reports with saved configuration; no extra panel polling.

The interface supports Material You and marks features requiring permissions or experimental support.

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

**Restart scopes** requires root and does not restart `system_server`; always reboot after an APK update. Root also enables the refresh-rate overlay and direct opening of native refresh-rate settings (otherwise general Display settings open).

## Known limitations

- Selected rates are ceilings. Native thermal, biometric and other safety limits remain active.
- LTPO idle depends on content, brightness and firmware. A 1 Hz idle rate is not guaranteed; 144 Hz idle fallback is experimental.
- Displayed/rendered rates and actual panel refresh can differ. Diagnostics do not measure physical panel timing.
- Long-term stability and battery savings are not yet quantified; occasional freezes occurred in earlier development builds.

## Troubleshooting

- Disable conflicting display, status-bar or AOD modules and reboot if rates or idle behavior are unexpected.
- Use **Profile → Troubleshooting → Reapply LTPO-X settings** to reload configuration. If instability persists, disable LTPO-X in your Xposed manager and reboot if possible.
- Report your device, firmware, module/runtime versions, relevant settings, other active modules, reproduction steps and a Monitoring export. Opening LTPO-X can change the foreground scene; check timestamps and redact private information.

## Builds and releases

- **Test APK:** Run **Verify and build test APK** in GitHub Actions for a trusted branch. The signed APK is uploaded as an artifact without creating a release.
- **Public release:** Update `version.properties` and the matching changelog heading, commit to the default branch and run **Build and publish release APK**, or push the matching version tag.

Updates require a compatible version code and the same signing key. Only build trusted code with release signing secrets.

### Source layout

Under `module/src/com/ltpoxcos/`, `policies/` contains shared feature decisions; `firmware/` contains native adapters and capability guards. Adapters follow `FeatureAdapterVariant.java` naming, sharing OPlus/Android implementations where possible. Separate folders cover configuration, UI, Monitoring and lifecycle.

## Credits and license

- [MaZaGnGy](https://github.com/MaZaGnGy/Screen-Tuner) — previous maintainer; credited for the project's earlier work.
- [Refresh165 / wanwei1028](https://github.com/wanwei1028/Refresh165) — original project foundation. The original MIT notice is retained in [LICENSE](LICENSE).
- [Force165hz / tryptz](https://github.com/tryptz/Force165hz-Oneplus-15-NoRoot) — refresh-rate implementation reference.
- **FreshShift** and **ColorOS AOD** — references for display, Settings, and AOD integration.
- [murongchaopin / murongruyan](https://github.com/murongruyan/murongchaopin) — display-policy research reference.
- [libxposed](https://github.com/libxposed/api) — module API dependency.

**Maintainer:** [xizt159](https://github.com/xizt159)
