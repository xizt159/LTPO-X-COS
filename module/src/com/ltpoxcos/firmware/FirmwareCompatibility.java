package com.ltpoxcos;

import android.os.Build;

/**
 * Existing firmware qualification rules, separated from policy and native hooks.
 * Matching a build permits the existing signature/feature checks; it does not
 * establish general compatibility with an entire OS family or device model.
 */
final class FirmwareCompatibility {
  private FirmwareCompatibility() {}

  // COS17 CPH2747 exact inspected framework/launcher build, not other suffixes.
  static boolean cos17Cph2747(String model, String display, int sdk) {
    return "CPH2747".equals(model) && sdk == 37
        && ("CPH2747_17.0.2.301".equals(display)
            || "CPH2747_17.0.2.301(EX01)".equals(display));
  }

  static boolean cos17Cph2747() {
    return cos17Cph2747(Build.MODEL, Build.DISPLAY, Build.VERSION.SDK_INT);
  }

  // The legacy dynamic-frame allowlist accepts the same prefix/suffix form
  // as before; do not broaden or tighten that historical matching rule here.
  static boolean dynamicFrameBuild(String model, String display, int sdk) {
    if (display == null) return false;
    if (cos17Cph2747(model, display, sdk)) return true;
    if ("CPH2745".equals(model) && sdk == 37)
      return buildMatches(display, "CPH2745_17.0.2.301");
    if ("CPH2747".equals(model) && sdk == 36)
      return buildMatches(display, "CPH2747_16.0.10.601");
    return false;
  }

  // Preserve the original CPH2745 incremental-build fallback separately.
  static boolean c86(String model, String display, int sdk, String incremental) {
    return "CPH2745".equals(model) && sdk == 37
        && (dynamicFrameBuild(model, display, sdk)
            || "B.R4T3.9e0c88_1d54cf4_1d4dd3d".equals(incremental));
  }

  static boolean dynamicFrameSupported(String model, String display, int sdk, String incremental) {
    return c86(model, display, sdk, incremental) || dynamicFrameBuild(model, display, sdk);
  }

  // The original AOD workshop gate uses exact model/display, not SDK.
  static boolean workshopAod(String model, String display) {
    return "CPH2747".equals(model) && "CPH2747_16.0.10.601(EX01)".equals(display);
  }

  static boolean workshopAod() {
    return workshopAod(Build.MODEL, Build.DISPLAY);
  }

  private static boolean buildMatches(String display, String prefix) {
    return display.equals(prefix) || display.startsWith(prefix + "(");
  }
}
