package com.ltpoxcos;

import android.os.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Use the real stock120 timing only after verified static foreground content. Does not relabel a120
 * table as144 or create missing panel commands.
 */
final class Idle144Policy {
  private static final long IDLE_CONFIRM_MS = 1200, FIRST_SAMPLE_MS = 500;
  private static final long MOVING_SAMPLE_MS = 1000, IDLE_SAMPLE_MS = 2000;
  private static final long SUSTAINED_IDLE_SAMPLE_MS = 3000;
  private static final int SUSTAINED_IDLE_SAMPLES = 3;
  private static final long FAILURE_BACKOFF_MS = 1000, MAX_FAILURE_BACKOFF_MS = 30000;
  private static final AtomicLong GEN = new AtomicLong();
  private static final AtomicBoolean INTERACTION_CHECK_PENDING = new AtomicBoolean();
  private static final AtomicBoolean SCHEDULE_CHECK_POSTED = new AtomicBoolean();
  private static final Runnable SAMPLE_TASK = Idle144Policy::sample;
  private static final Runnable INTERACTION_CHECK = Idle144Policy::afterInteractionQuiet;
  private static volatile long interactionAt = SystemClock.elapsedRealtime();
  private static volatile boolean idle, enabled;
  private static volatile String pkg = "";
  private static volatile int pid;
  private static Handler io, main;
  private static Runnable changed;
  private static volatile boolean pending;
  private static RootFrame previous;
  private static volatile long samples, parsed, nextSampleDelayMs;
  private static volatile int failureStreak;
  private static int stableSamples;
  private static volatile String reason = "initializing";

  static synchronized void start(Handler owner, Runnable callback) {
    if (io != null) return;
    main = owner;
    changed = callback;
    HandlerThread t = new HandlerThread("Idle144Evidence");
    t.start();
    io = new Handler(t.getLooper());
  }

  static boolean active() {
    return idle
        && enabled
        && !VideoIdlePolicy.pointerHeld()
        && !Config.fixed()
        && Config.refresh("gate144")
        && Config.effectiveRate() == 144
        && SystemClock.elapsedRealtime() - interactionAt >= IDLE_CONFIRM_MS;
  }

  static boolean owner(String name) {
    return active() && pkg.equals(name);
  }

  static void interaction() {
    interactionAt = SystemClock.elapsedRealtime();
    GEN.incrementAndGet();
    if (idle) {
      idle = false;
      notifyChange();
    }
    Handler h = io;
    if (enabled
        && h != null
        && INTERACTION_CHECK_PENDING.compareAndSet(false, true)
        && !h.postDelayed(INTERACTION_CHECK, IDLE_CONFIRM_MS))
      INTERACTION_CHECK_PENDING.set(false);
  }

  static void scene(String name, int process, boolean fullTask, boolean on) {
    boolean allow =
        on
            && fullTask
            && !Config.fixed()
            && Config.effectiveRate() == 144
            && Config.refresh("gate144")
            && process > 0
            && !name.isEmpty();
    if (enabled == allow && pid == process && pkg.equals(name)) {
      if (allow) ensureSample();
      return;
    }
    boolean wasEnabled = enabled;
    pkg = name;
    pid = process;
    enabled = allow;
    // Inactive owner changes cannot create or release 144 Hz evidence.
    // The enabled -> disabled edge still queues the full cancellation.
    if (!wasEnabled && !allow) return;
    GEN.incrementAndGet();
    if (idle) {
      idle = false;
      notifyChange();
    }
    Handler h = io;
    if (h != null)
      h.post(
          () -> {
            cancelSample();
            previous = null;
            stableSamples = 0;
            failureStreak = 0;
            if (enabled) schedule(firstSampleDelay());
            else {
              h.removeCallbacks(INTERACTION_CHECK);
              INTERACTION_CHECK_PENDING.set(false);
            }
          });
  }

  private static long firstSampleDelay() {
    long quiet = SystemClock.elapsedRealtime() - interactionAt;
    return Math.max(FIRST_SAMPLE_MS, IDLE_CONFIRM_MS - quiet);
  }

  private static final Runnable SCHEDULE_CHECK = () -> {
    SCHEDULE_CHECK_POSTED.set(false);
    schedule(FIRST_SAMPLE_MS);
  };

