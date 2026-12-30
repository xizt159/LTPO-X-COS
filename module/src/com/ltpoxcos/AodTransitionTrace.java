package com.ltpoxcos;

import android.view.View;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;

/** Temporary, read-only native lock-to-regular-AOD phase observations. */
final class AodTransitionTrace {
  private static final String VENDOR = "com.oplus.systemui.aod.";
  private static final String DISPLAY = "display.AODDisplayUtil";
  private static final String MASK = "anim.OplusAODMaskAnimController";

  private AodTransitionTrace() {}

  static void install(ClassLoader cl) {
    int bound = 0;
    bound += observe(cl, DISPLAY, "onDreamingStart", void.class, "transition-dream",
        boolean.class);
    bound += observe(cl, DISPLAY, "startOffForAODAnim", void.class, "transition-off");
    bound += observe(cl, DISPLAY, "getSMTDurationFromDreamingStartToMaskIn",
        int.class, "mask-delay");
    bound += observe(cl, DISPLAY, "getDurationForceOFF", long.class, "force-off-duration");
    bound += observe(cl, MASK, "addMaskOffForRealAodAnimation", ArrayList.class,
        "mask-build", View.class, long.class);
    bound += observe(cl, DISPLAY + "$3", "onMaskOffForRealAodInAnimationStart",
        void.class, "mask-in-start");
    bound += observe(cl, DISPLAY + "$3", "onMaskOffForRealAodInAnimationEnd",
        void.class, "mask-in-end");
    bound += observe(cl, DISPLAY + "$3", "onMaskOffForRealAodOutAnimationStart",
        void.class, "mask-out-start", long.class);
    bound += observe(cl, DISPLAY + "$3", "onMaskOffForRealAodOutAnimationEnd",
        void.class, "mask-out-end");
    bound += observe(cl, "OplusDozeServiceExImpl", "startShow", void.class, "real-show",
        boolean.class);
    AodPolicy.recordFeatureBinding("transition-trace",
        (bound == 10 ? "bound:" : "partial:") + bound + "/10");
  }

  private static int observe(ClassLoader cl, String owner, String method, Class<?> result,
      String name, Class<?>... args) {
    try {
      Method target = Class.forName(VENDOR + owner, false, cl).getDeclaredMethod(method, args);
      if (target.getReturnType() != result) return 0;
      return XposedBridge.hookMethod(target, new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
          if ((result != void.class && result != ArrayList.class) || !AodTrace.collecting()) return;
          try {
            String detail = "";
            if ("transition-dream".equals(name) || "transition-off".equals(name)) {
              detail = state(p.thisObject);
              if ("transition-dream".equals(name)) detail += " rs=" + (Boolean.TRUE.equals(p.args[0]) ? "1" : "0");
            } else if ("mask-build".equals(name)) {
              detail = "delay=" + p.args[1];
            } else if (p.args.length == 1) {
              detail = String.valueOf(p.args[0]);
            }
            AodTrace.recordTransition(name, detail);
          } catch (RuntimeException ignored) {
            // Diagnostics must not change native execution.
          }
        }

        @Override
        protected void afterHookedMethod(MethodHookParam p) {
          if ((result != int.class && result != long.class) || !AodTrace.collecting()
              || p.getThrowable() != null) return;
          try {
            AodTrace.recordTransition(name, String.valueOf(p.getResult()));
          } catch (RuntimeException ignored) {
          }
        }
      }) == null ? 0 : 1;
    } catch (Throwable unavailable) {
      return 0;
    }
  }

  private static String state(Object owner) {
    return "r=" + field(owner, "mOriginalSleepReason", int.class)
        + " proc=" + field(owner, "mAODProcessType", int.class)
        + " type=" + field(owner, "mPerformAodType", int.class)
        + " init=" + field(owner, "mIsAodProcessTypeInit", boolean.class)
        + " off=" + field(owner, "mDozeWithOffPolicy", int.class)
        + " kg=" + field(owner, "mKgShowingWhileGoingToSleep", boolean.class);
  }

  private static String field(Object owner, String name, Class<?> type) {
    try {
      Field f = owner.getClass().getDeclaredField(name);
      if (f.getType() != type) return "?";
      f.setAccessible(true);
      return type == boolean.class ? (f.getBoolean(owner) ? "1" : "0")
          : String.valueOf(f.getInt(owner));
    } catch (Throwable unavailable) {
      return "?";
    }
  }
}
