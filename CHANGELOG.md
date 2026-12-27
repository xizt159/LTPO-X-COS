# Changelog

## v1.1.0 — Unreleased

### Added

- Export stored diagnostics from the header to a timestamped text file with separate closing braces, blank lines between groups and no entry separators through the Android file picker.
- Report automatically generated build version, commit, UTC build time and source hash in the loaded system-server diagnostics.
- Report the loaded process ID and observed native switch requests.
- Add independent Unlock boost selection with Off and 60–165 Hz, including preset and Custom tracking.
- Offer Battery, Balanced, Performance and saved Custom profiles with adaptive LTPO and distinct default/animation targets.
- Add a no-root Diagnostics view for hook status, configuration loading, requested rates, active caps, resolved maximum rates, and vendor and animation votes. The physical panel rate remains unverified.
- Add a dedicated unlock refresh-rate and performance boost with a 1750 ms watchdog, keyguard exit detection, configuration retries and UAH/OSense or Android interaction hints.
- Report unlock hints and native idle reapplication in diagnostics.

### Changed

- Match the section information dividers in Profile and Rate Status to the existing settings sections.
- Use consistent title case for section headings and place the shared AOD brightness reference directly below the Brightness heading.
- Present notification-shade accessibility as an optional compatibility fallback, without a permission requirement on the rate selector. Show short information hints directly when they fit on one line; keep longer explanations collapsible.
- Display fixed and initial AOD brightness on a shared 10–300% scale in 10% steps (100% = native value 80), retaining raw storage and original defaults; shorten initial brightness labels.
- Simplify per-app policies to Follow default (x Hz), System and ascending adaptive ceilings; migrate legacy fixed selections.
- Rename LTPO & Interactions; set Battery animation to 90 Hz and Balanced animation to 120 Hz.
- Preserve native global refresh-mode mapping and defer configuration provider access to a worker.
- Refresh the interface with Material You colors on Android 12 and newer, collapsible Diagnostics cards, and Display, AOD, Diagnostics, and Profile dock tabs. Profile shows unsaved changes and their current values, with a dock indicator. The opaque tinted dock uses a static fade rather than live blur and blocks touches to controls underneath.
- Move Reapply to the Profile tab and simplify the header actions.
- Support unambiguous alternate OPlus animation-vote signatures and report missing or failed hook bindings across integrations.
- Reduce idle sampling during sustained static content at 144 Hz.
- Confirm compatible passive video with a shorter initial sampling interval, and back off repeated missing evidence up to four seconds. Interaction, scene, and playback changes can prompt earlier checks.
- Avoid video-specific scheduling when ineligible and skip unchanged system refresh-setting writes on configuration reload.
- Refresh notification-shade configuration on window and configuration events, while avoiding full policy refreshes for shade-state changes.
- Limit diagnostic writes and avoid reporting configuration reloads when only their counters change.
- Include in-app display, AOD, and master-switch settings in Custom profiles and unsaved-change tracking, while keeping per-app system selections and the Android refresh-rate overlay separate.
- Use a guarded 400 ms native idle timeout with a 200 ms content gap when fast idle is enabled.
- Prioritize the independently selected unlock refresh rate during eligible unlock transitions, including OEM picker and animation requests, while retaining thermal and Battery Saver restrictions.

### Fixed

- Measure information hints in their visible state so collapsed explanations do not reserve expanded height on first layout.
- Apply guarded ordinary app render and matching base-mode corrections to explicit adaptive 90/120 Hz policies as well as higher rates, preserving System and native safety votes.
- Detect focused native SystemUI notification-shade windows (type 2040) through the existing display focus/traversal hooks, retain accessibility fallback when native metadata is unavailable, and report shade lifecycle counters.
- Prevent launcher animation targets from raising an active notification-shade ceiling; include the active shade ceiling in copied display votes and report shade detection in diagnostics. Recognize additional German shade titles.
- Exclude Android Settings and fallback home activities from launcher classification so ordinary app policies remain applicable.
- Apply a bounded animation ceiling using compatible SystemUI Shell Recents controller callbacks and a permission-protected lifecycle bridge; allow the temporary ceiling over the launcher surface while preserving protected states; report binding, lifecycle counters, ceiling and suppression reason. Verified on OnePlus 15 CPH2747 (OxygenOS 16).
- Accept compatible search row holders, bridge callbacks and preference accessors for the shared app policy selector.
- Adapt recognized native 120 Hz switch requests on supported firmware when safe; Shell Recents lifecycle handling is covered by the dedicated controller integration.
- Refresh individual app policy labels without stale recycled preference rows overwriting the current selection.
- Request a matching base refresh rate for eligible explicit high-rate app policies while retaining native mode selection and safety votes.
- Start bounded animation ceilings earlier for recognized native launcher requests.
- Gate display hooks on a loaded configuration snapshot and avoid rewriting active system refresh-mode overrides.
- Apply scoped high-rate overrides to copied display votes, including matching ordinary app base-mode and rendering restrictions for explicit high-rate policies.
- Retry vendor per-app rate requests/releases up to five times with backoff; report when exhausted.
- Serialize configuration loads to prevent an older snapshot from replacing newer settings.
- Resynchronize notification-shade state after the service or configuration provider restarts, preventing a stale shade ceiling.
- Request restoration of modified animation votes when the foreground app changes and avoid reapplying a launcher vote in another app. Restoration occurs on the next compatible vendor callback.
- Allow recognized animation requests to reach the thermal-vote check when the current thermal vote predates hook installation; unknown or restrictive thermal state still prevents rewriting.
- Recognize both registered launcher package names and older numeric-suffix launcher request sources for animation votes, while retaining foreground and thermal safeguards.
- Reapply the guarded native idle configuration after OEM OTI mode is disabled to help restore adaptive idle following transitions.
- Release unlock performance hints and temporary refresh-rate overrides when the watchdog expires or safety conditions no longer permit them.

