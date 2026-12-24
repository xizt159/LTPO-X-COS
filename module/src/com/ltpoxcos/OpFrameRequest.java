package com.ltpoxcos;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Method;

/** Experimental adapter for the observed OnePlus 15 dynamic-frame-rate signature. */
final class OpFrameRequest {
  private static final boolean EXPERIMENTAL_ENABLED = false;
  private static final String FRAME_KEY = "frtc_specific_framerate";
  private static final int SWITCH = 20201, UNLOCK = 20202;
  private static final boolean SUPPORTED =
      supported(Build.MODEL, Build.DISPLAY, Build.VERSION.SDK_INT);
  private static volatile String binding = "disabled-safety";
  private static volatile int lastTarget;
  private static volatile String lastResult = "none";
  private static volatile boolean callbackFailed;

  static boolean supported(String model, String display, int sdk) {
    if (display == null) return false;
    if ("CPH2745".equals(model) && sdk == 37)
      return buildMatches(display, "CPH2745_17.0.2.301");
    if ("CPH2747".equals(model) && sdk == 36)
      return buildMatches(display, "CPH2747_16.0.10.601");
    return false;
  }

  private static boolean buildMatches(String actual, String expected) {
    return actual.equals(expected) || actual.startsWith(expected + "(");
  }

  static boolean supported() {
    return EXPERIMENTAL_ENABLED && SUPPORTED;
  }

  static void install(ClassLoader cl, boolean launcher) {
    if (!EXPERIMENTAL_ENABLED) {
      reportBinding(launcher, "disabled-safety");
      return;
    }
    if (!supported()) {
      reportBinding(launcher, "unsupported-build");
      return;
    }
    try {
      Class<?> owner =
          Class.forName("com.oplus.dynamicframerate.DynamicFrameRateManagerImpl", false, cl);
      Class<?> transaction = Class.forName("android.view.SurfaceControl$Transaction", false, cl);
      Method method =
          owner.getDeclaredMethod(
              "setFrameRateNoContextInner",
              Object.class,
              transaction,
              int.class,
              int.class,
              Bundle.class);
      if (method.getReturnType() != boolean.class) {
        reportBinding(launcher, "signature-mismatch");
        return;
      }
      XC_MethodHook.Unhook hook = XposedBridge.hookMethod(method, new XC_MethodHook() {
        @Override
        protected void beforeHookedMethod(MethodHookParam p) {
          if (callbackFailed) return;
          try {
            if (!Config.snapshotReady() || !Config.animationEnabled() || p.args.length != 5
                || p.args[1] != null || !Integer.valueOf(-1).equals(p.args[3])
                || !(p.args[2] instanceof Integer)
                || (p.args[4] != null && !(p.args[4] instanceof Bundle))) return;
            int event = (Integer) p.args[2];
            Bundle original = (Bundle) p.args[4];
            Object source = p.args[0];
            int target;
            if (launcher) {
              if (!(source instanceof Class) || !"lf".equals(((Class<?>) source).getName())
                  || original != null || (event != SWITCH && event != UNLOCK)) return;
              target = launcherTarget(event);
            } else {
              if (event != SWITCH || source == null
                  || !"com.android.server.wm.OplusRefreshRatePolicyImpl"
                      .equals(source.getClass().getName())
                  || original == null || original.getInt(FRAME_KEY, 0) != 120) return;
              target = AdaptivePolicy.dynamicAnimationTarget();
            }
            if (!supportedRate(target)
                || (original != null && original.getInt(FRAME_KEY, 0) == target)) return;
            Bundle updated = original == null ? new Bundle() : new Bundle(original);
            updated.putInt(FRAME_KEY, target);
            p.setExtra(target);
            p.args[4] = updated;
          } catch (RuntimeException | LinkageError error) {
            callbackFailed = true;
            reportBinding(launcher, "callback-error:" + error.getClass().getSimpleName());
          }
        }

        @Override
        protected void afterHookedMethod(MethodHookParam p) {
          try {
            if (!(p.getExtra() instanceof Integer)) return;
            int target = (Integer) p.getExtra();
            String result = p.getThrowable() != null ? "error"
                : Boolean.TRUE.equals(p.getResult()) ? "accepted" : "rejected";
            if (lastTarget == target && lastResult.equals(result)) return;
            lastTarget = target;
            lastResult = result;
            if (launcher) XposedBridge.log("launcher dynamic frame " + target + "Hz: " + result);
            else AdaptivePolicy.animationVoteChanged();
          } catch (RuntimeException | LinkageError error) {
            callbackFailed = true;
            reportBinding(launcher, "callback-error:" + error.getClass().getSimpleName());
          }
        }
      });
      if (hook == null) {
        reportBinding(launcher, "hook-failed");
        return;
      }
      reportBinding(launcher,
          XposedBridge.deoptimize(method) ? "bound:deoptimized" : "bound:deopt-failed");
    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
      reportBinding(launcher, "adapter-error:" + error.getClass().getSimpleName());
    }
  }

  private static int launcherTarget(int event) {
    Context context = Config.context();
    if (context == null) return 0;
    try {
      PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
      KeyguardManager keyguard =
          (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
      if (power == null || keyguard == null || !power.isInteractive() || keyguard.isKeyguardLocked()
          || power.isPowerSaveMode()
          || power.getCurrentThermalStatus() != PowerManager.THERMAL_STATUS_NONE) return 0;
    } catch (RuntimeException | LinkageError error) {
      callbackFailed = true;
      reportBinding(true, "guard-error:" + error.getClass().getSimpleName());
      return 0;
    }
    int target = Config.animationRate();
    int launcherRate = Config.launcherRate();
    if (launcherRate > 0) target = Math.min(target, launcherRate);
    else {
      AppProfiles.Rule profile = Config.profile("com.android.launcher");
      if (profile != null && profile.explicit())
        target = Math.min(target, profile.rate > 0 ? profile.rate : Config.rate());
    }
    if (event == UNLOCK && Config.lockRate() > 0)
      target = Math.min(target, Config.lockRate());
    return target;
  }

  static boolean supportedRate(int rate) {
    return rate == 60 || rate == 90 || rate == 120 || rate == 165;
  }

  private static void reportBinding(boolean launcher, String value) {
    if (launcher) XposedBridge.log("launcher dynamic frame hook: " + value);
    else {
      binding = value;
      Hook.recordBinding("animation.dynamic-frame", value);
    }
  }

  static String status() {
    return "binding:" + binding + ",lastTarget:" + (lastTarget > 0 ? lastTarget : "none")
        + ",result:" + lastResult;
  }
}
