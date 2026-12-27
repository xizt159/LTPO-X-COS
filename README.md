# LTPO-X (COS)

Adaptive refresh-rate policies and Always-On Display controls for compatible OnePlus and OPPO devices running OxygenOS or ColorOS. LTPO-X aims to combine smooth interaction and animations with low refresh rates during inactivity, allowing users to prioritize battery efficiency or performance without unnecessarily forcing a high refresh rate.

**Current release:** `1.0.6` · **Package:** `com.ltpoxcos`

[Download APK](https://github.com/xizt159/LTPO-X-COS/releases/latest) · [Releases](https://github.com/xizt159/LTPO-X-COS/releases) · [Changelog](CHANGELOG.md)

## Compatibility

- Compatible OnePlus and OPPO devices depend on their model, firmware, and vendor display APIs.
- Reference device: OnePlus 15 / CPH2745 on ColorOS 17. OxygenOS 16 has also been reported working.
- Requires a rooted device with an Xposed-compatible runtime that supports modern libxposed API 102. Magisk or KernelSU alone is not a substitute for that runtime.
- The module changes Android/OEM Java behavior; it does not install panel timings or modify the kernel.

## Interface

- The bottom dock switches between **Display**, **AOD**, **Diagnostics**, and **Profile**. Controls behind the dock cannot be tapped; the area above it remains scrollable.
- On Android 12 and newer, Material You colors follow the system's wallpaper-derived palette. Older Android versions use the standard LTPO-X palette. The opaque dock has a darkened tint; on Android 12 and newer its static fade does not blur underlying content.
- The **Profile** tab shows the active profile and, when settings are unsaved, their changed values and **Save Current** button. A dot on the dock tab indicates unsaved changes; switching profiles requires confirmation. Saving stores settings in Custom, including AOD and the display master switch. Battery, Balanced and Performance preserve settings outside their display presets. Per-app selections in system settings and the Android refresh-rate overlay are not saved in profiles.
- **Diagnostics** shows the latest rate status and sanitized System server, SystemUI, and OPlus AOD reports. Tap populated card headings to expand or collapse them, or use **Refresh** to reload snapshots. Missing reports and read errors are shown in the cards.

## Display and refresh rate

| Feature                   | Behavior                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| ------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Profile                   | One-tap **Battery** (90 Hz default and animation target, 90 Hz lock/launcher/camera/shade), **Balanced** (120 Hz default and animation target), or **Performance** (165 Hz default and animation target). All retain adaptive idle and the optional 60 Hz Battery Saver cap enabled by default; surface/app and thermal constraints still apply. Manual edits switch to Custom; **Save Current** stores a restorable Custom profile, and selecting it restores the saved settings. Unsaved profile changes are highlighted and confirmed before switching. |
| Default maximum           | Choose 60, 90, 120, 144, or 165 Hz; 185 Hz is offered when supported by the device. Applies to apps without a more specific rate; explicit per-app/surface/launcher/animation rates can exceed it. LTPO can still lower the rate while idle.                                                                                                                                                                                                                                                                                                               |
| System display setting    | Enabling Display adjustments selects High (165 Hz); disabling it restores the prior setting. This does not guarantee every app renders at 165 fps; firmware app limits and frame pacing may still lower it.                                                                                                                                                                                                                                                                                                                                                |
| Battery Saver cap         | Optional 60 Hz maximum while the device's own Battery Saver is active; adaptive LTPO idle remains available.                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| Surface & animation rates | Independent rates for the lock screen, actively used camera, notification shade, and home launcher. Camera limiting follows Android's camera-active signal in the fullscreen foreground app, so camera settings pages are not capped when the sensor is idle; compatible in-app cameras are included. Explicit selections can exceed the default maximum; the lock-screen rate is held for wake, with a dedicated unlock policy taking priority during eligible unlock transitions. Always-On Display remains phone-controlled.                            |
| Unlock boost              | Off or 60/90/120/144/165 Hz, independently selectable under Surface & animation rates. Temporarily prioritizes the selected rate during eligible unlock transitions, with bounded UAH/OSense or Android interaction performance hints and a 1750 ms watchdog. Normal adaptive policies resume afterward; thermal and Battery Saver restrictions remain effective.                                                                                                                                                                                          |
| Adaptive idle             | 60/90/120/144 Hz modes can reach 1 Hz when firmware permits. At 165 Hz, the idle floor varies by firmware (about 33–55 Hz). The 144-to-1 Hz path remains experimental.                                                                                                                                                                                                                                                                                                                                                                                     |
| Animation rate            | Off or a 60/90/120/144/165 Hz ceiling for supported launcher/transition animations. Can exceed default max; active surface/app, Battery Saver, and thermal limits still constrain it.                                                                                                                                                                                                                                                                                                                                                                      |
| Other controls            | Low-brightness idle, recognized idle tables, guarded 400 ms native idle timeout (200 ms content gap), passive-video ceiling, and fixed interaction rate. The keyboard's 60 Hz ceiling lifts for page scrolling outside the keyboard, returns after 500 ms idle, and releases 100 ms after the keyboard hides. Compatible firmware uses the keyboard touchable region, with rectangular bounds as a fallback; if neither is available, it stays capped while the keyboard is detected.                                                                      |

Thermal and other higher-priority system restrictions can still limit the actual refresh rate.
During sustained static content, the experimental 144 Hz idle path samples less often; touch still immediately releases its idle cap.
Passive video needs a playing session and compatible visible video evidence (Google Photos also supports sessionless playback). After two seconds without input, a second sample can confirm playback after 500 ms. Missing evidence is retried at increasing intervals up to four seconds; touch, scene, or playback-state changes can prompt an earlier check. Some apps or video surfaces may not be recognized.
An already-active system refresh-mode override is not rewritten on configuration reload; native changes are preserved until the module is disabled or enabled again.

The optional fast native idle policy reapplies its guarded configuration when OEM OTI mode is disabled, helping restore adaptive idle after transitions. Hardware and brightness eligibility checks remain in place.

### Stability & Policy test revision

Build compatibility: all four experimental adapter source files are included for future reintegration, but their runtime integration remains disabled. The obsolete dynamic animation target call is replaced by a no-override return. Full APK build and device validation are pending.

This source revision uses the Unlock Port baseline with four presets. It preserves native global OEM mode mapping, defers configuration provider access to a worker, and does not repeatedly rewrite the active refresh-mode override. The experimental dynamic-frame, fingerprint handoff, home-return and IME-touch adapters and timed startup reconciliation are not included. Native idle, ordinary keyboard/video policies and the existing unlock boost remain included. The app-to-Recents change is limited to recognized native launcher animation votes and is not yet verified on hardware.

## Per-app refresh policies

Open **Settings → Display & brightness → Screen refresh rate → Supported apps**.

| Policy                        | Meaning                                                                                                                   |
| ----------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| Fixed 60/90/120/144/165 Hz    | On supported builds, pins the selected vendor app rate while the app is foreground. May use more power during active use. |
| Variable 60/90/120/144/165 Hz | Sets an interaction ceiling while keeping native adaptive idle.                                                           |
| Follow current                | Follows LTPO-X's selected maximum rate.                                                                                   |
| System default                | Removes the app-specific policy.                                                                                          |

LTPO-X attempts to release the vendor request on app switch, screen-off, or when another policy lowers the rate. Failed vendor operations are retried up to five times with backoff; Diagnostics reports if release ultimately fails. Variable policies do not use this request and retain native adaptive idle. Keyboard, video, thermal, and system limits still take precedence. Builds without the vendor interface continue using LTPO-X's Android display-policy vote.

The three-dot menu can apply a policy to all listed apps, clear LTPO-X overrides, or follow the current maximum rate. Disabling the per-app policy switch retains saved selections without applying them. The **Settings** Xposed scope is required for these choices to appear. The native animation vote adapter can influence recognized transition requests but does not override arbitrary app frame-rate requests. Persistent app caps may remain. If some app or system UI remains capped, try **Fixed 165 Hz** for that app; on some firmware, **Standard** system mode may avoid vendor caps that remain in **High** mode.

## Always-On Display

The AOD section has an independent master switch.

| Feature                     | Behavior                                                                 |
| --------------------------- | ------------------------------------------------------------------------ |
| Full-screen and all-day AOD | Exposes supported panoramic AOD options.                                 |
| Status bar and wallpaper    | Controls panoramic status-bar visibility and the AOD wallpaper backdrop. |
| Tap and lift                | Configures supported tap gestures and lift-to-show behavior.             |
| Brightness                  | Adjusts initial, running, or fixed AOD brightness.                       |
| Battery-only status         | Shows the battery percentage instead of the full AOD status bar.         |

Availability depends on the device's native AOD implementation.
Brightness sliders use 10-unit steps (including their exact endpoints); the multiplier defaults to
100% and uses 10% steps plus its 25% minimum. Each slider shows its default; existing saved values
are retained.

## Installation

1. Remove an older `com.refresh165` installation before installing this package; its settings do not migrate.
2. Install the release APK and enable **LTPO-X (COS)** in a compatible module manager.
3. Enable the recommended scopes: Android/System (`android` or `system`), Settings (`com.android.settings`), SystemUI (`com.android.systemui`), System Launcher (`com.android.launcher`), and OPlus AOD (`com.oplus.aod`).
4. Reboot after installing or updating the APK.
5. LTPO-X manages the selected maximum regardless of the system refresh mode.
6. To apply a notification-shade rate, optionally enable **LTPO-X - Notification shade** in Android Accessibility settings. It checks system-window metadata only and does not read notifications.

The in-app **Restart scopes** action requires root and requests a restart of running Settings, SystemUI, and OPlus AOD processes. Launcher-related policies run in `system_server`, which the action does not restart; a full reboot is still required after an APK update. Root is also required to change Android's refresh-rate overlay indicator.

The optional shade service refreshes its configuration on window events as well as configuration changes. This adds a configuration read per event and helps recover from missed configuration notifications; it does not guarantee that every firmware exposes a recognizable shade window.

## Test builds and releases

- **Signed test APK:** In GitHub Actions, run **Verify and build test APK** and select any branch in this repository. It builds that branch and uploads a signed test APK as an Actions artifact, without creating a tag or GitHub Release. Manual test builds use the release signing key, so the branch's `versionCode` must be at least the installed app's. Only run this for trusted branches because branch build code runs in a job with signing secrets. The workflow must exist on the default branch for manual dispatch; artifacts are retained for 14 days and follow repository access permissions.
- **Public release:** Update `versionName` and `versionCode` in `version.properties`, add a matching `## v<versionName>` section to `CHANGELOG.md`, commit both to the default branch, then run **Build and publish release APK** there. It builds the signed APK, creates the `v<versionName>` tag and public GitHub Release, and uses that changelog section as the release description. Alternatively, pushing a matching `v*` tag triggers the same release workflow.

## Known limitations

| Area                | Limitation                                                                                                                        |
| ------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| Idle refresh        | 1 Hz is not guaranteed in every scene; 144 Hz to 1 Hz remains experimental.                                                       |
| 165 Hz mode         | Idle floor varies between firmware versions.                                                                                      |
| System restrictions | Thermal policy and unsupported modes may reduce the requested rate.                                                               |
| Refresh measurement | The app's FPS indicator and rendered frame rate may differ from physical panel refresh.                                           |
| OEM adapters        | Baseline OEM hooks; unlock smoothness, persistent app caps and battery savings require device validation.                         |
| Other modules       | Xposed modules or OEM tools that also change refresh-rate policy, display votes, or AOD may conflict; avoid overlapping controls. |

## Reporting issues

Include the device model, complete firmware version, module/runtime versions, enabled features, selected system and LTPO-X rates, brightness, overlapping modules, and steps to reproduce. Describe whether video was fullscreen or inline and whether input was active. The **Diagnostics** dock tab shows the latest sanitized hook-status snapshots without reading system logcat; tap a card heading to expand it. Do not publish private device dumps, account data, or signing keys.

Rate status separates the LTPO-X cap and its active scene from the last resolved maximum physical and render rates, tracked modified animation votes, and configuration-load status. Reports are coalesced and saved at most once every 10 seconds per component; the latest pending status is saved afterward. Resolved maximum rates are policy limits, not measurements of the panel. Opening LTPO-X can change the foreground scene; check the report time and capture the display dump during the affected scene when possible. Animation votes marked for restoration are restored on the next compatible vendor vote callback.

Diagnostics also includes unlock hint status, fingerprint handoff state, OEM dynamic frame-request status and native idle OTI reapplication information.

The last observed adaptive app picker value is an anonymized OEM candidate, not the final display rate or the reason for a limit. It can describe an earlier app or scene.

Under **Profile → Troubleshooting**, **Reapply LTPO-X settings** requests a reload of the saved settings and policy; it does not toggle Battery Saver or guarantee that an OEM-side limit is reset. It is briefly disabled after a request to prevent repeated requests; this cooldown does not indicate that all scopes have finished applying settings.

For deeper hook/runtime diagnosis, include the `LTPO-X-COS` startup log lines and the `LTPO-X (COS):` line from `adb shell dumpsys display`. Redact any foreground package names before sharing.

## Credits and license

- [MaZaGnGy](https://github.com/MaZaGnGy/Screen-Tuner) — previous maintainer; credited for the project's earlier work.
- [Refresh165 / wanwei1028](https://github.com/wanwei1028/Refresh165) — original project foundation. The original MIT notice is retained in [LICENSE](LICENSE).
- [Force165hz / tryptz](https://github.com/tryptz/Force165hz-Oneplus-15-NoRoot) — refresh-rate implementation reference.
- **FreshShift** and **ColorOS AOD** — references for display, Settings, and AOD integration.
- [murongchaopin / murongruyan](https://github.com/murongruyan/murongchaopin) — display-policy research reference.
- [libxposed](https://github.com/libxposed/api) — module API dependency.

**Maintainer:** [xizt159](https://github.com/xizt159)

### Display & animation policy test

This revision keeps the Stability Build Fix baseline and its 400 ms native idle, 200 ms content gap, OTI handling and 1750 ms unlock boost. Ordinary foreground windows with a validated high-rate mapping and no explicit window rate request may receive a scoped 144/165 Hz override. The stock 0–120 Hz app render vote is replaced only if its runtime shape matches; native base-mode, thermal and fingerprint votes remain untouched. Recognized launcher-source animation requests while an app is foreground can apply a temporary 850 ms ceiling without replacing the native transition vote. The experimental adapters remain dormant. These changes are not yet verified on physical hardware.

### Settings refinement

Per-app selections are Follow default, System, 60, 90, 120, 144 and 165 Hz (adaptive ceilings). Legacy fixed selections migrate to the corresponding adaptive ceiling. Unlock boost is independently saved in Custom and presets (Battery 120 Hz, Balanced and Performance 165 Hz); Off disables the boost and performance hints. Existing Custom settings inherit their previous maximum on migration. Battery animation is 90 Hz and Balanced animation is 120 Hz. Actual unlock and app-to-Recents rates remain subject to unresolved native policy restrictions.
