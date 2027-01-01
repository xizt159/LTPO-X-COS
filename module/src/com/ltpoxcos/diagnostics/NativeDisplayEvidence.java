package com.ltpoxcos;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Summarize only the already captured native dumps, never query or mutate the display. */
final class NativeDisplayEvidence {
  private NativeDisplayEvidence() {}
  private static final String UNKNOWN = "Unknown";
  private static final String NUMBER = "[0-9]+(?:\\.[0-9]+)?";
  private static final Pattern DEVICE = Pattern.compile(
      "^\\s*DisplayDeviceInfo\\{\"[^\"]+\": uniqueId=\"local:[0-9]+\",.*?\\bmodeId ([0-9]+), renderFrameRate (" + NUMBER + "),");
  private static final Pattern MODE = Pattern.compile(
      "\\{id=([0-9]+),[^{}]*?\\bfps=(" + NUMBER + "),");
  private static final Pattern SWITCH = Pattern.compile(
      "TouchIdle switch: (true|false) hw: (true|false) sw: (true|false) adfr: (true|false)");
  private static final String[] FLAGS = {
    "TouchIdleKeepHight", "TouchIdleShouldPause", "TouchIdleShouldPauseForce",
    "TouchIdleHwBacklightEnough", "TouchIdleHwBacklightRangeIn", "OtiHistSwitch",
    "OtiHistDataSwitch", "OtiHistEnable", "IsDarkMode", "mTouchIdleHwNitExitHbm",
    "mIsDefectPanel", "TouchIdleaAdfrToHw", "ADFRDirectorShouldPause"
  };
  private static final String[] LABELS = {
    "Keep high", "Pause", "Force pause", "Backlight sufficient", "Backlight in range",
    "Histogram switch", "Histogram data switch", "Histogram enabled", "Dark mode",
    "Hardware nit exit HBM", "Defect panel", "ADFR to HW", "ADFR director pause"
  };

  // These scalar keys precede the app-specific lists in the inspected COS17 bean.
  private static final String[] BEAN_BOOLS = {"mEnable", "mHwEnable", "mSwEnable", "mAdfrEnable", "mDarkmode_enable"};
  private static final String[] BEAN_NUMBERS = {"mTimeOut", "mContentGapMs", "mNitLimit",
      "mPwmNitLimit", "mLowestRate", "mSpecialFps"};

  static String summarize(String display, boolean displayComplete, String vrr, boolean vrrComplete) {
    StringBuilder result = new StringBuilder();
    result.append(MonitoringTexts.NATIVE_SNAPSHOT_NOTE);
    String[] rates = displayComplete ? displayRates(display) : new String[]{UNKNOWN, UNKNOWN, UNKNOWN};
    result.append("\nDisplay mode ID: ").append(rates[0])
        .append("\nDisplay mode nominal rate: ").append(rates[1])
        .append("\nDisplay reported render rate: ").append(rates[2]);
    if (!displayComplete) result.append("\nDisplay dump incomplete.");
    Map<String, String> flags = vrrComplete ? vrrFlags(vrr) : new LinkedHashMap<>();
    result.append("\nTouch-idle global / HW / SW / ADFR: ")
        .append(value(flags, "global")).append(" / ").append(value(flags, "hw"))
        .append(" / ").append(value(flags, "sw")).append(" / ").append(value(flags, "adfr"));
    for (int i = 0; i < FLAGS.length; i++) {
      result.append('\n').append(LABELS[i]).append(": ").append(value(flags, FLAGS[i]));
    }
    result.append("\nNative special timeout (ms): ").append(value(flags, "TouchIdleSpecialTimeOut"));
    result.append("\nNative bean enable / HW / SW / ADFR: ")
        .append(value(flags, "mEnable")).append(" / ").append(value(flags, "mHwEnable"))
        .append(" / ").append(value(flags, "mSwEnable")).append(" / ").append(value(flags, "mAdfrEnable"))
        .append("\nNative bean timeout / content gap (ms): ").append(value(flags, "mTimeOut"))
        .append(" / ").append(value(flags, "mContentGapMs"))
        .append("\nNative bean nit / PWM nit limit: ").append(value(flags, "mNitLimit"))
        .append(" / ").append(value(flags, "mPwmNitLimit"))
        .append("\nNative bean lowest rate / special FPS: ").append(value(flags, "mLowestRate"))
        .append(" / ").append(value(flags, "mSpecialFps"))
        .append("\nNative bean dark-mode enable: ").append(value(flags, "mDarkmode_enable"));
    if (!vrrComplete) result.append("\nVRR dump incomplete.");
    return result.append("\nPhysical panel idle / residency: Unverified").toString();
  }

