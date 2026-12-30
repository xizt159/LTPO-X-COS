package com.ltpoxcos;

import com.ltpoxcos.xp.*;
import java.util.ArrayList;
import java.util.List;

/** AOD brightness adapters selected by actual OEM method signatures, not OS version strings. */
final class AodBrightnessPolicy {
  private static final String SERVICE = "com.android.systemui.doze.DozeService";
  private static final ThreadLocal<Initial> INITIAL = new ThreadLocal<>();
  private static final ThreadLocal<Integer> DEPTH = new ThreadLocal<>();

  private static final class Initial {
    final int level;
    final long at = android.os.SystemClock.elapsedRealtime();

    Initial(int level) {
      this.level = level;
    }
  }

  static void install(ClassLoader cl) {
    AodPolicy.hook(
        cl,
        "com.oplus.systemui.aod.OplusDozeServiceExImpl",
        "setBrightnessBeforeDozing",
        int.class,
        new Class<?>[0],
        new XC_MethodHook() {
          @Override
          protected void afterHookedMethod(MethodHookParam p) {
            INITIAL.remove();
            if (p.getThrowable() != null || !(p.getResult() instanceof Integer)) return;
            int nativeValue = (Integer) p.getResult();
            if (Config.aod("fixed_brightness")) {
              p.setResult(AodValues.fixedInitial(nativeValue, Config.number("fixed", 80, 2, 255)));
              trace("initial", nativeValue, p.getResult(), "fixed");
              return;
            }
            if (!Config.aod(nativeValue < 40 ? "initial_dark" : "initial_bright")) {
              trace("initial", nativeValue, nativeValue, "native");
              return;
            }
            int n =
                AodValues.initial(
                    nativeValue, Config.number("dark", 80, 1, 255),
                    Config.number("bright", 160, 1, 255));
            p.setResult(n);
            INITIAL.set(new Initial(n));
            trace("initial", nativeValue, n, "initial");
          }
        });
    String status;
    try {
      status = bindTerminals(Class.forName(SERVICE, false, cl));
    } catch (Throwable error) {
      status = "adapter-error:" + error.getClass().getSimpleName();
    }
    AodPolicy.recordFeatureBinding("brightness-terminal", status);
  }

  static String bindTerminals(Class<?> service) {
    // Preserve the established ColorOS 17 terminal if present. Do not also hook its aliases.
    boolean legacy = declares(service, "setDozeScreenBrightness", float.class);
    if (legacy && bind(service, "setDozeScreenBrightness", float.class))
      return "bound:legacy-float";

    // OxygenOS 16 has two independently implemented DreamService setters. Its vendor AOD
    // initial and ambient-brightness paths call the integer setter.
    List<String> bound = new ArrayList<>();
    int matches = 0;
    for (Class<?> value : new Class<?>[] {int.class, float.class}) {
      String name = value == int.class ? "setDozeScreenBrightness" : "setDozeScreenBrightnessFloat";
      if (!declares(service, name, value)) continue;
      matches++;
      if (bind(service, name, value)) bound.add(value == int.class ? "int" : "named-float");
    }
    if (bound.isEmpty()) return matches == 0 && !legacy ? "signature-not-found" : "hook-failed";
    return (matches == bound.size() ? "bound:" : "partial:") + String.join("+", bound);
  }

  private static void trace(String channel, Object input, Object output, String mode) {
    if (!AodTrace.collecting()) return;
    try {
      AodTrace.record(channel, input + "->" + output + " " + mode
          + " mult=" + Config.number("multiplier", 100, 25, 300)
          + " fixed=" + Config.number("fixed", 80, 2, 255));
    } catch (RuntimeException ignored) {
    }
  }

  private static boolean declares(Class<?> service, String name, Class<?> value) {
    try {
      return service.getDeclaredMethod(name, value).getReturnType() == void.class;
    } catch (NoSuchMethodException unavailable) {
      return false;
    }
  }

  private static boolean bind(Class<?> service, String name, Class<?> type) {
    return AodPolicy.hook(
        service.getClassLoader(), service.getName(), name, void.class, new Class<?>[] {type},
        new XC_MethodHook() {
          @Override
          protected void beforeHookedMethod(MethodHookParam p) {
            Integer depth = DEPTH.get();
            DEPTH.set(depth == null ? 1 : depth + 1);
            // Do not scale synchronous forwarding between brightness setter variants twice.
            String channel = type == int.class ? "terminal-int"
                : name.equals("setDozeScreenBrightnessFloat") ? "terminal-float" : "terminal-legacy";
            if (depth != null) {
              trace(channel, p.args[0], p.args[0], "forwarded");
              return;
            }
            Object input = p.args[0];
            String mode = "native";
            Initial initial = INITIAL.get();
            INITIAL.remove();
            boolean fresh = initial != null
                && android.os.SystemClock.elapsedRealtime() - initial.at < 1000;
            if (type == int.class) {
              int value = (Integer) p.args[0];
              if (Config.aod("fixed_brightness")) {
                mode = "fixed";
                p.args[0] = AodValues.fixedInitial(value, Config.number("fixed", 80, 2, 255));
              } else if (!(fresh && value == initial.level) && Config.aod("running_brightness")) {
                mode = "running";
                p.args[0] = AodValues.scaleLevel(value, Config.number("multiplier", 100, 25, 300));
              }
            } else {
              float value = (Float) p.args[0];
              boolean initialValue = fresh && Math.abs(value - (initial.level - 1) / 254f) < .005f;
              if (Config.aod("fixed_brightness")) {
                mode = "fixed";
                p.args[0] = AodValues.fixed(value, Config.number("fixed", 80, 2, 255));
              } else if (!initialValue && Config.aod("running_brightness")) {
                mode = "running";
                p.args[0] = AodValues.scale(value, Config.number("multiplier", 100, 25, 300));
              }
            }
            trace(channel, input, p.args[0], mode);
          }

          @Override
          protected void afterHookedMethod(MethodHookParam p) {
            Integer depth = DEPTH.get();
            if (depth == null || depth <= 1) DEPTH.remove();
            else DEPTH.set(depth - 1);
          }
        });
  }
}
