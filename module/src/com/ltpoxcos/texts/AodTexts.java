package com.ltpoxcos;

/** User-facing wording; no configuration keys or runtime policy. */
final class AodTexts {
  static final String ENABLE = "Enable AOD features";
  static final String TWO_STAGE_TAP = "Two-stage tap wake";
  static final String BLOCK_LIFT = "Block lift-to-show AOD";
  static final String DARK_VISIBLE = "Prevent hiding in darkness";
  static final String BRIGHTNESS_MODE = "Brightness mode";
  static final String FULL_SCREEN_SUPPORT = "Full-screen AOD support";
  static final String ALL_DAY_SUPPORT = "All-day AOD support";
  static final String HIDE_WALLPAPER = "Hide AOD wallpaper";
  static final String SHORTEN_INITIAL = "Shorten initial AOD";
  static final String PARTIAL_LIGHT = "Partial AOD brightness";
  static final String SECTION_MASTER = "Always-On Display";
  static final String ENABLE_DESC = "Independent of display and refresh adjustments";
  static final String SECTION_APPEARANCE = "Appearance";
  static final String HIDE_WALLPAPER_DESC = "Use a black AOD backdrop instead of the full-screen wallpaper";
  static final String WALLPAPER_INFO = "On supported firmware and clock styles, AOD uses fixed black/white clock colors. The lock screen keeps its original wallpaper and colors; unsupported clock styles may retain wallpaper-derived colors.";
  static final String SECTION_BEHAVIOR = "Behavior";
  static final String DARK_VISIBLE_DESC = "Keep AOD visible through the low-light hiding path";
  static final String TWO_STAGE_TAP_DESC = "Double-tap to reveal AOD, then tap once to open the lock screen.";
  static final String TWO_STAGE_TAP_INFO = "Temporarily disables native Double-tap to wake on supported firmware. The previous setting is restored when this feature is disabled, unless you changed it. If automatic management is unavailable, turn off native Double-tap to wake manually.";
  static final String BLOCK_LIFT_DESC = "Prevent motion from revealing AOD; tap gestures still work";
  static final String SHORTEN_INITIAL_DESC = "Try a shorter transition after power-button lock in partial, power-saving AOD on supported firmware.";
  static final String BRIGHTNESS_MODE_DESC = "Choose native, adaptive or constant AOD brightness";
  static final String MODE_SYSTEM = "System default";
  static final String MODE_ADAPTIVE = "Adaptive";
  static final String MODE_FIXED = "Fixed";
  static final String FIXED_INFO = "Fixed brightness overrides both initial and adaptive brightness. 100% = level 80. Partial AOD may not visibly respond on some firmware.";
  static final String ADAPTIVE_INFO = "Running brightness scales the native level. Initial brightness overrides the starting level only. Partial AOD may not visibly respond on some firmware.";
  static final String PARTIAL_LIGHT_DESC = "Use native dark/light levels in partial AOD on supported firmware. Not a continuous adjustment.";
  static final String SECTION_COMPATIBILITY = "Compatibility";
  static final String COMPATIBILITY_INFO = "These overrides may have no visible effect if the firmware already supports the feature.";
  static final String FULL_SCREEN_SUPPORT_DESC = "Request panoramic AOD capability; choose the actual style in system settings";
  static final String ALL_DAY_SUPPORT_DESC = "Expose the native all-day option where supported; does not select it";
  static final String SLIDER_REFERENCE = "Reference: 100% = level 80";
  static final String SLIDER_DEFAULT = "Default: ";
  static final String FIXED_BRIGHTNESS = "Fixed brightness";
  static final String RUNNING_BRIGHTNESS = "Running brightness";
  static final String INITIAL_DARK = "Initial brightness (dark)";
  static final String INITIAL_LIGHT = "Initial brightness (light)";
  static final String TAB = "AOD";
  static final String TAB_ACCESSIBILITY = "Always-on Display";

  private AodTexts() {}
}
