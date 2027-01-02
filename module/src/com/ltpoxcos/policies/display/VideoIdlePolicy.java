package com.ltpoxcos;

import android.content.Context;
import android.media.session.*;
import android.os.*;
import android.view.*;
import com.ltpoxcos.xp.*;
import java.lang.reflect.Method;
import java.util.*;

/** Playback + visible advancing video + stable UI + input idle. Never package-only. */
final class VideoIdlePolicy {
  static final long QUIET_MS = 2000, LEASE_MS = 1800;
  // Do not repeatedly send expensive compositor dumps after a slow/failed read.
  // This is a conservative process-lifetime fallback, not a watchdog fix.
  private static final long SLOW_READ_MS = 900;
  private static volatile String readSuspended = "none";
  private static volatile long lastReadMs;
  private static volatile Handler main, io;
  private static Runnable changed;
  private static volatile String pkg = "", reason = "initializing";
  private static volatile int pid;
  private static volatile boolean full, enabled, inputHook, held, playing, active;
  private static volatile long lastInput, lease;
  private static volatile int mode, targetRate;
  private static android.hardware.display.DisplayManager displays;
  private static double priorCadence;
  private static final VideoMode.CadenceWindow CADENCE_WINDOW = new VideoMode.CadenceWindow();
  private static long priorCadenceGeneration = -1;
  private static final java.util.concurrent.atomic.AtomicLong GENERATION =
      new java.util.concurrent.atomic.AtomicLong();
  private static final java.util.concurrent.atomic.AtomicBoolean INPUT_SCHEDULE_POSTED =
      new java.util.concurrent.atomic.AtomicBoolean();
  private static MediaSessionManager sessions;
  private static List<MediaController> controllers = Collections.emptyList();
  private static MediaController selected;
  private static MediaController.Callback callback;
  private static volatile boolean pending;
  private static final Object LEASE_LOCK = new Object();
  private static LeaseExpiry leaseExpiry;
  private static final Runnable SAMPLE_TASK = VideoIdlePolicy::sample;
  private static long sampleDue;
  private static int missingEvidence;
  private static VideoFrameEvidence.Sample previous;
  private static long previousAt, previousGeneration = -1;
  private static volatile long snapshots, engaged;
  private static volatile double uiFps = -1, videoFps = -1;
  // Temporary M6.2 diagnosis: retain just the most recent existing sampler evaluation,
  // even after foreground changes clear the live lease. No extra reads, report triggers,
  // package names, history, or influence on policy; remove if no longer needed.
  private static volatile Evaluation lastEvaluation;
  // One historical successful lease, with mode, sequence and age. This is
  // separate from the latest evaluation, which may be warming or unconfirmed.
  private static volatile Evaluation lastConfirmed;
  // The existing status publisher sees a new evaluation at scene boundaries,
  // not every sample. Reusing the sequence as a key avoids per-sample reports.
  private static volatile long reportEvaluationSample;

  static long reportEvaluationSample() {
    return reportEvaluationSample;
  }


  private static final class Evaluation {
    final long at, sample;
    final int mode, target;
    final double fps, ui;
    final String outcome, surfaceEvidence, cadenceEvidence;

    Evaluation(long at, long sample, int mode, int target, double fps, double ui, String outcome, String surfaceEvidence, String cadenceEvidence) {
      this.at = at;
      this.sample = sample;
      this.mode = mode;
      this.target = target;
      this.fps = fps;
      this.ui = ui;
      this.outcome = outcome;
      this.surfaceEvidence = surfaceEvidence;
      this.cadenceEvidence = cadenceEvidence;
    }

    String status() {
      return "sample:" + sample + ",ageMs:" + Math.max(0, SystemClock.elapsedRealtime() - at)
          + ",mode:" + VideoMode.label(mode) + ",ceilingHz:" + target
          + ",videoFps:" + Math.round(fps * 10d) / 10d
          + ",uiFps:" + Math.round(ui * 10d) / 10d + ",outcome:" + outcome
          + ",surfaceEvidence:{" + surfaceEvidence + "}"
          + ",cadenceWindow:{" + cadenceEvidence + "}";
    }
  }

  private static volatile float imeTouchSlopSquared = -1;
  private static int imePointerId = -1;
  private static float imeTouchX, imeTouchY;
  private static boolean imeDragging, imeTouchOutside;