### Release

- Set version to `1.1.0` (`versionCode` `1001000`) so it installs as an update to v1.0.5.
- The release must be signed with the same key as existing installations.

## v1.0.5 — 2026-12-23

### Added

- Add the System Launcher (`com.android.launcher`) Xposed scope and dynamically recognize the active launcher for launcher-rate and animation controls.
- Log system refresh-adapter compatibility and direct AOD exact-method hook outcomes to aid diagnosis across firmware/runtime updates.

### Changed

- Make the keyboard 60 Hz ceiling responsive to scrolling: restore the normal refresh policy during movement, return to 60 Hz after 500 ms idle, and release the cap 100 ms after the keyboard hides.
- Set the Battery preset's active-camera and notification-shade ceilings to 90 Hz; include the shade rate in saved and restored Custom profiles.
- Improve settings toggle and list responsiveness while preserving scroll position and avoiding unnecessary refreshes.

### Fixed

- Apply OEM per-app refresh requests consistently for fixed and special-rate policies while preserving adaptive behavior for variable policies.
- Keep refresh and notification-shade rate settings synchronized with their saved profile state.
- Reload and reapply persisted refresh settings after unlocking following boot or sleep, without requiring a manual settings toggle.
- Clear the 144 Hz idle ceiling when a native launcher animation request arrives, allowing the configured animation rate to take effect.

### Release

- Set version to `1.0.5` (`versionCode` `1000005`) so it installs as an update to v1.0.4.
- The release must be signed with the same key as existing installations.

## v1.0.4 — 2026-12-21

### Added

- Save and restore a dedicated Custom profile; **Save Current** replaces the saved snapshot, and the current Custom settings are preserved on upgrade when Custom is active.
- Add a GitHub Releases link to the Help dialog.

### Changed

- Refine the settings interface and interaction feedback for a more consistent experience.
- Keep profile selection independent of the display-adjustment toggle; clarify Custom state and avoid redundant saves.
- Migrate the saved animation enable and cap preferences once to a single `animation_rate` value, preserving the existing setting.

### Fixed

- Refresh the Custom profile state after every setting toggle.
- Queue restoration of promoted OEM launcher-animation votes when Android Battery Saver changes state.

### Release

- Set version to `1.0.4` (`versionCode` `1000004`) so it installs as an update to v1.0.3.
- The release must be signed with the same key as existing installations.

## v1.0.3 — 2026-12-20

### Added

- Independent refresh-rate ceilings for the lock screen, camera, and optional notification shade, configurable under **System refresh rates**.
- Add an independent launcher rate and allow explicit surface, launcher, and animation rates to exceed the default maximum; Battery Saver and thermal limits remain effective.
- Keep the selected lock-screen rate ready for wake, through the screen-off animation, and for 900 ms after unlock. Always-On Display remains phone-controlled.
- Optional accessibility-based shade and Quick Settings detection. It inspects window metadata only and does not read notifications.

### Changed

- Migrate the previous combined lock-screen/camera preference once into independent lock and camera rate settings, preserving its on/off choice.
- The general rate is now the default for apps without a more specific rule; per-app, surface, launcher, and animation rates can exceed it. Battery Saver and thermal limits still apply.
- Apply the camera ceiling only while Android reports camera use by the fullscreen foreground app, including compatible in-app camera flows; camera settings pages are not capped while the sensor is idle.
- Apply the selected launcher rate to OEM app-rate requests too, so a launcher-specific rate can supersede an existing per-app ceiling.
- Improve notification-shade detection by listening for window-state changes and not requiring the shade window to hold accessibility focus.
- Reduce experimental 144 Hz idle polling: sample less often after stable content and exponentially back off when SurfaceFlinger evidence is unavailable; interaction still triggers a prompt recheck.

