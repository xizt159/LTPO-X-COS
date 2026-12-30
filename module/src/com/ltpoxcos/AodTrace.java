package com.ltpoxcos;

import android.content.Context;
import android.os.SystemClock;
import com.ltpoxcos.xp.XC_MethodHook;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/** Temporary passive AOD investigation. No polling, wake requests or native state changes. */
final class AodTrace {
  private static final int MAX_EVENTS = 240;
  private static final int MAX_RECENT = 28;
  private static final int MAX_REPORTS = 8;
  private static final int MAX_TRANSITIONS = 18;
  private static final String VENDOR = "com.oplus.systemui.aod.";
  private static final ArrayDeque<String> recent = new ArrayDeque<>();
  private static final ArrayDeque<String> transitions = new ArrayDeque<>();
  private static final Map<String, Integer> counts = new LinkedHashMap<>();
  private static volatile int events;
  private static int reports;
  private static long first = -1;
  private static volatile boolean enabled = true;

  private AodTrace() {}

  static boolean collecting() {
    return enabled && events < MAX_EVENTS && Config.snapshotReady();
  }

  static void record(String name, String detail) {
    record(name, detail, false);
  }

  static void recordTransition(String name, String detail) {
    record(name, detail, true);
  }

  private static void record(String name, String detail, boolean transition) {
    if (!collecting()) return;
    try {
      synchronized (AodTrace.class) {
        if (!enabled || events >= MAX_EVENTS) return;
        long now = SystemClock.elapsedRealtime();
        if (first < 0) first = now;
        String line = (now - first) + "ms " + name + " " + detail;
        if (line.length() > 80) line = line.substring(0, 80);
        ArrayDeque<String> buffer = transition ? transitions : recent;
        if (buffer.size() == (transition ? MAX_TRANSITIONS : MAX_RECENT)) buffer.removeFirst();
        buffer.addLast(line);
        counts.put(name, counts.getOrDefault(name, 0) + 1);
        events++;
      }
    } catch (RuntimeException ignored) {
      // Diagnostic bookkeeping must never affect the native path.
    }
  }

  static String config() {
    return "aod=" + Config.on("aod")
        + " run=" + Config.aod("running_brightness")
        + ":" + Config.number("multiplier", 100, 25, 300)
        + " fixed=" + Config.aod("fixed_brightness")
        + ":" + Config.number("fixed", 80, 2, 255);
  }

  static String snapshot() {
    synchronized (AodTrace.class) {
      String header = "aodTrace=1,events=" + events + "/" + MAX_EVENTS
          + ",reports=" + reports + "/" + MAX_REPORTS + ",counts=" + counts;
      if (!transitions.isEmpty())
        header += "\ntransitionTrace (same relative ms):\n" + String.join("\n", transitions);
      // Keep native phase evidence and the newest regular events inside the export budget.
      ArrayDeque<String> tail = new ArrayDeque<>();
      int length = header.length();
      java.util.Iterator<String> it = recent.descendingIterator();
      while (it.hasNext()) {
        String line = it.next();
        if (length + line.length() + 1 > 3400) break;
        tail.addFirst(line);
        length += line.length() + 1;
      }
      return header + "\n" + String.join("\n", tail);
    }
  }

  // End of a native dream, typically as the user wakes to export. The existing reporter coalesces
  // adjacent writes and performs them away from the vendor callback. No new timers are installed.
  static void publishOnDreamStop() {
    try {
      Context context = Config.context();
      if (context == null || !Config.snapshotReady()) return;
      synchronized (AodTrace.class) {
        if (!enabled || events == 0) return;
        reports++;
        if (reports >= MAX_REPORTS || events >= MAX_EVENTS) enabled = false;
      }
      String report = "aodDiagnostics=4," + AodPolicy.hookStatus() + "\n" + snapshot();
      // ConfigProvider accepts at most 4096 characters.
      DiagnosticsReporter.publish(context, "systemui",
          report.length() <= 4096 ? report : report.substring(0, 4096));
    } catch (RuntimeException ignored) {
    }
  }

  static void install(ClassLoader cl) {
    int bound = 0;
    bound += observe(cl, "OplusDozeServiceExImpl", "onDreamingStarted", "dream-start", boolean.class);
    bound += observe(cl, "OplusDozeServiceExImpl", "onDreamingStopped", "dream-stop");
    bound += observe(cl, "display.AODDisplayUtil", "setOriginalSleepReason", "sleep-reason", int.class);
    bound += observe(cl, "display.AODDisplayUtil", "onScreenStateChanged", "screen-state", int.class);
    bound += observe(cl, "OplusDozeServiceExImpl", "setDozeScreenState", "doze-state", int.class);
    bound += observe(cl, "display.SmoothTransitionController",
        "prepareSmtWhileGoingToSleepEarly", "transition-prepare");
    bound += observe(cl, "aodclock.off.AodClockLayout", "showClock", "show-clock", int.class);
    bound += observe(cl, "aodclock.off.AodClockLayout", "hideClock", "hide-clock", int.class);
    bound += observe(cl, "aodclock.off.AodClockLayout", "startShowAod", "start-show");
    bound += observe(cl, "aodclock.constant.AodData", "setAodIsInShow", "show-state", boolean.class);
    bound += observe(cl, "aodclock.off.AodUpdateManager", "setHideAlarm", "hide-alarm");
    bound += observe(cl, "aodclock.off.AodUpdateManager", "setShowClockFromAwake",
        "from-awake", boolean.class);
    bound += observe(cl, "display.BaseDisplayUtil", "setDozeScreenBrightness",
        "vendor-display", float.class, int.class);
    bound += observe(cl, "OplusDozeServiceExImpl", "setDozeScreenBrightness", "vendor-int", int.class);
    bound += observe(cl, "OplusDozeServiceExImpl", "setBrightnessForFallbackStrategy",
        "vendor-fallback", int.class);
    bound += observe(cl, "sensor.backlight.OplusWorkShopAODLightController", "setAodBrightness",
        "workshop-int", int.class);
    AodPolicy.recordFeatureBinding("aod-trace", (bound == 16 ? "bound:" : "partial:") + bound + "/16");
    AodTransitionTrace.install(cl);
  }

  private static int observe(ClassLoader cl, String owner, String method, String name,
      Class<?>... args) {
    // These are optional signature-verified observers, not required functional adapter bindings.
    try {
      java.lang.reflect.Method target = Class.forName(VENDOR + owner, false, cl)
          .getDeclaredMethod(method, args);
      if (target.getReturnType() != void.class) return 0;
      return com.ltpoxcos.xp.XposedBridge.hookMethod(target, new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
          if (!collecting()) return;
          try {
            String detail = java.util.Arrays.toString(p.args);
            if ("dream-start".equals(name)) detail += " " + config();
            record(name, detail);
          } catch (RuntimeException ignored) {
          }
        }

        @Override
        protected void afterHookedMethod(MethodHookParam p) {
          if ("dream-stop".equals(name) && p.getThrowable() == null) publishOnDreamStop();
        }
      }) == null ? 0 : 1;
    } catch (Throwable unavailable) {
      return 0;
    }
  }
}