  static void installInput(ClassLoader cl) {
    try {
      Class<?> dispatcher =
          Class.forName("com.android.server.wm.PointerEventDispatcher", false, cl);
      Method method = dispatcher.getDeclaredMethod("onInputEvent", InputEvent.class);
      Method display = InputEvent.class.getDeclaredMethod("getDisplayId");
      display.setAccessible(true);
      inputHook =
          XposedBridge.hookMethod(
                  method,
                  new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                      if (!(p.args[0] instanceof MotionEvent)) return;
                      MotionEvent e = (MotionEvent) p.args[0];
                      try {
                        if (!Integer.valueOf(0).equals(display.invoke(e))) return;
                      } catch (Throwable ignored) {
                        inputHook = false;
                        invalidate("input-display-unavailable");
                        return;
                      }
                      int action = e.getActionMasked();
                      if (action != MotionEvent.ACTION_DOWN
                          && action != MotionEvent.ACTION_MOVE
                          && action != MotionEvent.ACTION_UP
                          && action != MotionEvent.ACTION_CANCEL
                          && action != MotionEvent.ACTION_SCROLL
                          && action != MotionEvent.ACTION_POINTER_DOWN
                          && action != MotionEvent.ACTION_POINTER_UP) return;
                      updateImeScroll(e, action);
                      Idle144Policy.interaction();
                      lastInput = SystemClock.elapsedRealtime();
                      if (action == MotionEvent.ACTION_DOWN) held = true;
                      if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                        held = false;
                      invalidate("interaction");
                      Handler h = io;
                      if (h != null
                          && eligible()
                          && INPUT_SCHEDULE_POSTED.compareAndSet(false, true)) {
                        if (!h.post(
                            () -> {
                              INPUT_SCHEDULE_POSTED.set(false);
                              missingEvidence = 0;
                              schedule(QUIET_MS + 20);
                            })) {
                          INPUT_SCHEDULE_POSTED.set(false);
                          android.util.Log.i("LTPO-X-COS", "video input scheduling failed");
                        }
                      }
                    }
                  })
              != null;
      Hook.recordBinding("video-idle.input", inputHook ? "bound:1" : "hook-failed");
    } catch (Throwable error) {
      inputHook = false;
      reason = "input-hook-unavailable";
      Hook.recordBinding(
          "video-idle.input", "adapter-error:" + error.getClass().getSimpleName());
    }
  }

  private static void updateImeScroll(MotionEvent e, int action) {
    if (action == MotionEvent.ACTION_DOWN) {
      imePointerId = e.getPointerId(0);
      imeTouchX = e.getX(0);
      imeTouchY = e.getY(0);
      imeDragging = false;
      imeTouchOutside = AdaptivePolicy.outsideKeyboard(imeTouchX, imeTouchY);
    } else if (action == MotionEvent.ACTION_MOVE) {
      if (!imeTouchOutside) return;
      float slopSquared = imeTouchSlopSquared;
      if (slopSquared < 0) {
        AdaptivePolicy.imeScrollInteraction();
        return;
      }
      int index = e.findPointerIndex(imePointerId);
      if (imePointerId < 0 || index < 0) return;
      float dx = e.getX(index) - imeTouchX, dy = e.getY(index) - imeTouchY;
      if (!imeDragging && dx * dx + dy * dy > slopSquared) imeDragging = true;
      if (imeDragging) AdaptivePolicy.imeScrollInteraction();
    } else if (action == MotionEvent.ACTION_SCROLL) {
      if (AdaptivePolicy.outsideKeyboard(e.getX(0), e.getY(0)))
        AdaptivePolicy.imeScrollInteraction();
    } else if (action == MotionEvent.ACTION_UP
        || action == MotionEvent.ACTION_CANCEL
        || (action == MotionEvent.ACTION_POINTER_UP
            && e.getPointerId(e.getActionIndex()) == imePointerId)) {
      imePointerId = -1;
      imeDragging = false;
      imeTouchOutside = false;
    }
  }

  static synchronized void start(Context c, Handler handler, Runnable onChanged) {
    if (io != null) return;
    try {
      int touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
      if (touchSlop <= 0) throw new IllegalStateException("Invalid touch slop");
      imeTouchSlopSquared = (float) touchSlop * touchSlop;
    } catch (RuntimeException error) {
      android.util.Log.w("LTPO-X-COS", "Keyboard scroll threshold unavailable", error);
    }
    try {
      displays = (android.hardware.display.DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
    } catch (RuntimeException ignored) { displays = null; }
    main = handler;
    changed = onChanged;
    HandlerThread t = new HandlerThread("LTPO-X-COSVideoEvidence");
    t.start();
    io =
        new Handler(t.getLooper()) {
          @Override
          public void dispatchMessage(Message message) {
            try {
              super.dispatchMessage(message);
            } catch (Throwable ignored) {
              pending = false;
              playing = false;
              invalidate("observer-failed");
            }
          }
        };
    android.content.IntentFilter filter = new android.content.IntentFilter();
    filter.addAction(android.content.Intent.ACTION_BOOT_COMPLETED);
    filter.addAction(android.content.Intent.ACTION_SCREEN_ON);
    try {
      c.registerReceiver(
          new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(Context context, android.content.Intent intent) {
              io.post(() -> initialize(c));
            }
          },
          filter,
          null,
          io,
          Context.RECEIVER_NOT_EXPORTED);
    } catch (Throwable ignored) {
    }
    io.post(() -> initialize(c));
  }

  private static volatile boolean registered;

  private static void initialize(Context c) {
    try {
      if (!registered) {
        sessions = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (sessions == null) throw new IllegalStateException();
        sessions.addOnActiveSessionsChangedListener(
            list -> {
              controllers = list == null ? Collections.emptyList() : list;
              select();
            },
            null,
            io);
        registered = true;
      }
      controllers = sessions.getActiveSessions(null);
      select();
    } catch (Throwable ignored) {
      invalidate("media-observer-unavailable");
    }
  }

  static void scene(String next, int process, boolean fullscreen, boolean on) {
    int nextMode = Config.videoMode();
    on = on && nextMode != VideoMode.SYSTEM;
    if (Objects.equals(pkg, next) && pid == process && full == fullscreen && enabled == on
        && mode == nextMode) return;
    Evaluation evaluation = lastEvaluation;
    if (evaluation != null) reportEvaluationSample = evaluation.sample;
    mode = nextMode;
    pkg = next;
    pid = process;
    full = fullscreen;
    enabled = on;
    invalidate("scene-change");
    Handler h = io;
    if (h != null)
      h.post(
          () -> {
            cancelSample();
            previous = null;
            missingEvidence = 0;
            select();
            if (sessionlessVideoTarget()) schedule(0);
          });
  }

  static void screen(boolean on) {
    if (!on) {
      enabled = false;
      held = false;
      invalidate("screen-off");
      Handler h = io;
      if (h != null && pending)
        h.post(() -> { if (!eligible()) cancelSample(); });
    }
  }

  private static void select() {
    MediaController candidate = null;
    int count = 0;
    for (MediaController c : controllers)
      if (pkg.equals(c.getPackageName())) {
        candidate = c;
        count++;
      }
    if (count != 1) candidate = null;
    if (selected != null
        && candidate != null
        && selected.getSessionToken().equals(candidate.getSessionToken())) {
      state(selected.getPlaybackState());
      return;
    }
    if (selected != null && callback != null)
      try {
        selected.unregisterCallback(callback);
      } catch (Throwable ignored) {
      }
    selected = candidate;
    previous = null;
    playing = false;
    invalidate("session-change");
    if (candidate == null) {
      if (sessionlessVideoTarget()) schedule(0);
      else cancelSample();
      return;
    }
    final MediaController owner = candidate;
    callback =
        new MediaController.Callback() {
          @Override
          public void onPlaybackStateChanged(PlaybackState s) {
            if (selected == owner) state(s);
          }

          @Override
          public void onSessionDestroyed() {
            if (selected == owner) {
              selected = null;
              playing = false;
              invalidate("session-destroyed");
              if (!eligible()) cancelSample();
            }
          }
        };
    try {
      candidate.registerCallback(callback, io);
      state(candidate.getPlaybackState());
    } catch (Throwable ignored) {
      playing = false;
      invalidate("session-unavailable");
      if (!eligible()) cancelSample();
    }
  }

  private static void state(PlaybackState s) {
    boolean now =
        s != null && s.getState() == PlaybackState.STATE_PLAYING && s.getPlaybackSpeed() > 0;
    if (playing != now) {
      playing = now;
      previous = null;
      missingEvidence = 0;
      invalidate(now ? "playback-start" : "not-playing");
    }
    if (now || sessionlessVideoTarget()) schedule(0);
    else cancelSample();
  }

  private static boolean eligible() {
    return inputHook
        && "none".equals(readSuspended)
        && Config.videoMode() == mode && mode != VideoMode.SYSTEM
        && (playing || sessionlessVideoTarget())
        && enabled
        && full
        && pid > 0
        && !pkg.isEmpty();
  }

  private static boolean sessionlessVideoTarget() {
    return "com.google.android.apps.photos".equals(pkg);
  }

  static boolean recentInteraction() {
    return held || SystemClock.elapsedRealtime() - lastInput < QUIET_MS;
  }

  static boolean playingVideo() {
    return enabled && (playing || sessionlessVideoTarget() && active);
  }

  static boolean pointerHeld() {
    return held;
  }

  static boolean watchingPackage(String name) {
    return pkg.equals(name) && watching();
  }

  static boolean watching() {
    return Config.videoMode() == mode && mode != VideoMode.SYSTEM
        && targetRate > 0 && targetRate <= Config.effectiveRate()
        && active
        && eligible()
        && !recentInteraction()
        && SystemClock.elapsedRealtime() < lease;
  }

  static int targetRate() {
    return watching() ? targetRate : 0;
  }

  // Read only from the existing IO sampler, never from picker/WM hot paths.
  private static int cinemaTarget(double cadence) {
    if (cadence <= 0 || displays == null) return 0;
    try {
      Display display = displays.getDisplay(Display.DEFAULT_DISPLAY);
      if (display == null || display.getState() != Display.STATE_ON) return 0;
      Display.Mode current = display.getMode();
      if (current == null) return 0;
      int best = 0, cap = Config.effectiveRate();
      for (Display.Mode candidate : display.getSupportedModes()) {
        float hz = candidate.getRefreshRate();
        int rounded = Math.round(hz);
        if (Math.abs(hz - rounded) > 0.1f || rounded > cap
            || !Hook.hasExactRate(rounded) || !VideoMode.matches(hz, cadence)
            || candidate.getPhysicalWidth() != current.getPhysicalWidth()
            || candidate.getPhysicalHeight() != current.getPhysicalHeight()) continue;
        boolean seamless = candidate.getModeId() == current.getModeId();
        for (float alternative : current.getAlternativeRefreshRates())
          if (Math.abs(alternative - hz) <= 0.1f) seamless = true;
        if (seamless && (best == 0 || rounded < best)) best = rounded;
      }
      return best;
    } catch (Throwable unavailable) {
      return 0;
    }
  }

  // IO-worker-owned queue operations. A screen-off request is posted to IO,
  // then checks current eligibility again so it cannot cancel a newer scene.
  private static void cancelSample() {
    Handler h = io;
    if (pending && h != null) h.removeCallbacks(SAMPLE_TASK);
    pending = false;
    sampleDue = 0;
  }

  private static void schedule(long delay) {
    Handler h = io;
    if (h == null || !eligible()) return;
    long due = SystemClock.uptimeMillis() + delay;
    if (pending) {
      if (due >= sampleDue) return;
      h.removeCallbacks(SAMPLE_TASK);
    }
    sampleDue = due;
    pending = true;
    if (!h.postDelayed(SAMPLE_TASK, delay)) {
      pending = false;
      android.util.Log.i("LTPO-X-COS", "video evidence scheduling failed");
    }
  }

  private static long missingEvidenceDelay() {
    missingEvidence = Math.min(missingEvidence + 1, 3);
    return 1000L << (missingEvidence - 1);
  }

  private static void sample() {
    pending = false;
    if (!eligible()) {
      previous = null;
      invalidate("ineligible");
      return;
    }
    if (recentInteraction()) {
      previous = null;
      long remaining = QUIET_MS - (SystemClock.elapsedRealtime() - lastInput);
      schedule(held ? QUIET_MS : Math.max(20, remaining + 20));
      return;
    }
    final long token = GENERATION.get();
    final String owner = pkg;
    final int process = pid;
    final int evaluatedMode = mode;
    long delay = 1000;
    VideoFrameEvidence.Inspection inspection = new VideoFrameEvidence.Inspection();
    try {
      // The layer counters are collected during the native dump, not after
      // Java parsing. Its midpoint is an estimate, not a presentation timestamp.
      long readStart = SystemClock.elapsedRealtime();
      String dump;
      snapshots++;
      try {
        dump = SurfaceSnapshot.read();
      } catch (Exception | LinkageError unavailable) {
        suspendReads("native-read-failed", readStart, evaluatedMode, inspection);
        return;
      }
      long readEnd = SystemClock.elapsedRealtime();
      lastReadMs = Math.max(0, readEnd - readStart);
      if (lastReadMs >= SLOW_READ_MS) {
        suspendReads("native-read-slow", readStart, evaluatedMode, inspection);
        return;
      }
      long sampleAt = readStart + lastReadMs / 2;
      VideoFrameEvidence.Sample current =
          VideoFrameEvidence.parse(dump, owner, process, inspection);
      long now = SystemClock.elapsedRealtime();
      if (token != GENERATION.get()
          || !eligible()
          || recentInteraction()
          || !owner.equals(pkg)
          || pid != process) {
        previous = null;
        schedule(1000);
        return;
      }
      // Even if no sampler ran during an interaction/scene transition, do
      // not form a frame delta across different playback/input generations.
      if (previousGeneration != token) previous = null;
      long elapsed = sampleAt - previousAt;
      long videoDelta = 0;
      if (previous != null
          && current != null
          && elapsed > 0
          && previous.ui == current.ui
          && previous.video == current.video) {
        uiFps = (current.uiFrame - previous.uiFrame) * 1000d / elapsed;
        videoDelta = current.videoFrame - previous.videoFrame;
        videoFps = videoDelta * 1000d / elapsed;
      } else {
        uiFps = -1;
        videoFps = -1;
      }
      boolean first = previous == null;
      boolean good =
          VideoFrameEvidence.stablePlayback(
              previous, current, elapsed, !held && now - lastInput >= 4000);
      previous = current;
      previousAt = sampleAt;
      previousGeneration = token;
      if (current == null) delay = missingEvidenceDelay();
      else {
        missingEvidence = 0;
        if (first) delay = 500;
      }
      if (good) {
        int target = 60;
        String outcome = "confirmed";
        String cadenceEvidence = "not-used";
        if (mode == VideoMode.CINEMA) {
          double cadence = CADENCE_WINDOW.add(token, videoDelta, elapsed);
          cadenceEvidence = CADENCE_WINDOW.status(cadence);
          boolean confirmed = cadence > 0 && (CADENCE_WINDOW.consistent(cadence)
              || (priorCadenceGeneration == token && cadence == priorCadence));
          target = confirmed ? cinemaTarget(cadence) : 0;
          if (!CADENCE_WINDOW.ready()) outcome = "cadence-window-warming";
          else if (cadence <= 0) outcome = "cadence-unclassified";
          else if (!confirmed) outcome = "cadence-awaiting-confirmation";
          else if (target == 0) outcome = "no-compatible-ceiling";
          priorCadence = cadence;
          priorCadenceGeneration = token;
        }
        // Keep sampling, but yield immediately if the cadence or seamless mode is unknown.
        // Do not advance the generation here: the next good sample can confirm cadence.
        renewLease(token, now, target);
        int applied = targetRate();
        if (target > 0 && applied != target) outcome = "lease-not-active";
        Evaluation evaluation = new Evaluation(now, snapshots, evaluatedMode, applied,
            videoFps, uiFps, outcome, inspection.status(), cadenceEvidence);
        if (applied > 0 && "confirmed".equals(outcome)) lastConfirmed = evaluation;
        lastEvaluation = evaluation;
      } else {
        String outcome = current == null ? "no-visible-video"
            : first ? "first-sample" : "ui-moving-or-unconfirmed";
        invalidate(current == null ? "no-visible-video" : "ui-moving-or-unconfirmed");
        // This sampler's own invalidation clears cadence/lease, but its
        // current endpoint can seed the next interval. If an external event
        // also advanced the generation, token+1 will not match and the next
        // sample treats it as a new baseline instead.
        previousGeneration = token + 1;
        lastEvaluation = new Evaluation(now, snapshots, evaluatedMode, 0,
            videoFps, uiFps, outcome, inspection.status(), "not-used");
      }
    } catch (Throwable ignored) {
      previous = null;
      invalidate("evidence-unavailable");
      lastEvaluation = new Evaluation(SystemClock.elapsedRealtime(), snapshots,
          evaluatedMode, 0, -1, -1, "evidence-unavailable", inspection.status(), "not-used");
      delay = missingEvidenceDelay();
    }
    schedule(delay);
  }

  // IO thread only. No retries on input, scene, playback, screen or mode
  // changes after a native read failure/slow dump; ordinary display policy
  // resumes immediately. A process restart restores the existing sampler.
  private static void suspendReads(String why, long readStart, int evaluatedMode,
      VideoFrameEvidence.Inspection inspection) {
    long now = SystemClock.elapsedRealtime();
    lastReadMs = Math.max(0, now - readStart);
    readSuspended = why;
    previous = null;
    cancelSample();
    invalidate(why);
    lastEvaluation = new Evaluation(now, snapshots, evaluatedMode, 0,
        -1, -1, why, inspection.status(), "not-used");
  }

  // One expiry per evidence lease. The lock protects only local lease state
  // and handler messages; no SurfaceFlinger, WM or vendor calls run under it.
  private static final class LeaseExpiry implements Runnable {
    final long deadline;
    LeaseExpiry(long deadline) { this.deadline = deadline; }

    @Override public void run() {
      boolean expired = false;
      synchronized (LEASE_LOCK) {
        if (leaseExpiry != this || lease != deadline) return;
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining > 0 && main != null && main.postDelayed(this, remaining + 1)) return;
        leaseExpiry = null;
        expired = active;
        active = false;
        targetRate = 0;
        lease = 0;
        reason = "evidence-expired";
      }
      if (expired) notifyChange();
    }
  }

  private static void cancelExpiryLocked() {
    if (leaseExpiry != null && main != null) main.removeCallbacks(leaseExpiry);
    leaseExpiry = null;
  }

  private static void renewLease(long token, long now, int target) {
    boolean notify = false;
    synchronized (LEASE_LOCK) {
      // Input and scene changes can invalidate the evidence after SF was read.
      if (token != GENERATION.get() || !eligible() || recentInteraction()) return;
      boolean was = active;
      int oldTarget = targetRate;
      cancelExpiryLocked();
      if (target == 0) {
        active = false;
        targetRate = 0;
        lease = 0;
        reason = "cadence-or-mode-unconfirmed";
        notify = was;
      } else {
        lease = now + LEASE_MS;
        LeaseExpiry expiry = new LeaseExpiry(lease);
        leaseExpiry = expiry;
        if (main == null || !main.postDelayed(expiry, LEASE_MS + 1)) {
          leaseExpiry = null;
          active = false;
          targetRate = 0;
          lease = 0;
          reason = "expiry-schedule-failed";
          notify = was;
        } else {
          targetRate = target;
          active = true;
          reason = "verified-idle-playback";
          if (!was) {
            engaged++;
            notify = true;
          } else if (oldTarget != target) notify = true;
        }
      }
    }
    if (notify) notifyChange();
  }

  private static void invalidate(String why) {
    boolean was;
    synchronized (LEASE_LOCK) {
      GENERATION.incrementAndGet();
      was = active;
      active = false;
      targetRate = 0;
      lease = 0;
      reason = why;
      cancelExpiryLocked();
    }
    if (was) notifyChange();
  }

  private static void notifyChange() {
    Handler h = main;
    Runnable r = changed;
    if (h != null && r != null) h.post(r);
  }

  static String status() {
    Evaluation evaluation = lastEvaluation, confirmed = lastConfirmed;
    return "mode:" + VideoMode.label(Config.videoMode()) + ",targetHz:" + targetRate()
        + ",input:"
        + inputHook
        + ",mediaObserverRegistered:"
        + registered
        + ",eligible:"
        + eligible()
        + ",playing:"
        + playing
        + ",full:"
        + full
        + ",watching:"
        + watching()
        + ",readSuspended:" + readSuspended
        + ",lastReadMs:" + lastReadMs
        + ",snapshots:"
        + snapshots
        + ",engaged:"
        + engaged
        + ",uiFps:"
        + Math.round(uiFps * 10d) / 10d
        + ",videoFps:"
        + Math.round(videoFps * 10d) / 10d
        + ",reason:"
        + reason
        + ",lastEvaluation:{" + (evaluation == null ? "none" : evaluation.status()) + "}"
        + ",lastConfirmed:{" + (confirmed == null ? "none" : confirmed.status()) + "}";
  }
}
