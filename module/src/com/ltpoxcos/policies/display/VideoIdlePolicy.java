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
  private static volatile Handler main, io;
  private static Runnable changed;
  private static volatile String pkg = "", reason = "initializing";
  private static volatile int pid;
  private static volatile boolean full, enabled, inputHook, held, playing, active;
  private static volatile long lastInput, lease;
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
  private static long previousAt;
  private static volatile long snapshots, engaged;
  private static volatile double uiFps = -1, videoFps = -1;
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

  private static boolean registered;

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
    on = on && Config.refresh("video");
    if (Objects.equals(pkg, next) && pid == process && full == fullscreen && enabled == on) return;
    boolean wasEnabled = enabled;
    pkg = next;
    pid = process;
    full = fullscreen;
    enabled = on;
    // Remember the latest owner even when disabled; do not schedule evidence
    // work for every background focus change while the policy is inactive.
    if (!wasEnabled && !on) return;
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
      boolean wasEnabled = enabled;
      enabled = false;
      held = false;
      invalidate("screen-off");
      Handler h = io;
      if (h != null && wasEnabled)
        h.post(() -> {
          // A fast wake/re-enable may already have selected a new owner.
          if (!enabled) select();
        });
    }
  }

  // Called on the evidence worker. Keep the active-session list observer
  // registered, but release per-session playback callbacks while disabled.
  private static void detachSelected() {
    MediaController previousOwner = selected;
    MediaController.Callback previousCallback = callback;
    selected = null;
    callback = null;
    if (previousOwner != null && previousCallback != null)
      try {
        previousOwner.unregisterCallback(previousCallback);
      } catch (Throwable ignored) {
      }
  }

  private static void select() {
    if (!enabled) {
      detachSelected();
      previous = null;
      missingEvidence = 0;
      playing = false;
      cancelSample();
      return;
    }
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
    detachSelected();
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
            if (enabled && selected == owner && callback == this) state(s);
          }

          @Override
          public void onSessionDestroyed() {
            if (enabled && selected == owner && callback == this) {
              selected = null;
              callback = null;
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
    return Config.refresh("video")
        && active
        && eligible()
        && !recentInteraction()
        && SystemClock.elapsedRealtime() < lease;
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
    long delay = 1000;
    try {
      VideoFrameEvidence.Sample current =
          VideoFrameEvidence.parse(SurfaceSnapshot.read(), owner, process);
      long now = SystemClock.elapsedRealtime();
      snapshots++;
      if (token != GENERATION.get()
          || !eligible()
          || recentInteraction()
          || !owner.equals(pkg)
          || pid != process) {
        previous = null;
        schedule(1000);
        return;
      }
      long elapsed = now - previousAt;
      if (previous != null
          && current != null
          && elapsed > 0
          && previous.ui == current.ui
          && previous.video == current.video) {
        uiFps = (current.uiFrame - previous.uiFrame) * 1000d / elapsed;
        videoFps = (current.videoFrame - previous.videoFrame) * 1000d / elapsed;
      } else {
        uiFps = -1;
        videoFps = -1;
      }
      boolean first = previous == null;
      boolean good =
          VideoFrameEvidence.stablePlayback(
              previous, current, elapsed, !held && now - lastInput >= 4000);
      previous = current;
      previousAt = now;
      if (current == null) delay = missingEvidenceDelay();
      else {
        missingEvidence = 0;
        if (first) delay = 500;
      }
      if (good) {
        renewLease(token, now);
      } else invalidate(current == null ? "no-visible-video" : "ui-moving-or-unconfirmed");
    } catch (Throwable ignored) {
      previous = null;
      invalidate("evidence-unavailable");
      delay = missingEvidenceDelay();
    }
    schedule(delay);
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

  private static void renewLease(long token, long now) {
    boolean notify = false;
    synchronized (LEASE_LOCK) {
      // Input and scene changes can invalidate the evidence after SF was read.
      if (token != GENERATION.get() || !eligible() || recentInteraction()) return;
      boolean was = active;
      cancelExpiryLocked();
      lease = now + LEASE_MS;
      LeaseExpiry expiry = new LeaseExpiry(lease);
      leaseExpiry = expiry;
      if (main == null || !main.postDelayed(expiry, LEASE_MS + 1)) {
        leaseExpiry = null;
        active = false;
        lease = 0;
        reason = "expiry-schedule-failed";
        notify = was;
      } else {
        active = true;
        reason = "verified-idle-playback";
        if (!was) {
          engaged++;
          notify = true;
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
    return "input:"
        + inputHook
        + ",playing:"
        + playing
        + ",full:"
        + full
        + ",watching:"
        + watching()
        + ",snapshots:"
        + snapshots
        + ",engaged:"
        + engaged
        + ",uiFps:"
        + Math.round(uiFps * 10d) / 10d
        + ",videoFps:"
        + Math.round(videoFps * 10d) / 10d
        + ",reason:"
        + reason;
  }
}
