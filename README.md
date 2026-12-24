# LTPO-X (COS)

Adaptive refresh-rate policies and Always-On Display controls for compatible OnePlus and OPPO devices running OxygenOS or ColorOS.

**Current release:** `1.0.6` · **Package:** `com.ltpoxcos`

[Download APK](https://github.com/xizt159/LTPO-X-COS/releases/latest) · [Releases](https://github.com/xizt159/LTPO-X-COS/releases) · [Changelog](CHANGELOG.md)

## Compatibility

- Compatible OnePlus and OPPO devices depend on their model, firmware, and vendor display APIs.
- Reference device: OnePlus 15 / CPH2745 on ColorOS 17. OxygenOS 16 has also been reported working.
- Requires a rooted device with an Xposed-compatible runtime that supports modern libxposed API 102. Magisk or KernelSU alone is not a substitute for that runtime.
- The module changes Android/OEM Java behavior; it does not install panel timings or modify the kernel.

## Display and refresh rate

| Feature                   | Behavior                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| ------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Profile                   | One-tap **Battery** (120 Hz max, active camera and notification shade capped at 90 Hz, supported animations capped at 90 Hz, 1 Hz idle, safe caps on) or **Performance** (165 Hz, animations at 165 Hz) preset. Manual edits switch to Custom; **Save Current** stores a restorable Custom profile, and selecting it restores the saved settings.                                                                                                                    |
| Default maximum           | Choose 60, 90, 120, 144, or 165 Hz; 185 Hz is offered when supported by the device. Applies to apps without a more specific rate; explicit per-app/surface/launcher/animation rates can exceed it. LTPO can still lower the rate while idle.                                                                                                                                                                                                                         |
| System display setting    | Enabling Display adjustments selects High (165 Hz); disabling it restores the prior setting. This does not guarantee every app renders at 165 fps; firmware app limits and frame pacing may still lower it.                                                                                                                                                                                                                                                          |
| Battery Saver cap         | Optional 60 Hz maximum while the device's own Battery Saver is active; adaptive LTPO idle remains available.                                                                                                                                                                                                                                                                                                                                                         |
| Surface & animation rates | Independent rates for the lock screen, actively used camera, notification shade, and home launcher. Camera limiting follows Android's camera-active signal in the fullscreen foreground app, so camera settings pages are not capped when the sensor is idle; compatible in-app cameras are included. Explicit selections can exceed the default maximum; the lock-screen rate is held for wake and 900 ms after unlock. Always-On Display remains phone-controlled. |
| Adaptive idle             | 60/90/120/144 Hz modes can reach 1 Hz when firmware permits. At 165 Hz, the idle floor varies by firmware (about 33–55 Hz). The 144-to-1 Hz path remains experimental.                                                                                                                                                                                                                                                                                               |
| Animation rate            | Off or a 60/90/120/144/165 Hz ceiling for supported launcher/transition animations. Can exceed default max; active surface/app, Battery Saver, and thermal limits still constrain it.                                                                                                                                                                                                                                                                                |
| Other controls            | Low-brightness idle, recognized idle tables, shorter idle timeout, passive-video ceiling, and fixed interaction rate. The keyboard's 60 Hz ceiling lifts during scrolling, returns after 500 ms idle, and releases 100 ms after the keyboard hides.                                                                                                                                                                                                                  |

Thermal and other higher-priority system restrictions can still limit the actual refresh rate.
During sustained static content, the experimental 144 Hz idle path samples less often; touch still immediately releases its idle cap.

### Experimental OnePlus 15 transitions

The test-APK-inspired dynamic animation and fingerprint handoff adapters are experimental and
require an exact Android-reported build match: CPH2745 / `CPH2745_17.0.2.301` / SDK 37 or CPH2747 /
`CPH2747_16.0.10.601` / SDK 36. Other builds retain the existing policy. A matching build can still
skip an adapter if its private interface or vote state differs. The dynamic adapter supports 60,
90, 120 and 165 Hz requests; 144 Hz remains native. It respects configured rates and skips protected,
locked, hot, or Battery Saver conditions. The fingerprint handoff is bounded and does not remove
thermal or fingerprint votes.

These adapters have not been tested on either device in this version. Back up settings and ensure
you can disable the module through your Xposed manager and reboot if a test build causes display or
unlock issues.

## Per-app refresh policies

Open **Settings → Display & brightness → Screen refresh rate → Supported apps**.

| Policy                        | Meaning                                                                                                                   |
| ----------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| Fixed 60/90/120/144/165 Hz    | On supported builds, pins the selected vendor app rate while the app is foreground. May use more power during active use. |
| Variable 60/90/120/144/165 Hz | Sets an interaction ceiling while keeping native adaptive idle.                                                           |
| Follow current                | Follows LTPO-X's selected maximum rate.                                                                                   |
| System default                | Removes the app-specific policy.                                                                                          |

LTPO-X attempts to release the vendor request on app switch, screen-off, or when another policy lowers the rate. Failed vendor operations are retried up to five times with backoff; Diagnostics reports if release ultimately fails. Variable policies do not use this request and retain native adaptive idle. Keyboard, video, thermal, and system limits still take precedence. Builds without the vendor interface continue using LTPO-X's Android display-policy vote.

The three-dot menu can apply a policy to all listed apps, clear LTPO-X overrides, or follow the current maximum rate. Disabling the per-app policy switch retains saved selections without applying them. The **Settings** Xposed scope is required for these choices to appear. If some app or system UI remains capped, try **Fixed 165 Hz** for that app; on some firmware, **Standard** system mode may avoid vendor caps that remain in **High** mode.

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

## Installation

1. Remove an older `com.refresh165` installation before installing this package; its settings do not migrate.
2. Install the release APK and enable **LTPO-X (COS)** in a compatible module manager.
3. Enable the recommended scopes: Android/System (`android` or `system`), Settings (`com.android.settings`), SystemUI (`com.android.systemui`), System Launcher (`com.android.launcher`), and OPlus AOD (`com.oplus.aod`).
4. Reboot after installing or updating the APK.
5. LTPO-X manages the selected maximum regardless of the system refresh mode.
6. To apply a notification-shade rate, optionally enable **LTPO-X - Notification shade** in Android Accessibility settings. It checks system-window metadata only and does not read notifications.

The in-app **Restart scopes** action requires root and does not reload `system_server`; it does not replace a full reboot after an APK update. Root is also required to change Android's refresh-rate overlay indicator.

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
| Other modules       | Xposed modules or OEM tools that also change refresh-rate policy, display votes, or AOD may conflict; avoid overlapping controls. |

## Reporting issues

Include the device model, complete firmware version, module/runtime versions, enabled features, selected system and LTPO-X rates, brightness, overlapping modules, and steps to reproduce. Describe whether video was fullscreen or inline and whether input was active. The app's **Diagnostics** view shows the latest sanitized hook-status snapshots without reading system logcat. Do not publish private device dumps, account data, or signing keys.

Rate status separates the LTPO-X cap and its active scene from the last resolved maximum physical and render rates, tracked modified animation votes, and configuration-load status. Reports are coalesced and saved at most once every 10 seconds per component; the latest pending status is saved afterward. Resolved maximum rates are policy limits, not measurements of the panel. Opening Diagnostics can change the foreground scene; check the report time and capture the display dump during the affected scene when possible. Animation votes marked for restoration are restored on the next compatible vendor vote callback.

For the experimental adapter, Diagnostics reports the system dynamic-frame hook, its last requested
target and acceptance result, and the fingerprint handoff state. Acceptance does not establish the
physical panel rate. Launcher-process binding and changed outcomes are logged in the Xposed log.

For deeper hook/runtime diagnosis, include the `LTPO-X-COS` startup log lines and the `LTPO-X (COS):` line from `adb shell dumpsys display`. Redact any foreground package names before sharing.

## Credits and license

- [MaZaGnGy](https://github.com/MaZaGnGy/Screen-Tuner) — previous maintainer; credited for the project's earlier work.
- [Refresh165 / wanwei1028](https://github.com/wanwei1028/Refresh165) — original project foundation. The original MIT notice is retained in [LICENSE](LICENSE).
- [Force165hz / tryptz](https://github.com/tryptz/Force165hz-Oneplus-15-NoRoot) — refresh-rate implementation reference.
- **FreshShift** and **ColorOS AOD** — references for display, Settings, and AOD integration.
- [murongchaopin / murongruyan](https://github.com/murongruyan/murongchaopin) — display-policy research reference.
- [libxposed](https://github.com/libxposed/api) — module API dependency.

**Maintainer:** [xizt159](https://github.com/xizt159)
