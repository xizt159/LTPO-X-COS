package com.ltpoxcos;

import android.os.Handler;
import android.os.SystemClock;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Method;

/** Worker-owned unlock lifecycle; vendor calls never run under the WM lock. */
final class UnlockBoost {
  static final long DURATION = 1750L;
  private final UnlockPower power = new UnlockPower();
  private Handler worker;
  private Runnable changed;
  private volatile long until;
  private boolean armed, consumed, started, retryPending;
  private int retries;
  private volatile String status = "unseen";
  private final Runnable timeout = () -> { cancel(); changed.run(); };
  private final Runnable retry = () -> {
    retryPending = false;
    if (armed && !consumed) begin();
  };

  void install(ClassLoader cl, Handler h, Runnable callback) {
    worker = h; changed = callback;
    h.post(() -> power.bind(cl));
    try {
      Class<?> c = Class.forName("com.android.server.wm.KeyguardController", false, cl);
      Method locked = c.getDeclaredMethod("isKeyguardLocked", int.class);
      Method going = c.getDeclaredMethod("isKeyguardGoingAway", int.class);
      locked.setAccessible(true); going.setAccessible(true);
      Method exit = c.getDeclaredMethod("keyguardGoingAway", int.class);
      Method shown = c.getDeclaredMethod("setKeyguardShown", int.class, boolean.class, boolean.class);
      boolean a = XposedBridge.hookMethod(exit, new XC_MethodHook() {
        protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
          p.setExtra(locked.invoke(p.thisObject, 0));
        }
        protected void afterHookedMethod(MethodHookParam p) throws Throwable {
          if (p.getThrowable() == null && Boolean.TRUE.equals(p.getExtra())
              && Boolean.TRUE.equals(going.invoke(p.thisObject, 0))) postExit();
        }
      }) != null;
      boolean b = XposedBridge.hookMethod(shown, new XC_MethodHook() {
        protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
          if (Integer.valueOf(0).equals(p.args[0])) p.setExtra(locked.invoke(p.thisObject, 0));
        }
        protected void afterHookedMethod(MethodHookParam p) throws Throwable {
          if (p.getThrowable() != null || !(p.getExtra() instanceof Boolean)) return;
          boolean was = Boolean.TRUE.equals(p.getExtra());
          boolean now = Boolean.TRUE.equals(locked.invoke(p.thisObject, 0));
          if (!was && now) worker.post(() -> { reset(); changed.run(); });
          else if (was && !now && Boolean.FALSE.equals(p.args[1]) && Boolean.FALSE.equals(p.args[2])) postExit();
        }
      }) != null;
      if (a) XposedBridge.deoptimize(exit);
      if (b) XposedBridge.deoptimize(shown);
      Hook.recordBinding("keyguard.exit", a && b ? "bound:2" : "partial");
    } catch (Throwable ignored) { Hook.recordBinding("keyguard.exit", "user-present fallback"); }
  }
  private void postExit() {
    long event = SystemClock.elapsedRealtime();
    worker.post(() -> {
      if (SystemClock.elapsedRealtime() - event >= DURATION || consumed) return;
      armed = true; begin();
    });
  }
  private void begin() {
    if (worker == null || consumed || active()) return;
    if (!Config.snapshotReady()) {
      status = "waiting for config";
      // Repeated focus evaluations must not postpone or exhaust the retry.
      if (!retryPending && retries < 20) {
        retries++;
        retryPending = worker.postDelayed(retry, 50);
      }
      return;
    }
    cancelRetry();
    if (!Config.on("refresh") || Config.unlockRate() == 0) return;
    if (!worker.postDelayed(timeout, DURATION)) return;
    consumed = true; armed = false; until = SystemClock.elapsedRealtime() + DURATION;
    status = "waiting for panel"; worker.post(changed);
  }
  void update(boolean locked, boolean present, boolean panelOn, boolean enabled, boolean safe) {
    if (worker == null) return;
    if (!enabled || !safe) { cancel(); return; }
    if (locked && !active() && !armed) { armed = true; consumed = false; }
    if ((present || armed) && !locked && panelOn && !consumed) { armed = true; begin(); }
    if (active() && panelOn && !started) { started = true; status = power.request(until); }
  }
  boolean active() { return until > SystemClock.elapsedRealtime(); }
  void reset() { cancel(); consumed = false; armed = false; }
  private void cancelRetry() {
    if (retryPending && worker != null) worker.removeCallbacks(retry);
    retryPending = false;
  }
  void cancel() {
    if (until != 0 && worker != null) worker.removeCallbacks(timeout);
    cancelRetry();
    until = 0; retries = 0; armed = false;
    // Only a started boost can own vendor hints. An idle safety evaluation
    // does not need to touch the queue or release an already released hint.
    if (started) {
      started = false;
      power.release();
    }
  }
  String status() { return status; }
}
