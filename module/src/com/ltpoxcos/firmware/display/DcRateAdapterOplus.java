package com.ltpoxcos;

import static com.ltpoxcos.NativeFields.fieldContinuing;

import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedHelpers;
import java.lang.reflect.Method;

/** Existing OPlus DC cap and brightness preservation integration. */
final class DcRateAdapterOplus {
  private DcRateAdapterOplus() {}
  private static volatile Object lastDc;
  private static volatile int lastDcRequested = -1;

  static void refresh() {
    Object dc = lastDc;
    int nativeLimit = lastDcRequested;
    if (dc != null && nativeLimit >= 0)
      try {
        XposedHelpers.callMethod(dc, "setLimitMaxRefreshRateId", nativeLimit);
      } catch (Throwable ignored) {
      }
  }

  static void installBrightnessPreserve(ClassLoader cl) {
    String binding = "dc-brightness-preserve";
    try {
      Class<?> manager =
          XposedHelpers.findClass("com.oplus.vrr.OPlusExternalRefreshRateManager", cl);
      Method reset = manager.getDeclaredMethod("handleDcModeStatus");
      if (reset.getReturnType() != Void.TYPE) {
        Hook.recordBinding(binding, "signature-mismatch:" + reset.getReturnType().getSimpleName());
        return;
      }
      Hook.hookExact(
          binding,
          reset,
          new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
              if (!Config.refresh("low_light") || p.args == null || p.args.length != 0) {
                return;
              }
              Object lock = fieldContinuing(p.thisObject, "mStateLock");
              if (lock == null) {
                return;
              }
              synchronized (lock) {
                Object mode = fieldContinuing(p.thisObject, "mCurrentEPMode");
                Object enabled = fieldContinuing(p.thisObject, "mIsGameDcFpsEnable");
                if (Integer.valueOf(2).equals(mode) && Boolean.TRUE.equals(enabled)) {
                  p.setResult(null);
                }
              }
            }
          });
    } catch (Throwable error) {
      Hook.recordBinding(binding, "adapter-error:" + error.getClass().getSimpleName());
      // Unknown builds/classes keep their original behavior.
    }
  }

  static void installRateCap(ClassLoader cl) {
    String setBinding = "dc-set-cap";
    String getBinding = "dc-get-cap";
    try {
      Class<?> dc =
          XposedHelpers.findClass("com.android.server.wm.OplusRefreshRateDCController", cl);
      Hook.hookAll(
          setBinding,
          dc,
          "setLimitMaxRefreshRateId",
          new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
              if (p.args != null && p.args.length == 1 && p.args[0] instanceof Integer) {
                lastDc = p.thisObject;
                lastDcRequested = (Integer) p.args[0];
              }
              if (Config.refresh("low_light")
                  && p.args != null
                  && p.args.length == 1
                  && p.args[0] instanceof Integer) {
                // Zero is the vendor's existing no-cap sentinel.
                p.args[0] = Integer.valueOf(0);
              }
            }
          });
      Hook.hookAll(
          getBinding,
          dc,
          "getDCLimitRefreshRateId",
          new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
              if (Config.refresh("low_light")
                  && p.getThrowable() == null
                  && p.args != null
                  && p.args.length == 1
                  && p.args[0] instanceof Integer) {
                p.setResult(p.args[0]);
              }
            }
          });
    } catch (Throwable error) {
      Hook.recordBinding(setBinding, "adapter-error:" + error.getClass().getSimpleName());
      Hook.recordBinding(getBinding, "adapter-error:" + error.getClass().getSimpleName());
      // Leave any unavailable vendor entry unmodified.
    }
  }

}
