package com.ltpoxcos;

import android.os.Handler;
import android.os.SystemClock;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicLong;

final class UnlockBoost {
  private static final int ANIMATION_MS = 1750;
  private static final int CONFIG_RETRY_MS = 50;
  private static final int MAX_CONFIG_RETRIES = 20;
  private static final int MAX_PENDING_MS = 5000;

  private boolean armed;
  private Runnable changed;
  private int configRetries;
  private boolean consumed;
  private volatile boolean exitPending;
  private volatile long pendingAt;
  private boolean started;
  private volatile long until;
  private Handler worker;
  private final UnlockPower power = new UnlockPower();
  private final AtomicLong transitionGeneration = new AtomicLong();
  private volatile String last = "unseen";

  private final Runnable timeout =
      () -> {
        if (until == 0) return;
        cancel();
        changed.run();
      };
  private final Runnable beginRetry = this::retryBegin;

  void install(ClassLoader classLoader, Handler handler, Runnable changed) {
    this.worker = handler;
    this.changed = changed;
    handler.post(() -> power.bind(classLoader));
    try {
      Class<?> keyguard = Class.forName("com.android.server.wm.KeyguardController", false, classLoader);
      Method goingAway = keyguard.getDeclaredMethod("keyguardGoingAway", int.class);
      Method setShown = keyguard.getDeclaredMethod("setKeyguardShown", int.class, boolean.class, boolean.class);
      Method isGoingAway = keyguard.getDeclaredMethod("isKeyguardGoingAway", int.class);
      Method isLocked = keyguard.getDeclaredMethod("isKeyguardLocked", int.class);
      isGoingAway.setAccessible(true);
      isLocked.setAccessible(true);

      boolean goingAwayHook =
          XposedBridge.hookMethod(
                  goingAway,
                  new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                      try {
                        p.setExtra(isLocked.invoke(p.thisObject, 0));
                      } catch (Throwable ignored) {}
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                      try {
                        if (p.getThrowable() == null
                            && Boolean.TRUE.equals(p.getExtra())
                            && Boolean.TRUE.equals(isGoingAway.invoke(p.thisObject, 0)))
                          postExit();
                      } catch (Throwable ignored) {}
                    }
                  })
              != null;

      boolean shownHook =
          XposedBridge.hookMethod(
                  setShown,
                  new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                      try {
                        if (Integer.valueOf(0).equals(p.args[0]))
                          p.setExtra(isLocked.invoke(p.thisObject, 0));
                      } catch (Throwable ignored) {}
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                      try {
                        if (p.getThrowable() != null
                            || !(p.getExtra() instanceof Boolean)) return;
                        boolean before = Boolean.TRUE.equals(p.getExtra());
                        boolean after = Boolean.TRUE.equals(isLocked.invoke(p.thisObject, 0));
                        if (after && !before) {
                          long generation = transitionGeneration.get();
                          worker.post(
                              () -> {
                                if (transitionGeneration.get() != generation) return;
                                boolean active = active();
                                reset();
                                if (active) changed.run();
                              });
                        } else if (before
                            && !after
                            && Boolean.FALSE.equals(p.args[1])
                            && Boolean.FALSE.equals(p.args[2]))
                          postExit();
                      } catch (Throwable ignored) {}
                    }
                  })
              != null;
      if (goingAwayHook) XposedBridge.deoptimize(goingAway);
      if (shownHook) XposedBridge.deoptimize(setShown);
      Hook.recordBinding("keyguard.exit", goingAwayHook && shownHook ? "bound" : "partial");
    } catch (Throwable ignored) {
      Hook.recordBinding("keyguard.exit", "user-present fallback");
    }
  }

  private void postExit() {
    long now = SystemClock.elapsedRealtime();
    if (active()) return;
    transitionGeneration.incrementAndGet();
    pendingAt = now;
    exitPending = true;
    if (worker == null
        || !worker.post(
            () -> {
              long elapsed = SystemClock.elapsedRealtime();
              if (until != 0 && elapsed < until) {
                exitPending = false;
                pendingAt = 0;
                return;
              }
              if (!exitPending) return;
              if (elapsed - pendingAt >= MAX_PENDING_MS) {
                exitPending = false;
                pendingAt = 0;
                last = "exit-worker-timeout";
                changed.run();
                return;
              }
              exitPending = false;
              pendingAt = 0;
              if (until != 0) cancel();
              consumed = false;
              configRetries = 0;
              retryBegin();
            })) {
      exitPending = false;
      pendingAt = 0;
      last = "worker-post-failed";
    }
  }

  private void retryBegin() {
    if (active()) return;
    if (begin()) {
      configRetries = 0;
      changed.run();
    } else {
      retryUntilConfigReady();
    }
  }

  private void retryUntilConfigReady() {
    if (active() || worker == null || Config.snapshotReady() || configRetries >= MAX_CONFIG_RETRIES)
      return;
    configRetries++;
    if (!worker.postDelayed(beginRetry, CONFIG_RETRY_MS))
      last = "config-retry-post-failed";
  }

  void reset() {
    transitionGeneration.incrementAndGet();
    if (worker != null) worker.removeCallbacks(beginRetry);
    configRetries = 0;
    cancel();
    consumed = false;
    armed = true;
  }

  void cancel() {
    exitPending = false;
    pendingAt = 0;
    if (worker != null) {
      worker.removeCallbacks(timeout);
      worker.removeCallbacks(beginRetry);
    }
    if (until != 0) {
      until = 0;
      power.release();
      AnimationPolicy.refresh();
    }
    started = false;
    configRetries = 0;
  }

  private boolean begin() {
    if (consumed || worker == null) return false;
    if (!Config.snapshotReady()) {
      last = "waiting for config";
      return false;
    }
    if (!Config.on("refresh")) {
      last = "refresh-disabled";
      return false;
    }
    long deadline = SystemClock.elapsedRealtime() + ANIMATION_MS;
    if (!worker.postDelayed(timeout, ANIMATION_MS)) {
      last = "timeout-schedule-failed";
      return false;
    }
    consumed = true;
    armed = false;
    until = deadline;
    last = "waiting for panel";
    return true;
  }

  void update(boolean unlocked, boolean userPresent, boolean panelOn, boolean refreshReady) {
    if (worker == null) return;
    if (unlocked && until == 0) armed = true;
    if (userPresent && armed && !unlocked && panelOn && !active() && !begin())
      retryUntilConfigReady();
    if (until == 0) return;
    if (!refreshReady
        || !active()
        || BatteryDisplayPolicy.capEnabled()
        || !AdaptivePolicy.coldAndUnrestricted()) {
      if (!started) last = "skipped";
      cancel();
    } else if (panelOn && !started) {
      started = true;
      last = power.request(until);
    }
  }

  boolean active() {
    long now = SystemClock.elapsedRealtime();
    if (until != 0 && now < until) return true;
    return exitPending
        && now >= pendingAt
        && now - pendingAt < MAX_PENDING_MS;
  }

  String status() {
    return last;
  }
}