  private static void ensureSample() {
    Handler h = io;
    // The IO worker owns the actual sample/deadline. An unchanged scene
    // needs no additional worker message while a sample is already queued.
    if (h == null || pending || !SCHEDULE_CHECK_POSTED.compareAndSet(false, true)) return;
    if (!h.post(SCHEDULE_CHECK)) SCHEDULE_CHECK_POSTED.set(false);
  }

  private static void schedule(long delayMs) {
    Handler h = io;
    if (h != null && !pending && enabled) {
      pending = true;
      nextSampleDelayMs = delayMs;
      if (!h.postDelayed(SAMPLE_TASK, delayMs)) {
        pending = false;
        nextSampleDelayMs = 0;
      }
    }
  }

  private static void cancelSample() {
    Handler h = io;
    if (pending && h != null) h.removeCallbacks(SAMPLE_TASK);
    pending = false;
    nextSampleDelayMs = 0;
  }

  private static void afterInteractionQuiet() {
    Handler h = io;
    if (h == null || !enabled) {
      INTERACTION_CHECK_PENDING.set(false);
      return;
    }
    long quiet = SystemClock.elapsedRealtime() - interactionAt;
    if (VideoIdlePolicy.pointerHeld() || quiet < IDLE_CONFIRM_MS) {
      long delay =
          VideoIdlePolicy.pointerHeld() ? IDLE_CONFIRM_MS : IDLE_CONFIRM_MS - quiet;
      if (!h.postDelayed(INTERACTION_CHECK, Math.max(1, delay)))
        INTERACTION_CHECK_PENDING.set(false);
      return;
    }
    INTERACTION_CHECK_PENDING.set(false);
    previous = null;
    stableSamples = 0;
    failureStreak = 0;
    cancelSample();
    schedule(0);
  }

  private static void sample() {
    pending = false;
    nextSampleDelayMs = 0;
    if (!enabled) {
      previous = null;
      stableSamples = 0;
      return;
    }
    long quiet = SystemClock.elapsedRealtime() - interactionAt;
    if (VideoIdlePolicy.pointerHeld() || quiet < IDLE_CONFIRM_MS) {
      previous = null;
      stableSamples = 0;
      return;
    }
    long token = GEN.get();
    try {
      RootFrame now = RootFrame.parse(SurfaceSnapshot.read(), pkg, pid);
      samples++;
      if (now == null) {
        previous = null;
        unavailable("no-unique-visible-root");
        return;
      }
      parsed++;
      failureStreak = 0;
      boolean stable = token == GEN.get() && RootFrame.same(previous, now);
      previous = now;
      stableSamples = stable ? Math.min(stableSamples + 1, SUSTAINED_IDLE_SAMPLES) : 0;
      reason = stable ? "static-root-request120" : "root-changing-or-first-sample";
      if (token == GEN.get() && enabled && !VideoIdlePolicy.playingVideo()) {
        setIdle(stable);
      }
      schedule(
          !stable
              ? MOVING_SAMPLE_MS
              : stableSamples >= SUSTAINED_IDLE_SAMPLES
                  ? SUSTAINED_IDLE_SAMPLE_MS
                  : IDLE_SAMPLE_MS);
    } catch (Throwable ignored) {
      unavailable("snapshot-unavailable");
    }
  }

  private static void unavailable(String why) {
    reason = why;
    previous = null;
    stableSamples = 0;
    failureStreak = Math.min(failureStreak + 1, 6);
    setIdle(false);
    int exponent = Math.min(failureStreak - 1, 5);
    schedule(Math.min(MAX_FAILURE_BACKOFF_MS, FAILURE_BACKOFF_MS << exponent));
  }

  private static void setIdle(boolean value) {
    if (idle == value) return;
    idle = value;
    notifyChange();
  }

  private static void notifyChange() {
    Handler h = main;
    Runnable r = changed;
    if (h != null && r != null) h.post(r);
  }

  static String status() {
    return "enabled:"
        + enabled
        + ",idle120:"
        + active()
        + ",samples:"
        + samples
        + ",parsed:"
        + parsed
        + ",failureStreak:"
        + failureStreak
        + ",nextSampleDelayMs:"
        + nextSampleDelayMs
        + ",reason:"
        + reason;
  }
}
