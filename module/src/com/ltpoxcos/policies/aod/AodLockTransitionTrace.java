package com.ltpoxcos;

import android.os.SystemClock;
import android.util.Log;
import com.ltpoxcos.xp.XC_MethodHook;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;

/** Temporary, opt-in observation of the existing native Workshop mask callbacks. */
final class AodLockTransitionTrace {
  private static final String TAG = "LTPO-X-AOD-Trace";
  private static final String MASK = "com.oplus.systemui.aod.anim.OplusAODMaskAnimController";
  private static volatile Field maskField;
  private static volatile Capture capture;

  private static final class Capture {
    final WeakReference<Object> mask;
    final long start;
    final AtomicInteger events = new AtomicInteger();

    Capture(Object mask) {
      this.mask = new WeakReference<>(mask);
      start = SystemClock.elapsedRealtime();
    }
  }

  private AodLockTransitionTrace() {}

  static void install(ClassLoader cl, String displayClass) {
    try {
      Class<?> mask = Class.forName(MASK, false, cl);
      Field f = Class.forName(displayClass, false, cl)
          .getDeclaredField("mOplusAODMaskAnimController");
      if (f.getType() != mask) throw new NoSuchFieldException(f.getName());
      f.setAccessible(true);
      int bound = 0;
      if (observe(cl, "pauseAodMaskAnim", void.class)) bound++;
      if (observe(cl, "resumeAodMaskAnim", void.class)) bound++;
      if (observe(cl, "isAnimatorPaused", boolean.class)) bound++;
      if (bound == 3) maskField = f;
      AodPolicy.recordFeatureBinding("initial-aod-trace",
          bound == 3 ? "bound:3/3" : "partial:" + bound + "/3");
    } catch (Throwable unavailable) {
      AodPolicy.recordFeatureBinding("initial-aod-trace",
          "adapter-error:" + unavailable.getClass().getSimpleName());
    }
  }

  private static boolean observe(ClassLoader cl, String method, Class<?> result) {
    return AodPolicy.hook(cl, MASK, method, result, new Class<?>[0], new XC_MethodHook() {
      @Override
      protected void afterHookedMethod(MethodHookParam p) {
        if (p.getThrowable() != null) return;
        event(p.thisObject, method, result == boolean.class ? p.getResult() : null);
      }
    });
  }

  static boolean enabled() {
    // Requires temporary verbose log level, not just ordinary INFO logging.
    return maskField != null && Log.isLoggable(TAG, Log.VERBOSE);
  }

  static void begin(Object display, int duration) {
    try {
      if (!enabled()) return;
      Object mask = maskField.get(display);
      if (mask == null) return;
      capture = new Capture(mask);
      Log.i(TAG, "request duration=" + duration + " elapsed=0ms");
    } catch (Throwable ignored) {
      // Observation must never affect native display requests.
    }
  }

  private static void event(Object mask, String method, Object result) {
    try {
      Capture c = capture;
      if (c == null || c.mask.get() != mask || !enabled()) return;
      long elapsed = SystemClock.elapsedRealtime() - c.start;
      if (elapsed < 0 || elapsed > 8000 || c.events.getAndIncrement() >= 12) return;
      Log.i(TAG, method + " elapsed=" + elapsed + "ms"
          + (result instanceof Boolean ? " result=" + result : ""));
    } catch (Throwable ignored) {
      // No callback, display state, or result is altered.
    }
  }
}