### Release

- Set version to `1.0.3` (`versionCode` `20014`) so it installs as an update to v1.0.2.
- The release must be signed with the same key as existing installations.

## v1.0.2 — 2026-11-30

### Added

- New one-tap **Profile** presets: **Battery** (120 Hz max, animations off, 1 Hz idle, safe caps on) and **Performance** (165 Hz, animations on); manual edits switch the preset to Custom, and it is reversible by switching presets.
- Optional **Animation rate** cap (165/120/90/60 Hz) for launcher and transition animations; default 90 Hz.
- Opt-in **vendor adapter** that pins a fixed per-app vendor refresh rate while the app is foreground (requires the Settings Xposed scope; builds without the vendor interface keep using LTPO-X's Android display-policy vote).

### Changed

- Default animation cap lowered to 90 Hz.
- Per-app **Fixed** policy clarified: pins the selected vendor app rate while foreground; may use more power during active use.
- Refactor and format module code across the codebase (no behavior change).

### Fixed

- Fix the Settings hook so per-app supported-apps choices appear.

### Release

- Set version to `1.0.2` (`versionCode` `20013`) so this fix installs as an update to v1.0.1.
- The release must be signed with the same key as existing installations.

## v1.0.1 — 2026-11-27

### Fixed

- Restore compatibility with the vendor's mode-0 **Standard (60 Hz)** setting, as used by the beta4 refresh policy. Without this sentinel, maximum-rate overrides and the Battery Saver ceiling could both be bypassed.
- Remove the requirement to select **Standard (60 Hz)**; the selected maximum and Battery Saver cap now apply regardless of the system refresh mode.
- Enforce the global maximum at display-mode priority when no explicit per-app profile is active, while keeping per-app profiles higher priority.
- Keep global and Battery Saver refresh ceilings active when optional window-scene tracking is unavailable.
- Load system-server settings immediately so refresh caps use the saved maximum and Battery Saver option.

### Changed

- Hide dependent controls while their master switch is off, give master switches separate sections, move activation guidance into **Help**, keep **Show refresh rate** in **Developer options**, align action rows with toggles using centered indicators, and open **Supported apps** and refresh-rate settings directly.
- Slightly reduce the **Restart scopes** and **Help** buttons.
- Align the header buttons with the app title and replace the selection marker with a clearer, larger chevron.

### Release

- Set version to `1.0.1` (`versionCode` `20012`) so this fix installs as an update to v1.0.0.
- The release must be signed with the same key as existing installations.

## v1.0.0 — 2026-11-27

### Added

- Added the optional **Lock screen & camera at 120 Hz** ceiling for a locked keyguard or detected foreground camera app.
- Clarified the 144 Hz idle fallback and renamed the Battery Saver control.

### Changed

- Respect the selected maximum refresh rate when mapping supported device refresh modes, including devices whose highest available mode is 144 Hz.
- Apply the optional 60 Hz Battery Saver ceiling while retaining adaptive LTPO behavior.
- Removed duplicate section headings and clarified when the 144 → 120 Hz idle option is needed for 1 Hz idle.

### Release

- Set version to `1.0.0` (`versionCode` `20011`).
- The release must be signed with the same key as existing installations to install as an update.
- Lock-screen and camera refresh behavior depends on the device's keyguard, camera-app resolution, and OEM display policy; it has not been physically validated on every supported device.

## v1.0.0-beta.5 — Beta 5 — 2026-11-22

### Changed

- Apply LTPO-X refresh-rate overrides only when the system display mode is explicitly **Standard (60 Hz)**; leave Auto and custom modes untouched.
- Simplified the maximum refresh-rate control and kept the optional 60 Hz Battery Saver cap separate.
- Enforce the selected ceiling in both display ranges and refresh-rate votes, including while Battery Saver is active.
- Offer 185 Hz when supported by the device and streamline the interface to English.

### Release

- Increased `versionCode` to `20010`.
- The release must be signed with the same key as existing installations to install as an update.

## v1.0.0-beta.4 — Beta 4 — 2026-11-10

### Changed

- Prepared the release with separate general refresh-rate and Battery Saver refresh-rate caps.
- The general cap applies whenever enabled; the Battery Saver cap applies only while Android Battery Saver is active.
- Enforced refresh-rate caps on resolved display ranges to prevent native 165Hz overrides.
- Made the app interface English-only and removed the language selector.

### Release

- Increased `versionCode` to `20009`.
- Renamed the app and Xposed module label to LTPO-X (COS) and changed its package ID to `com.ltpoxcos`. This package-ID change requires uninstalling the previous package before installing Beta 3.

## v1.0.0-beta.3 — Beta 3 — 2026-11-10

### Changed

- Added Battery Saver refresh-rate caps. The general cap applies whenever enabled; the cap applies only while Android Battery Saver is active.

### Release

- Increased `versionCode` to `20008`.
- The release must be signed with the same key as existing installations to install as an update.

## v1.0.0-beta.2 — Beta 2 — 2026-11-07

### Added

- Added an Activation toggle for Android's Show refresh rate developer option. The toggle requests root access, verifies the global setting, and reports failures.
- Added a tag-triggered GitHub release workflow that signs APKs with the configured release keystore and replaces the APK asset when rerunning the same tag.
- Added manual release workflow dispatch for rebuilding an existing version tag.

### Release

- Increased `versionCode` to `20007`.
- The release must be signed with the same key as existing installations to install as an update.

## v1.0.0-beta.1 — Beta 1 — 2026-11-06

### Added

- Native focus-change event tracking and targeted deoptimization of verified focus callers.
- Configuration-load retry for early-boot provider availability, plus loaded-build/profile diagnostics.
- Native Supported apps selectors for Fixed and Variable 165/144/120/90/60Hz, Follow current and System default.
- The same selectors in the native search results, with correct row recycling.
- Three-dot Select all…, Clear all and Follow current refresh rate actions.
- Native Restore to defaults integration clearing module overrides after confirmation.
- Independent per-app policy master; saving a profile does not enable an inactive legacy app list.
- Validated, persistent, atomic profile writes restricted to the module app and platform-signed Settings.

### Policy behavior

- Focused full-task app selects its rate; switching apps releases the previous profile.
- Fixed profiles request matching physical/render floors during ordinary use and suppress native touch-idle on a private outgoing configuration copy.
- Variable profiles allow native idle and override the global LTPO-disable choice for the selected app.
- Follow current responds to subsequent changes of the global selected rate.
- Per-app user peak votes are changed in a returned copy; native vote storage, thermal limits and fingerprint votes are preserved.
- Keyboard60 after300ms and passive video60/native30 remain higher-priority temporary policies.
- Native idle configuration is refreshed when entering/leaving a fixed hold.

### Validation and unchanged behavior

- 757 host-side assertions passed.
- Reviewed the matching Settings APK and the live99-app list/Restore to defaults menu on CPH2745_17.0.0.102(EX01).
- The development-device user confirmed that per-app policy works across all available fixed/variable choices. Variable120Hz on Gallery was independently captured with a120Hz resolved ceiling/render rate while the global selection was165Hz.
- The earlier exp5 APK was initially tested before system_server loaded its update; an additional focus-policy issue remained after reboot and prompted the Beta 1 fixes above.
- AOD code, recognized idle tables and IME delay retained from exp4.
- 144Hz-to-1Hz remains unresolved.

## v2.0.3-unified-exp4

- Added Block lift-to-show AOD for native tilt/motion reasons, preserving tap gestures.
- Added fixed AOD brightness2–255 with priority over initial/running brightness controls.
- Added AOD battery-percentage-only display.
- Added native refresh-selector up/down indicator.
- Moved Restart scopes beside Settings with a circular-arrows icon.
- Added Arabic/English strings for the new controls.
  -633 host-side assertions passed; new physical-device behavior remained pending confirmation.

## v2.0.2-unified-exp3

- Accepted identical duplicate SurfaceFlinger root records while still rejecting conflicting roots.
- Added opaque native AOD backdrop handling across supported display modes.
- Used the installed LuckyTool native keyguard status-bar condition for panoramic AOD.
- Added two taps to reveal AOD, followed by a separate tap to wake the lock screen.
- Kept native proximity/upside-down checks for wake behavior.
  -513 host-side assertions passed. The user subsequently reported all required behavior working except144Hz-to-1Hz.

## v2.0.1-unified-exp2

- Refined passive inline-video handling for supported ambient UI redraws.
- Integrated the existing ColorOS refresh-rate menu rather than adding a separate row.
- Added LTPO-X (COS) branding, English/Arabic settings and root-assisted scope restart.
- Added an experimental real120Hz idle fallback for144Hz; this was not a confirmed1Hz fix.

## v2.0.0-unified-exp1

- Combined refresh-rate and AOD controls in one APK.
- Added guarded idle-table changes for60/90/120/165Hz while retaining DC eligibility.
- Increased IME show delay to300ms.
- Integrated initial/running AOD brightness and supported panoramic/all-day controls.

## Earlier165Hz baseline

- Developed interaction165Hz with low-brightness idle, IME60 and passive video60/native30.
- The r8 keyboard entrance delay was200ms before the unified branch moved it to300ms.