  private static String value(Map<String, String> fields, String key) {
    return fields.getOrDefault(key, UNKNOWN);
  }

  private static void put(Map<String, String> fields, String key, String value) {
    String old = fields.putIfAbsent(key, value);
    if (old != null && !old.equals(value)) fields.put(key, UNKNOWN);
  }

  private static String rate(String raw) {
    try {
      float hz = Float.parseFloat(raw);
      return Float.isFinite(hz) && hz > 0 && hz <= 1000 ? DiagnosticRate.label(raw) : UNKNOWN;
    } catch (NumberFormatException ignored) { return UNKNOWN; }
  }

  private static String[] displayRates(String dump) {
    String[] unavailable = {UNKNOWN, UNKNOWN, UNKNOWN};
    String[] answer = null;
    if (dump == null) return unavailable;
    for (String line : dump.split("\\r?\\n")) {
      Matcher device = DEVICE.matcher(line);
      // Names are localized; use native local ID, internal type and default-display flag.
      if (!device.find() || !line.contains(", type INTERNAL,")
          || !line.contains(", FLAG_ALLOWED_TO_BE_DEFAULT_DISPLAY,")) continue;
      String id = device.group(1), render = rate(device.group(2)), nominal = UNKNOWN;
      int start = line.indexOf("supportedModes [", device.end());
      int end = start < 0 ? -1 : line.indexOf("], colorMode", start);
      if (end > start) {
        Matcher mode = MODE.matcher(line.substring(start, end));
        boolean found = false;
        while (mode.find()) {
          if (!id.equals(mode.group(1))) continue;
          String next = rate(mode.group(2));
          nominal = !found || nominal.equals(next) ? next : UNKNOWN;
          found = true;
        }
      }
      String[] next = {id, nominal, render};
      if (answer != null && !java.util.Arrays.equals(answer, next)) return unavailable;
      answer = next;
    }
    return answer == null ? unavailable : answer;
  }

  private static Map<String, String> vrrFlags(String dump) {
    Map<String, String> fields = new LinkedHashMap<>();
    if (dump == null || !dump.contains("OPlusRefreshRateService:")) return fields;
    boolean manager = false;
    int managerIndent = -1;
    for (String raw : dump.split("\\r?\\n")) {
      String line = raw.trim();
      if (line.isEmpty()) continue;
      int indent = raw.indexOf(line);
      if ("OPlusExternalRefreshRateManager:".equals(line)) {
        manager = true;
        managerIndent = indent;
        continue;
      }
      if (!manager) continue;
      if (indent <= managerIndent) { manager = false; continue; }
      Matcher switches = SWITCH.matcher(line);
      if (switches.matches()) {
        put(fields, "global", switches.group(1)); put(fields, "hw", switches.group(2));
        put(fields, "sw", switches.group(3)); put(fields, "adfr", switches.group(4));
        continue;
      }
      if (line.startsWith("TouchIdleBean: TouchIdleBean{")) {
        int start = "TouchIdleBean: TouchIdleBean{".length();
        int end = line.indexOf(", mBlackList=", start);
        // Read only the scalar prefix; skip unknown shapes and all per-app data.
        if (end > start) {
          for (String part : line.substring(start, end).split(", ")) {
            int equal = part.indexOf('=');
            if (equal < 1) continue;
            String key = part.substring(0, equal), val = part.substring(equal + 1);
            for (String name : BEAN_BOOLS)
              if (name.equals(key) && ("true".equals(val) || "false".equals(val))) put(fields, key, val);
            for (String name : BEAN_NUMBERS)
              if (name.equals(key) && val.matches("-?[0-9]{1,9}")) put(fields, key, val);
          }
        }
        continue;
      }
      int colon = line.indexOf(':');
      if (colon < 0) continue;
      String key = line.substring(0, colon);
      String val = line.substring(colon + 1).trim();
      if ("TouchIdleSpecialTimeOut".equals(key) && val.matches("-?[0-9]{1,9}"))
        put(fields, key, val);
      for (String flag : FLAGS) {
        if (flag.equals(key) && ("true".equals(val) || "false".equals(val)))
          put(fields, key, val);
      }
    }
    return fields;
  }
}
