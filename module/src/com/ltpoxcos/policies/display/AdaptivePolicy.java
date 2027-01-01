package com.ltpoxcos;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.Display;
import android.view.WindowManager;
import com.ltpoxcos.xp.*;
import java.io.PrintWriter;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 165 interaction, validatedIME60, and verified idle-playback ceiling60. */
final class AdaptivePolicy {
  private static final long RATE_STATUS_RETRY_COOLDOWN_MS = 60000;
  private static volatile Object director;
  private static volatile Context context;
  private static Handler worker;
  private static volatile boolean voteHook, sceneHook, focusHook, dumpHook, ready, ime, interactive;
  private static volatile boolean specialRateActive, animationOverrideActive, shadeCeilingActive;
  private static volatile int activeSpecialRate;
  private static volatile boolean recentsProtectedSurface = true;
  private static volatile WakeGate.PanelState panelState = WakeGate.PanelState.OTHER;
  private static final WakeGate WAKE_GATE = new WakeGate();
  private static final UnlockBoost UNLOCK = new UnlockBoost();
  private static final Set<String> activeCameraOwners = ConcurrentHashMap.newKeySet();
  private static volatile Set<String> launcherPackages = Collections.emptySet();
  private static volatile String cameraWatchStatus = "not-started", keyguardStatus = "not-checked";
  private static volatile String launcherLookupStatus = "not-loaded";
  private static boolean homeObserversReady, homeDefaultResolved;
  private static volatile String defaultHomePackage = "";
  private static volatile String launcher90VoteOwner = "";
  private static volatile long launcher90VoteRewrites, app90VoteRewrites;
  private static long lastHomeLookupMs = -1;
  private static final long HOME_LOOKUP_COOLDOWN_MS = 2000;
  private static boolean cos17HomeLookup() {
    return OpFrameRequest.cos17TestBuild(android.os.Build.MODEL, android.os.Build.DISPLAY,
        android.os.Build.VERSION.SDK_INT);
  }
  static boolean cos17App90Target(String owner, int rate) {
    return cos17HomeLookup() && (rate == 120 || rate == 165)
        && Hook.mappedRate(rate) && Hook.ordinaryHighRatePackage(owner)
        && !"com.android.systemui".equals(owner) && !"com.android.settings".equals(owner)
        && !"com.ltpoxcos".equals(owner) && Config.profile(owner) == null && !Config.fixed();
  }
  // Existing focus callbacks run on the adaptive worker, never the WM lock.
  private static void refreshHomeLookup() {
    HomeLauncherLookup.Result result = HomeLauncherLookup.read(context);
    launcherPackages = result.packages;
    homeDefaultResolved = result.resolved;
    defaultHomePackage = result.defaultHome;
    lastHomeLookupMs = SystemClock.elapsedRealtime();
    launcherLookupStatus = "packages:" + result.packages + "," + result.status
        + ",observers:" + homeObserversReady;
  }
  private static final Runnable homeChanged = () -> {
    Set<String> before = launcherPackages;
    String previousDefault = defaultHomePackage;
    refreshHomeLookup();
    if (!before.equals(launcherPackages) || !previousDefault.equals(defaultHomePackage)) {
      AnimationPolicy.refresh();
      recompute(RecomputeSource.STATE);
    } else publishRateStatusIfChanged();
  };
  private static void maybeRefreshHomeOnFocus() {
    // Recovery only after a real foreground package change, if the default
    // remains unresolved or role observation could not bind. No recurring timer.
    if (!cos17HomeLookup() || (homeDefaultResolved && homeObserversReady)) return;
    long now = SystemClock.elapsedRealtime();
    if (lastHomeLookupMs < 0 || now - lastHomeLookupMs >= HOME_LOOKUP_COOLDOWN_MS)
      refreshHomeLookup();
  }
  private static AppOpsManager.OnOpActiveChangedListener cameraOpListener;
  private static volatile int cap;
  // Only the adaptive worker writes these two records. Reuse them rather than
  // allocating a string key on every recomputation.
  private static PolicyState appliedAppPolicy = new PolicyState();
  private static PolicyState nextAppPolicy = new PolicyState();
  private static boolean nativeFixedHeld;
  private static int physicalUserPriority = -1;
  private static volatile boolean highAppEligible, highSurfaceEligible;
  private static volatile String highAppOwner = "";
  private static volatile long highPeakOverrides;
  private static volatile String highPickerOwner = "";
  private static int appRenderPriority = -1, appBasePriority = -1;
  private static volatile long highRenderOverrides, highBaseOverrides;
  private static volatile String baseModeStatus = "not-observed";
  static void highPickerObserved(String owner, boolean eligible) {
    String next = eligible ? owner : "";
    if (!next.equals(highPickerOwner)) {
      highPickerOwner = next;
      Handler h = worker;
      if (h != null) h.post(transitionNotify);
    }
  }
  static boolean transitionCapAllowed() {
    return ready && interactive && panelState == WakeGate.PanelState.ON
        && Config.on("refresh") && !activeRequest() && !specialRateActive;
  }
  static String recentsBlockReason() {
    if (!ready) return "not-ready";
    if (!interactive || panelState != WakeGate.PanelState.ON) return "panel";
    if (!Config.on("refresh")) return "disabled";
    if (activeRequest()) return "active-request";
    if (recentsProtectedSurface) return "protected-surface";
    return "none";
  }
  static boolean highAppRateAllowed(String owner) {
    return Config.snapshotReady() && highAppEligible && owner != null && owner.equals(highAppOwner)
        && Config.foregroundOwner(owner) && Config.effectiveRate() > 60
        && transitionCapAllowed() && !BatteryDisplayPolicy.capEnabled()
        && AnimationPolicy.appTransitionCap() == 0;
  }
  // Scene identity is retained to keep all live policy evaluations intact.
  private static volatile String pkg = "", reason = "initializing", fault = "none";
  private static volatile int pid;
  private static volatile boolean sceneFull, rawIme;
  private static volatile Rect imeBounds;
  private static volatile String lastImeBoundsStatus = "not observed";
  private static volatile long voteReads, policyChanges, sceneReads;
  private static volatile long recomputeRuns, recomputeUnchanged;
  // WM callbacks already capture immutable snapshots; counters are observational only.
  private static volatile long focusCallbacks, traversalCallbacks, sceneSnapshotReuses;
  private static volatile long sceneDispatches, sceneApplySkips, scenePosts, scenePostFailures;
  private static volatile Scene lastHiddenScene;
  private static boolean sceneApplied;
  private static volatile long rateStatusChecks, rateStatusSkips, rateStatusPublishes;

  // Worker-owned counters. Attribute a pass to the callback that actually
  // executes it, not to the underlying (possibly coalesced) notifications.
  private enum RecomputeSource {
    FOCUS("focus"), STATE("state"), CONFIG("config"), POWER("power"), UNLOCK("unlock"),
    WAKE_TIMER("wakeTimer"), IME_SCROLL("imeScroll"), IME_SETTLE("imeSettle"),
    VIDEO("video"), IDLE_144("idle144"), CAMERA("camera"), VENDOR_RETRY("vendorRetry"),
    INIT("init"), RECOVERY("recovery"), DIRECT("direct");

    final String label;
    long runs, unchanged;

    RecomputeSource(String label) { this.label = label; }
  }

  private enum StateInvalidation {
    DISPLAY("display"), OEM_MODE("oemMode"), SHADE("shade");

    final String label;
    final java.util.concurrent.atomic.AtomicLong requests =
        new java.util.concurrent.atomic.AtomicLong();

    StateInvalidation(String label) { this.label = label; }
  }

  private static String recomputeSourceCounts(boolean unchanged) {
    StringBuilder out = new StringBuilder();
    for (RecomputeSource source : RecomputeSource.values()) {
      if (out.length() != 0) out.append(';');
      out.append(source.label).append('=').append(unchanged ? source.unchanged : source.runs);
    }
    return out.toString();
  }

  private static String stateInvalidationCounts() {
    StringBuilder out = new StringBuilder();
    for (StateInvalidation source : StateInvalidation.values()) {
      if (out.length() != 0) out.append(';');
      out.append(source.label).append('=').append(source.requests.get());
    }
    return out.toString();
  }
  private static volatile float resolvedPhysicalMax = -1f, resolvedRenderMax = -1f;
  private static Method physicalVote, renderVote, notifySpecs;
  private static Constructor<?> combined;
  private static int priority, baselinePriority;
  private static volatile boolean specsDeoptimized;
  private static final java.util.concurrent.atomic.AtomicReference<Scene> PENDING =
      new java.util.concurrent.atomic.AtomicReference<>();
  private static final java.util.concurrent.atomic.AtomicBoolean SCENE_POSTED =
      new java.util.concurrent.atomic.AtomicBoolean();
  private static final java.util.concurrent.atomic.AtomicBoolean IME_SCROLL_POSTED =
      new java.util.concurrent.atomic.AtomicBoolean();
  private static final java.util.concurrent.atomic.AtomicBoolean RATE_REPORT_POSTED =
      new java.util.concurrent.atomic.AtomicBoolean();
  private static final java.util.concurrent.atomic.AtomicBoolean STATE_RECOMPUTE_POSTED =
      new java.util.concurrent.atomic.AtomicBoolean();
  private static final java.util.concurrent.atomic.AtomicLong stateRecomputeRequests =
      new java.util.concurrent.atomic.AtomicLong();
  private static final java.util.concurrent.atomic.AtomicLong stateRecomputeCoalesced =
      new java.util.concurrent.atomic.AtomicLong();
  private static volatile long stateRecomputeRuns;
  private static final ImeLatch IME = new ImeLatch();
  private static boolean imeHidePending;
  private static volatile long imeTimerPosts, imeTimerCancels, imeTimerRuns;
  private static final Runnable IME_SETTLEMENT = AdaptivePolicy::settleIme;
  private static boolean userPresentPending;
  // Worker-owned absolute uptime deadline; zero means no callback queued.
  private static long wakeScheduledAt;
  private static volatile long wakeTimerPosts, wakeTimerReuses, wakeTimerCancels;
  private static final Runnable wakeDeadline = () -> {
    wakeScheduledAt = 0;
    recompute(RecomputeSource.WAKE_TIMER);
  };

  private static void scheduleWakeDeadline(long now, long remaining) {
    long deadline = remaining > 0 ? now + remaining : 0;
    if (deadline == wakeScheduledAt) {
      if (deadline != 0) wakeTimerReuses++;
      return;
    }
    if (wakeScheduledAt != 0) {
      worker.removeCallbacks(wakeDeadline);
      wakeTimerCancels++;
      wakeScheduledAt = 0;
    }
    if (deadline != 0 && worker.postDelayed(wakeDeadline,
        Math.max(0L, deadline - SystemClock.uptimeMillis()))) {
      wakeScheduledAt = deadline;
      wakeTimerPosts++;
    }
  }
  private static volatile long vendorRetryScheduledAt;
  private static final Runnable vendorRateRetry =
      () -> {
        vendorRetryScheduledAt = 0;
        recompute(RecomputeSource.VENDOR_RETRY);
      };
  private static volatile String imeSource = "unknown";
  // Only the adaptive worker builds keys. Pending/published keys remain immutable.
  private static final StringBuilder RATE_STATUS_KEY = new StringBuilder(512);
  private static String lastPublishedRateStatus = "";
  private static String pendingRateStatus = "";
  private static String failedRateStatus = "";
  private static long nextRateStatusAttempt;

  // -1: native metadata unavailable; 0: closed; 1: focused shade.
  private static volatile int nativeShade = -1;
  private static volatile long shadeStarts, shadeEnds;
  private static volatile int lastShadeTarget;
  private static boolean shadeWasActive;

  private static boolean shadeDetected() {
    return nativeShade < 0 ? Config.on("shade_open") : nativeShade == 1;
  }

  private static String shadeSource() {
    return nativeShade < 0 ? "accessibility" : "native-focus";
  }

  /** Same fields as the original policy key; cap is compared separately. */
  static final class PolicyState {
    String pkg;
    int effectiveRate, lockRate, cameraRate, shadeRate, launcherRate, unlock;
    boolean fixed, explicitProfile, batterySaver;
    boolean lockActive, cameraActive, shadeActive, launcherActive, animationOverride;
    boolean highApp, highSurface, launcher90Vote;
    WakeGate.PanelState panel;

    boolean sameAs(PolicyState other) {
      return Objects.equals(pkg, other.pkg)
          && effectiveRate == other.effectiveRate
          && fixed == other.fixed
          && explicitProfile == other.explicitProfile
          && batterySaver == other.batterySaver
          && lockRate == other.lockRate
          && cameraRate == other.cameraRate
          && shadeRate == other.shadeRate
          && launcherRate == other.launcherRate
          && lockActive == other.lockActive
          && cameraActive == other.cameraActive
          && shadeActive == other.shadeActive
          && launcherActive == other.launcherActive
          && animationOverride == other.animationOverride
          && panel == other.panel
          && unlock == other.unlock
          && highApp == other.highApp
          && highSurface == other.highSurface
          && launcher90Vote == other.launcher90Vote;
    }
  }

  private static final class Scene {
    final String pkg;
    final int pid;
    final boolean ime, full;
    final Rect imeBounds;
    final int shade;

    Scene(String p, int process, boolean shown) {
      this(p, process, shown, false);
    }

    Scene(String p, int process, boolean shown, boolean fullscreen) {
      this(p, process, shown, fullscreen, null);
    }

    Scene(String p, int process, boolean shown, boolean fullscreen, Rect bounds) {
      this(p, process, shown, fullscreen, bounds, -1);
    }

    Scene(String p, int process, boolean shown, boolean fullscreen, Rect bounds, int shadeState) {
      shade = shadeState;
      pkg = p;
      pid = process;
      ime = shown;
      full = fullscreen;
      imeBounds = bounds;
    }
  }

  static void systemModeChanged() {
    scheduleStateRecompute(StateInvalidation.OEM_MODE);
  }

  static void imeScrollInteraction() {
    long now = SystemClock.elapsedRealtime();
    if (!Config.refresh("ime") || !ime || !IME.scrollInteraction(now)) return;
    Handler h = worker;
    if (h == null || !IME_SCROLL_POSTED.compareAndSet(false, true)) return;
    h.post(
        () -> {
          IME_SCROLL_POSTED.set(false);
          long at = SystemClock.elapsedRealtime();
          ime = Config.refresh("ime") && IME.value(at);
          if (ime && IME.scrolling(at)) {
            recompute(RecomputeSource.IME_SCROLL);
          } else {
            syncImeSettlement(at);
          }
        });
  }

  static void install(ClassLoader cl) {
    VendorAppRatePolicy.install(cl);
    android.os.HandlerThread thread = new android.os.HandlerThread("LTPO-X-COSAdaptive");
    thread.start();
    worker =
        new Handler(thread.getLooper()) {
          @Override
          public void dispatchMessage(android.os.Message message) {
            try {
              super.dispatchMessage(message);
            } catch (Throwable t) {
              // A failed optional adapter must never terminate system_server.
              fault = "worker-disabled-" + t.getClass().getSimpleName();
              ready = false;
              recompute(RecomputeSource.RECOVERY);
            }
          }
        };
    UNLOCK.install(cl, worker, () -> recompute(RecomputeSource.UNLOCK));
    try {
      Class<?> d = Class.forName("com.android.server.display.mode.DisplayModeDirector", false, cl);
      Class<?> v = Class.forName("com.android.server.display.mode.Vote", false, cl);
      Class<?> storage = Class.forName("com.android.server.display.mode.VotesStorage", false, cl);
      Class<?> combo = Class.forName("com.android.server.display.mode.CombinedVote", false, cl);
      priority = integer(v, "PRIORITY_FLICKER_REFRESH_RATE_SWITCH");
      baselinePriority = integer(v, "PRIORITY_USER_SETTING_PEAK_RENDER_FRAME_RATE");
      try {
        physicalUserPriority = integer(v, "PRIORITY_USER_SETTING_PEAK_REFRESH_RATE");
      } catch (Throwable ignored) {
      }
      int thermal = integer(v, "PRIORITY_SKIN_TEMPERATURE");
      int app = integer(v, "PRIORITY_APP_REQUEST_BASE_MODE_REFRESH_RATE");
      appBasePriority = app;
      try {
        appRenderPriority = integer(v, "PRIORITY_APP_REQUEST_RENDER_FRAME_RATE_RANGE");
      } catch (Throwable ignored) {}
      if (!(app < baselinePriority && baselinePriority < priority && priority < thermal))
        throw new IllegalStateException("priority-order");
      physicalVote = v.getDeclaredMethod("forPhysicalRefreshRates", float.class, float.class);
      renderVote = v.getDeclaredMethod("forRenderFrameRates", float.class, float.class);
      physicalVote.setAccessible(true);
      renderVote.setAccessible(true);
      combined = combo.getDeclaredConstructor(List.class);
      combined.setAccessible(true);
      notifySpecs = d.getDeclaredMethod("notifyDesiredDisplayModeSpecsChangedLocked");
      notifySpecs.setAccessible(true);
      Method getSpecs = d.getDeclaredMethod("getDesiredDisplayModeSpecs", int.class);
      Method votes = storage.getDeclaredMethod("getVotes", int.class);
      if (!SparseArray.class.isAssignableFrom(votes.getReturnType()))
        throw new IllegalStateException("votes-type");
      XC_MethodHook.Unhook a =
          XposedBridge.hookMethod(
              getSpecs,
              new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                  if (!Integer.valueOf(0).equals(p.args[0])) return;
                  director = p.thisObject;
                  Object c = field(director, "mContext");
                  if (c instanceof Context && context == null) {
                    context = (Context) c;
                    worker.post(AdaptivePolicy::initialize);
                  }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                  if (!Integer.valueOf(0).equals(p.args[0]) || p.getThrowable() != null) return;
                  Object ranges = field(p.getResult(), "primary");
                  String previousBaseMode = baseModeStatus;
                  baseModeStatus = String.valueOf(field(p.getResult(), "baseModeId"));
                  if (cap > 0 && Config.on("refresh")) {
                    try {
                      int transition = AnimationPolicy.appTransitionCap();
                      clampResolvedRanges(p.getResult(), transition > 0 ? Math.min(cap, transition) : cap);
                    } catch (Throwable t) {
                      fault = "resolved-cap-" + t.getClass().getSimpleName();
                    }
                  }
                  Object physical = field(field(ranges, "physical"), "max");
                  Object render = field(field(ranges, "render"), "max");
                  float nextPhysicalMax =
                      physical instanceof Number ? ((Number) physical).floatValue() : -1f;
                  float nextRenderMax =
                      render instanceof Number ? ((Number) render).floatValue() : -1f;
                  if (Float.compare(resolvedPhysicalMax, nextPhysicalMax) != 0
                      || Float.compare(resolvedRenderMax, nextRenderMax) != 0
                      || !previousBaseMode.equals(baseModeStatus)) {
                    resolvedPhysicalMax = nextPhysicalMax;
                    resolvedRenderMax = nextRenderMax;
                    scheduleRateReport();
                  }
                }
              });
      XC_MethodHook.Unhook b =
          XposedBridge.hookMethod(
              votes,
              new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                  int unlock = unlockTarget();
                  int limit = unlock > 0 ? unlock : cap;
                  if (unlock == 0 && limit > 0
                      && (!ime || IME.scrolling(SystemClock.elapsedRealtime()))
                      && !specialRateActive
                      && !animationOverrideActive
                      && VideoIdlePolicy.recentInteraction())
                    limit = Config.effectiveRate();
                  if (limit > 0) limit = BatteryDisplayPolicy.limit(limit);
                  int transition = AnimationPolicy.appTransitionCap();
                  if (unlock == 0 && transition > 0 && limit > 0)
                    limit = Math.min(limit, transition);
                  if (!Config.snapshotReady() || !Config.on("refresh")
                      || !ready
                      || limit == 0
                      || !Integer.valueOf(0).equals(p.args[0])
                      || p.getThrowable() != null
                      || !(p.getResult() instanceof SparseArray)) return;
                  // Only the captured director's storage; never another display/director.
                  if (p.thisObject != field(director, "mVotesStorage")) return;
                  try {
                    SparseArray<?> original = (SparseArray<?>) p.getResult();
                    SparseArray<Object> copy = new SparseArray<>();
                    for (int i = 0; i < original.size(); i++)
                      copy.put(original.keyAt(i), original.valueAt(i));
                    boolean raisedDefault =
                        (specialRateActive || animationOverrideActive)
                            && limit > Config.effectiveRate();
                    boolean highApp = unlock == 0 && limit > 60 && highAppRateAllowed(pkg)
                        && pkg.equals(highPickerOwner)
                        && (limit > 120 || Config.explicitProfile());
                    boolean highSurface = unlock == 0 && limit > 120 && highSurfaceEligible
                        && !activeRequest() && !BatteryDisplayPolicy.capEnabled();
                    if (unlock > 0 || Config.explicitProfile() || raisedDefault || highApp || highSurface) {
                      if (highApp || highSurface) {
                        highPeakOverrides++;
                        // Only ordinary stock render ranges below the configured ceiling.
                        if ((highSurface || pkg.equals(highPickerOwner)) && appRenderPriority >= 0
                            && appRenderPriority < baselinePriority) {
                          Object appVote = copy.get(appRenderPriority);
                          Object range = field(appVote, "mRefreshRateVote");
                          if (range == null) range = appVote;
                          Object min = field(range, "mMinRefreshRate");
                          Object max = field(range, "mMaxRefreshRate");
                          if (appVote != null && appVote.getClass().getSimpleName().equals("RenderVote")
                              && min instanceof Number && max instanceof Number
                              && ((Number) min).floatValue() == 0f
                              && ((Number) max).floatValue() < limit - 0.1f
                              && (Math.abs(((Number) max).floatValue() - 120f) < 0.1f
                                  || (Config.explicitProfile() && !VideoIdlePolicy.playingVideo()
                                      && (Math.abs(((Number) max).floatValue() - 60f) < 0.1f
                                          || Math.abs(((Number) max).floatValue() - 90f) < 0.1f)))) {
                            copy.put(appRenderPriority, renderVote.invoke(null, 0f, (float) limit));
                            highRenderOverrides++;
                            // Remove only a matching ordinary base-mode preference, not safety votes.
                            if ((highSurface || Config.explicitProfile()) && !VideoIdlePolicy.playingVideo()
                                && appBasePriority >= 0 && appBasePriority < baselinePriority) {
                              Object base = copy.get(appBasePriority);
                              Object rate = field(base, "mAppRequestBaseModeRefreshRate");
                              if (base != null && base.getClass().getSimpleName().equals("BaseModeRefreshRateVote")
                                  && rate instanceof Number && Math.abs(((Number) rate).floatValue()
                                      - ((Number) max).floatValue()) < 0.1f) {
                                // Let the director select a supported mode at the requested rate;
                                // size, thermal, biometric and other native votes remain intact.
                                try {
                                  Constructor<?> ctor = base.getClass().getDeclaredConstructor(float.class);
                                  ctor.setAccessible(true);
                                  copy.put(appBasePriority, ctor.newInstance((float) limit));
                                  highBaseOverrides++;
                                } catch (ReflectiveOperationException unsupported) {
                                  copy.remove(appBasePriority);
                                }
                              }
                            }
                          }
                        }
                      }
                      // Replace only user peak votes in our returned copy, never thermal/FOD or
                      // native storage.
                      copy.remove(baselinePriority);
                      if (physicalUserPriority >= 0 && physicalUserPriority < baselinePriority)
                        copy.remove(physicalUserPriority);
                    }
                    // Test5 verified the exact 0..90/base90 pair for HOME;
                    // the earlier Docs capture contains the same native pair.
                    // Do not change the picker ID independently of the paired votes.
                    if (cos17HomeLookup() && unlock == 0 && transition == 0
                        && (limit == 120 || limit == 165) && interactive && sceneFull
                        && panelState == WakeGate.PanelState.ON && Config.foregroundOwner(pkg)
                        && !Config.fixed() && !activeRequest() && !rawIme
                        && !recentsProtectedSurface && !BatteryDisplayPolicy.capEnabled()
                        && !VideoIdlePolicy.playingVideo() && AnimationPolicy.thermalAllowsRate(limit)) {
                      boolean home = !launcher90VoteOwner.isEmpty() && launcher90VoteOwner.equals(pkg)
                          && defaultHomePackage.equals(pkg) && Config.launcherRate() == limit
                          && Config.profile(pkg) == null && (limit == 120 || Hook.mappedRate(limit));
                      boolean app = cos17App90Target(pkg, limit) && limit == Config.effectiveRate()
                          && highAppRateAllowed(pkg) && pkg.equals(highPickerOwner)
                          && !animationOverrideActive && !isLauncherPackage(pkg);
                      if ((home || app) && rewritePaired90Votes(copy, limit)) {
                        if (home) launcher90VoteRewrites++;
                        else app90VoteRewrites++;
                      }
                    }
                    int baselineRate = unlock > 0 ? unlock : Math.max(Config.effectiveRate(), limit);
                    addCeiling(copy, baselinePriority, baselineRate, baselineRate);
                    if ((unlock > 0 || Config.fixed() && transition == 0)
                        && interactive
                        && (unlock > 0 || (!activeRequest()
                        && !specialRateActive
                        && !animationOverrideActive))) {
                      List<Object> fixed = new ArrayList<>();
                      Object old = copy.get(baselinePriority);
                      if (old != null) fixed.add(old);
                      fixed.add(
                          physicalVote.invoke(
                              null,
                              (float) baselineRate,
                              (float) baselineRate + 0.01f));
                      fixed.add(
                          renderVote.invoke(
                              null,
                              (float) baselineRate,
                              (float) baselineRate + 0.01f));
                      copy.put(baselinePriority, combined.newInstance(fixed));
                    }
                    if (unlock == 0 && (transition > 0 || shadeCeilingActive || limit < Config.effectiveRate()
                        || activeRequest()
                        || BatteryDisplayPolicy.capEnabled()
                        || (!Config.explicitProfile()
                            && Config.effectiveRate() < RateProfile.HIGH))) {
                      addCeiling(copy, priority, limit, limit);
                    }
                    p.setResult(copy);
                    voteReads++;
                  } catch (Throwable t) {
                    fault = "vote-" + t.getClass().getSimpleName();
                  }
                }
              });
      voteHook = a != null && b != null;
      if (voteHook) specsDeoptimized = XposedBridge.deoptimize(getSpecs);
      if (!voteHook) {
        if (a != null) a.unhook();
        if (b != null) b.unhook();
      }
    } catch (Throwable t) {
      fault = "vote-adapter-" + t.getClass().getSimpleName();
    }
    Hook.recordBinding("display.votes", voteHook ? "bound:2" : "hook-failed");
    try {
      Class<?> dc = Class.forName("com.android.server.wm.DisplayContent", false, cl);
      XC_MethodHook capture =
          new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
              if (p.getThrowable() == null) captureScene(p.thisObject, false);
            }
          };
      Method traversal = dc.getDeclaredMethod("applySurfaceChangesTransaction");
      sceneHook = XposedBridge.hookMethod(traversal, capture) != null;
      Hook.recordBinding("display.scene", sceneHook ? "bound:1" : "hook-failed");
      if (sceneHook) XposedBridge.deoptimize(traversal);
      // Ordinary app focus changes may finish without a later WM surface traversal.
      // Read after the verified ColorOS17 focus method has committed mCurrentFocus.
      String focusBinding = "not-found";
      try {
        Method focus =
            dc.getDeclaredMethod("updateFocusedWindowLocked", int.class, boolean.class, int.class);
        if (focus.getReturnType() == boolean.class) {
          focusHook = XposedBridge.hookMethod(focus, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
              if (p.getThrowable() == null) captureScene(p.thisObject, true);
            }
          }) != null;
          focusBinding = focusHook ? "bound:1" : "hook-failed";
          if (focusHook) XposedBridge.deoptimize(focus);
        } else focusBinding = "signature-mismatch:" + focus.getReturnType().getSimpleName();
        for (String owner :
            new String[] {
              "com.android.server.wm.RootWindowContainer",
              "com.android.server.wm.WindowManagerService"
            })
          try {
            XposedBridge.deoptimize(
                Class.forName(owner, false, cl)
                    .getDeclaredMethod("updateFocusedWindowLocked", int.class, boolean.class));
          } catch (Throwable ignored) {
          }
      } catch (NoSuchMethodException ignored) {
        focusBinding = "not-found";
      } catch (Throwable error) {
        focusBinding = "adapter-error:" + error.getClass().getSimpleName();
      }
      Hook.recordBinding("display.focus", focusBinding);

    } catch (Throwable t) {
      fault = "scene-adapter-" + t.getClass().getSimpleName();
      Hook.recordBinding(
          "display.scene",
          sceneHook ? "bound:1" : "adapter-error:" + t.getClass().getSimpleName());
      Hook.recordBinding(
          "display.focus",
          focusHook ? "bound:1" : "adapter-error:" + t.getClass().getSimpleName());
    }
    VideoIdlePolicy.installInput(cl);
    // Diagnostics are query-only and never include media titles/URIs.
    try {
      Class<?> d = Class.forName("com.android.server.display.mode.DisplayModeDirector", false, cl);
      dumpHook =
          XposedBridge.hookMethod(
                  d.getDeclaredMethod("dump", PrintWriter.class),
                  new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                      ((PrintWriter) p.args[0]).println(status());
                    }
                  })
              != null;
      Hook.recordBinding("display.dump", dumpHook ? "bound:1" : "hook-failed");
    } catch (Throwable error) {
      Hook.recordBinding("display.dump", "adapter-error:" + error.getClass().getSimpleName());
    }
  }

  private static void captureScene(Object display, boolean focusCallback) {
    sceneReads++;
    if (focusCallback) focusCallbacks++;
    else traversalCallbacks++;
    try {
      if (!Integer.valueOf(0).equals(XposedHelpers.callMethod(display, "getDisplayId"))) return;
      Object focus = field(display, "mCurrentFocus");
      Object focusAttrs = field(focus, "mAttrs");
      Object owner = focus == null ? null : XposedHelpers.callMethod(focus, "getOwningPackage");
      int shade = focusAttrs instanceof WindowManager.LayoutParams && owner instanceof String
          ? (((WindowManager.LayoutParams) focusAttrs).type == 2040
              && "com.android.systemui".equals(owner) ? 1 : 0) : -1;
      Object keyboard = field(display, "mInputMethodWindow");
      Object attr = field(keyboard, "mAttrs");
      boolean shown;
      Rect bounds = null;
      try {
        Object controller = XposedHelpers.callMethod(display, "getInsetsStateController");
        Object provider = XposedHelpers.callMethod(controller, "getImeSourceProvider");
        shown = Boolean.TRUE.equals(XposedHelpers.callMethod(provider, "isImeShowing"));
        Object frame = field(field(provider, "mSource"), "mFrame");
        if (shown && frame instanceof Rect && !((Rect) frame).isEmpty())
          bounds = new Rect((Rect) frame);
        imeSource = "insets-provider";
      } catch (Throwable unsupported) {
        shown =
            attr instanceof WindowManager.LayoutParams
                && ((WindowManager.LayoutParams) attr).type
                    == WindowManager.LayoutParams.TYPE_INPUT_METHOD
                && Boolean.TRUE.equals(XposedHelpers.callMethod(keyboard, "isVisible"))
                && Boolean.TRUE.equals(XposedHelpers.callMethod(keyboard, "isDisplayed"));
        imeSource = "window-fallback";
      }
      if (focus == null
          || (focusAttrs instanceof WindowManager.LayoutParams
              && (((WindowManager.LayoutParams) focusAttrs).type
                      == WindowManager.LayoutParams.TYPE_INPUT_METHOD
                  || ((WindowManager.LayoutParams) focusAttrs).type
                      == WindowManager.LayoutParams.TYPE_INPUT_METHOD_DIALOG))) {
        enqueueCapturedScene(pkg, pid, shown, sceneFull, bounds, shade);
        return;
      }
      Object session = field(focus, "mSession"), process = field(session, "mPid");
      boolean full = false;
      try {
        Object task = XposedHelpers.callMethod(focus, "getTask");
        full = Boolean.FALSE.equals(XposedHelpers.callMethod(task, "inMultiWindowMode"));
      } catch (Throwable ignored) {
      }
      enqueueCapturedScene(
          owner instanceof String ? (String) owner : "",
          process instanceof Number ? ((Number) process).intValue() : 0,
          shown, full, bounds, shade);
    } catch (Throwable t) {
      fault = "scene-" + t.getClass().getSimpleName();
    }
  }

  private static void initialize() {
    if (context == null || powerRegistered) return;
    ready = voteHook;
    Config.listen(
        () ->
            worker.post(
                () -> {
                  RefreshModePolicy.sync(context, Config.on("refresh"));
                  Hook.configurationChanged();
                  NativeIdlePolicy.refresh();
                  NativeReservePolicy.refresh();
                  AnimationPolicy.refresh();
                  cap = -1;
                  recompute(RecomputeSource.CONFIG);
                }));
    Config.listenShade(() -> scheduleStateRecompute(StateInvalidation.SHADE));
    Config.listenLoadStatus(() -> worker.post(AdaptivePolicy::publishRateStatusIfChanged));
    Config.initForSystemServer(context);
    AnimationPolicy.registerShellRecents(context, worker);
    watchCameraActivity(context);
    if (cos17HomeLookup()) {
      homeObserversReady = HomeLauncherLookup.listen(context, worker, homeChanged);
      refreshHomeLookup();
    } else loadLauncherPackages(context);
    registerDisplayListener(context);
    Idle144Policy.start(worker, () -> recompute(RecomputeSource.IDLE_144));
    VideoIdlePolicy.start(context, worker, () -> recompute(RecomputeSource.VIDEO));
    android.content.IntentFilter f = new android.content.IntentFilter();
    f.addAction(android.content.Intent.ACTION_SCREEN_OFF);
    f.addAction(android.content.Intent.ACTION_SCREEN_ON);
    f.addAction(Intent.ACTION_USER_PRESENT);
    f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
    context.registerReceiver(
        new android.content.BroadcastReceiver() {
          @Override
          public void onReceive(Context c, android.content.Intent i) {
            worker.post(
                () -> {
                if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) Config.reload();
                  updateBatterySaverMode(isPowerSaveMode());
                  interactive = isInteractive();
                  if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) userPresentPending = true;
                  if (!interactive) {
                    AnimationPolicy.clearShellRecents();
                    UNLOCK.reset();
                    clearIme();
                  }
                  VideoIdlePolicy.screen(interactive);
                  recompute(RecomputeSource.POWER);
                });
          }
        },
        f,
        null,
        worker,
        Context.RECEIVER_NOT_EXPORTED);
    updateBatterySaverMode(isPowerSaveMode());
    powerRegistered = true;
    recompute(RecomputeSource.INIT);
  }

  static void updateBatterySaverMode(boolean enabled) {
    if (BatteryDisplayPolicy.updateBatterySaver(enabled)) AnimationPolicy.refresh();
  }

  private static boolean powerRegistered;

  private static void registerDisplayListener(Context owner) {
    try {
      DisplayManager manager =
          (DisplayManager) owner.getSystemService(Context.DISPLAY_SERVICE);
      if (manager == null) throw new IllegalStateException("display-manager-unavailable");
      manager.registerDisplayListener(
          new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {}

            @Override
            public void onDisplayRemoved(int displayId) {}

            @Override
            public void onDisplayChanged(int displayId) {
              if (displayId == Display.DEFAULT_DISPLAY) scheduleStateRecompute(StateInvalidation.DISPLAY);
            }
          },
          worker);
    } catch (Throwable error) {
      fault = "display-listener-" + error.getClass().getSimpleName();
    }
  }

  // Display, OEM mode and fallback shade notifications are invalidations, not
  // state snapshots. Share one immediate worker callback for a queued burst.
  // Clear before reading state so changes during recompute enqueue another pass.
  // Keep lifecycle events, camera changes, configuration reapply and deadlines separate.
  private static final Runnable stateRecompute = () -> {
    STATE_RECOMPUTE_POSTED.set(false);
    stateRecomputeRuns++;
    recompute(RecomputeSource.STATE);
  };

  private static void scheduleStateRecompute(StateInvalidation origin) {
    Handler h = worker;
    if (h == null) return;
    stateRecomputeRequests.incrementAndGet();
    origin.requests.incrementAndGet();
    if (!STATE_RECOMPUTE_POSTED.compareAndSet(false, true)) {
      stateRecomputeCoalesced.incrementAndGet();
      return;
    }
    if (!h.post(stateRecompute)) STATE_RECOMPUTE_POSTED.set(false);
  }

  // Reuse only snapshots without keyboard bounds. The cached object is immutable
  // and never replaces an actual changed snapshot; no service queries under WM.
  private static void enqueueCapturedScene(
      String owner, int process, boolean shown, boolean full, Rect bounds, int shade) {
    Scene snapshot = lastHiddenScene;
    if (!shown && bounds == null && snapshot != null
        && snapshot.pid == process && snapshot.full == full && snapshot.shade == shade
        && Objects.equals(snapshot.pkg, owner)) {
      sceneSnapshotReuses++;
    } else {
      snapshot = new Scene(owner, process, shown, full, bounds, shade);
      if (!shown && bounds == null) lastHiddenScene = snapshot;
    }
    enqueue(snapshot);
  }

  private static final Runnable sceneDrain = () -> {
    try {
      Scene next = PENDING.getAndSet(null);
      if (next != null) scene(next);
    } finally {
      SCENE_POSTED.set(false);
      if (PENDING.get() != null) postSceneDrain();
    }
  };

  private static void postSceneDrain() {
    Handler h = worker;
    if (h == null || !SCENE_POSTED.compareAndSet(false, true)) return;
    if (h.post(sceneDrain)) scenePosts++;
    else {
      scenePostFailures++;
      SCENE_POSTED.set(false);
    }
  }

  private static void enqueue(Scene s) {
    PENDING.set(s);
    postSceneDrain();
  }

  private static void scene(Scene s) {
    sceneDispatches++;
    // Only skip repeated assignments/IME observation when no keyboard or IME
    // deadline is active. Always execute the complete live policy evaluation:
    // focus equality alone does not establish screen/keyguard/thermal equality.
    if (sceneApplied && !s.ime && s.imeBounds == null && !rawIme && !ime
        && imeBounds == null && !imeHidePending && IME.deadline() < 0
        && s.pid == pid && s.full == sceneFull && s.shade == nativeShade
        && Objects.equals(s.pkg, pkg)) {
      sceneApplySkips++;
      recompute(RecomputeSource.FOCUS);
      return;
    }
    nativeShade = s.shade;
    if (!Objects.equals(pkg, s.pkg)) {
      maybeRefreshHomeOnFocus();
      AnimationPolicy.refresh();
    }
    rawIme = Config.refresh("ime") && s.ime;
    imeBounds = rawIme ? s.imeBounds : null;
    if (rawIme) lastImeBoundsStatus = imeBounds == null ? "unavailable" : "available";
    ime = IME.observe(rawIme, SystemClock.elapsedRealtime());
    pkg = s.pkg;
    pid = s.pid;
    Config.scene(pkg, s.full);
    // recompute() reads the live interactive state; no extra power query here.
    sceneFull = s.full;
    sceneApplied = true;
    recompute(RecomputeSource.FOCUS);
  }

  private static void clearIme() {
    IME.clear();
    ime = false;
    rawIme = false;
    imeBounds = null;
    syncImeSettlement(SystemClock.elapsedRealtime());
  }

  // Worker-owned, shared across focus, scroll, configuration and power callbacks.
  // Keep the existing debounce while a deadline is valid; cancel only obsolete work.
  private static void syncImeSettlement(long now) {
    long deadline = IME.deadline();
    if (deadline < 0) {
      if (imeHidePending) {
        worker.removeCallbacks(IME_SETTLEMENT);
        imeHidePending = false;
        imeTimerCancels++;
      }
    } else if (!imeHidePending) {
      imeHidePending = worker.postDelayed(IME_SETTLEMENT, Math.max(1, deadline - now));
      if (imeHidePending) imeTimerPosts++;
    }
  }

  private static void settleIme() {
    imeHidePending = false;
    imeTimerRuns++;
    ime = Config.refresh("ime") && IME.value(SystemClock.elapsedRealtime());
    recompute(RecomputeSource.IME_SETTLE);
  }

  private static boolean rewritePaired90Votes(SparseArray<Object> copy, int target) {
    if (appRenderPriority < 0 || appBasePriority < 0 || appRenderPriority == appBasePriority
        || appRenderPriority >= baselinePriority || appBasePriority >= baselinePriority) return false;
    Object render = copy.get(appRenderPriority), base = copy.get(appBasePriority);
    if (render == null || base == null
        || !render.getClass().getSimpleName().equals("RenderVote")
        || !base.getClass().getSimpleName().equals("BaseModeRefreshRateVote")) return false;
    Object range = field(render, "mRefreshRateVote");
    if (range == null) range = render;
    Object min = field(range, "mMinRefreshRate"), max = field(range, "mMaxRefreshRate");
    Object rate = field(base, "mAppRequestBaseModeRefreshRate");
    if (!(min instanceof Number) || !(max instanceof Number) || !(rate instanceof Number)
        || ((Number) min).floatValue() != 0f
        || !near90(((Number) max).floatValue()) || !near90(((Number) rate).floatValue())) return false;
    try {
      Constructor<?> ctor = base.getClass().getDeclaredConstructor(float.class);
      ctor.setAccessible(true);
      // Construct both before making either change; unknown native shape fails closed.
      Object newBase = ctor.newInstance((float) target);
      Object newRender = renderVote.invoke(null, 0f, (float) target);
      if (newBase == null || newRender == null) return false;
      copy.put(appBasePriority, newBase);
      copy.put(appRenderPriority, newRender);
      return true;
    } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
    return false;
  }

  private static boolean near90(float rate) {
    return Math.abs(rate - 90f) < 0.1f;
  }

  private static void addCeiling(SparseArray<Object> copy, int slot, float physical, float render)
      throws Exception {
    List<Object> all = new ArrayList<>();
    Object old = copy.get(slot);
    if (old != null) all.add(old);
    all.add(physicalVote.invoke(null, 0f, physical + 0.01f));
    all.add(renderVote.invoke(null, 0f, render + 0.01f));
    copy.put(slot, combined.newInstance(all));
  }

  static void clampResolvedRanges(Object specs, float ceiling) throws Exception {
    clampRangePair(field(specs, "primary"), ceiling);
    Object appRequest = field(specs, "appRequest");
    if (appRequest != null) clampRangePair(appRequest, ceiling);
  }

  private static void clampRangePair(Object ranges, float ceiling) throws Exception {
    if (ranges == null) throw new IllegalStateException("refresh-ranges-unavailable");
    boolean physical = clampRangeMax(field(ranges, "physical"), ceiling);
    boolean render = clampRangeMax(field(ranges, "render"), ceiling);
    if (!physical || !render) throw new IllegalStateException("refresh-ranges-unavailable");
  }

  private static boolean clampRangeMax(Object range, float ceiling) throws Exception {
    if (range == null) return false;
    Field max = null;
    for (Class<?> c = range.getClass(); c != null && max == null; c = c.getSuperclass()) {
      try {
        max = c.getDeclaredField("max");
      } catch (NoSuchFieldException ignored) {
      }
    }
    if (max == null) return false;
    max.setAccessible(true);
    Object value = max.get(range);
    if (!(value instanceof Number)) throw new IllegalStateException("refresh-range-max-type");
    float current = ((Number) value).floatValue();
    if (current > ceiling) {
      if (max.getType() == float.class) max.setFloat(range, ceiling);
      else if (max.getType() == Float.class) max.set(range, Float.valueOf(ceiling));
      else if (max.getType() == double.class) max.setDouble(range, ceiling);
      else if (max.getType() == Double.class) max.set(range, Double.valueOf(ceiling));
      else throw new IllegalStateException("refresh-range-max-type");
    }
    return true;
  }

  // Retain the direct entry point used by the host regression harness.
  private static void recompute() {
    recompute(RecomputeSource.DIRECT);
  }

  private static void recompute(RecomputeSource source) {
    recomputeRuns++;
    source.runs++;
    interactive = isInteractive();
    refreshPanelState();
    if (!interactive || !Config.refresh("ime")) clearIme();
    VideoIdlePolicy.scene(pkg, pid, sceneFull, interactive && !ime && !rawIme);
    Idle144Policy.scene(
        pkg, pid, sceneFull, interactive && !ime && !rawIme && !VideoIdlePolicy.playingVideo());
    int lockRate = Config.lockRate();
    int cameraRate = Config.cameraRate();
    int shadeRate = Config.shadeRate();
    boolean keyguardLocked = interactive && isKeyguardLocked();
    boolean unlockEnabled = ready && Config.on("refresh") && Config.unlockRate() > 0;
    UNLOCK.update(keyguardLocked, userPresentPending, interactive && panelState == WakeGate.PanelState.ON,
        unlockEnabled, unlockEnabled && !BatteryDisplayPolicy.capEnabled() && coldAndUnrestricted());
    int unlock = unlockTarget();
    long now = SystemClock.uptimeMillis();
    boolean wakeLock =
        WAKE_GATE.wantsLock(panelState, interactive, keyguardLocked, now, userPresentPending);
    userPresentPending = false;
    long wakeRemaining = WAKE_GATE.remaining(now);
    scheduleWakeDeadline(now, wakeRemaining);
    boolean lockActive = lockRate > 0 && (keyguardLocked || wakeLock);
    boolean cameraActive =
        DisplayRatePolicy.cameraActive(
            cameraRate, cameraInUse(pkg), sceneFull, interactive, keyguardLocked);
    boolean shadeActive =
        shadeRate > 0 && interactive && !keyguardLocked && shadeDetected();
    if (shadeActive != shadeWasActive) {
      if (shadeActive) shadeStarts++;
      else shadeEnds++;
      shadeWasActive = shadeActive;
    }
    if (shadeActive) lastShadeTarget = shadeRate;
    shadeCeilingActive = shadeActive;
    int launcherRate = Config.launcherRate();
    boolean launcherScene = interactive && !keyguardLocked && launcherPackages.contains(pkg);
    boolean launcherActive = launcherRate > 0 && launcherScene;
    recentsProtectedSurface = keyguardLocked || wakeLock || lockActive || cameraActive || shadeActive;
    specialRateActive = lockActive || cameraActive || shadeActive || launcherActive;
    int requestedRate =
        DisplayRatePolicy.apply(
            Config.effectiveRate(),
            lockRate,
            cameraRate,
            shadeRate,
            launcherRate,
            lockActive,
            cameraActive,
            shadeActive,
            launcherActive);
    activeSpecialRate = specialRateActive ? requestedRate : 0;
    animationOverrideActive = false;
    if (launcherScene && !shadeActive && !lockActive && !cameraActive
        && Config.animationEnabled() && !activeRequest()) {
      int animationRate = AnimationPolicy.targetRate();
      if (animationRate > requestedRate) {
        requestedRate = animationRate;
        animationOverrideActive = true;
      }
    }
    int next = 0;
    boolean imeScrollOverride = ime && IME.scrolling(SystemClock.elapsedRealtime());
    syncImeSettlement(SystemClock.elapsedRealtime());
    if (ready && Config.snapshotReady() && Config.on("refresh")) {
      if (interactive) {
        next =
            Math.min(
                requestedRate,
                ime && !imeScrollOverride || VideoIdlePolicy.watching()
                    ? 60
                    : Idle144Policy.active() ? 120 : requestedRate);
      } else if (lockActive
          && wakeLock
          && panelState != WakeGate.PanelState.DOZE
          && panelState != WakeGate.PanelState.OTHER) {
        next = requestedRate;
      }
    }
    if (unlock > 0 && interactive && panelState == WakeGate.PanelState.ON) next = unlock;
    next = BatteryDisplayPolicy.limit(next);
    if (!Config.on("refresh")) reason = "display adjustments disabled";
    else if (!ready) reason = "display policy unavailable";
    else if (!interactive && next == 0) reason = "screen off";
    else if (BatteryDisplayPolicy.capEnabled() && next == 60) reason = "Battery Saver";
    else if (unlock > 0) reason = "unlock animation";
    else if (ime && !imeScrollOverride) reason = "keyboard";
    else if (VideoIdlePolicy.watching()) reason = "video idle";
    else if (Idle144Policy.active()) reason = "144 Hz idle";
    else if (specialRateActive) {
      StringBuilder active = new StringBuilder("surface:");
      if (lockActive) active.append(" lock=").append(lockRate);
      if (cameraActive) active.append(" camera=").append(cameraRate);
      if (shadeActive) active.append(" shade=").append(shadeRate);
      if (launcherActive) active.append(" launcher=").append(launcherRate);
      reason = active.toString();
    } else if (animationOverrideActive) reason = "launcher animation";
    else reason = "app/default";
    PolicyState policy = nextAppPolicy;
    policy.pkg = pkg;
    policy.effectiveRate = Config.effectiveRate();
    policy.fixed = Config.fixed();
    policy.explicitProfile = Config.explicitProfile();
    policy.batterySaver = BatteryDisplayPolicy.capEnabled();
    policy.lockRate = lockRate;
    policy.cameraRate = cameraRate;
    policy.shadeRate = shadeRate;
    policy.launcherRate = launcherRate;
    policy.lockActive = lockActive;
    policy.cameraActive = cameraActive;
    policy.shadeActive = shadeActive;
    policy.launcherActive = launcherActive;
    policy.animationOverride = animationOverrideActive;
    policy.panel = panelState;
    policy.unlock = unlock;
    boolean held = holdFixedRate();
    if (held != nativeFixedHeld) {
      nativeFixedHeld = held;
      NativeIdlePolicy.refresh();
      NativeReservePolicy.refresh();
    }
    AppProfiles.Rule appProfile = Config.profile(pkg);
    boolean highEligible = ready && Config.snapshotReady() && Config.on("refresh")
        && interactive && panelState == WakeGate.PanelState.ON && !keyguardLocked
        && sceneFull && Config.foregroundOwner(pkg) && !launcherScene
        && Hook.ordinaryHighRatePackage(pkg)
        && (appProfile == null || appProfile.explicit())
        && !specialRateActive && !activeRequest() && !animationOverrideActive
        && unlock == 0 && (next > 120 || (next > 60 && Config.explicitProfile()) || cos17App90Target(pkg, next))
        && coldAndUnrestricted();
    if (!highEligible || !pkg.equals(highAppOwner)) highPickerOwner = "";
    highAppOwner = highEligible ? pkg : "";
    highAppEligible = highEligible;
    highSurfaceEligible = ready && Config.snapshotReady() && Config.on("refresh")
        && interactive && panelState == WakeGate.PanelState.ON && unlock == 0
        && next > 120 && (lockActive || shadeActive || launcherActive || animationOverrideActive)
        && !cameraActive && !activeRequest() && !VideoIdlePolicy.playingVideo()
        && !BatteryDisplayPolicy.capEnabled() && coldAndUnrestricted();
    policy.highApp = highEligible;
    policy.highSurface = highSurfaceEligible;
    boolean launcher90Vote = cos17HomeLookup() && launcherActive
        && (launcherRate == 120 || (launcherRate == 165 && Hook.mappedRate(165)))
        && next == launcherRate && interactive && panelState == WakeGate.PanelState.ON && sceneFull
        && !recentsProtectedSurface && !pkg.isEmpty() && pkg.equals(defaultHomePackage)
        && !"com.android.launcher".equals(pkg) && Config.foregroundOwner(pkg)
        && appProfile == null && !activeRequest() && !rawIme && !VideoIdlePolicy.playingVideo()
        && !BatteryDisplayPolicy.capEnabled() && coldAndUnrestricted();
    launcher90VoteOwner = launcher90Vote ? pkg : "";
    policy.launcher90Vote = launcher90Vote;
    boolean vendorRateActive =
        unlock == 0 && appProfile != null
            && appProfile.fixed()
            && Config.foregroundOwner(pkg)
            && interactive
            && !activeRequest()
            && !specialRateActive
            && !animationOverrideActive
            && next == Config.effectiveRate();
    int vendorRateId = vendorRateActive ? Hook.rateId(Config.effectiveRate()) : 0;
    VendorAppRatePolicy.update(vendorRateActive ? pkg : "", vendorRateId);
    scheduleVendorRateRetry();
    if (next == cap && policy.sameAs(appliedAppPolicy)) {
      recomputeUnchanged++;
      source.unchanged++;
      publishRateStatusIfChanged();
      return;
    }
    // Swap only on a real policy change or a forced reapplication (cap = -1).
    nextAppPolicy = appliedAppPolicy;
    appliedAppPolicy = policy;
    cap = next;
    policyChanges++;
    publishRateStatusIfChanged();
    Hook.refreshVideoPolicy();
    Object d = director, lock = field(d, "mLock");
    if (lock == null) return;
    try {
      synchronized (lock) {
        notifySpecs.invoke(d);
      }
    } catch (Throwable t) {
      fault = "notify-" + t.getClass().getSimpleName();
    }
  }

  private static void scheduleVendorRateRetry() {
    Handler h = worker;
    if (h == null) return;
    long delay = VendorAppRatePolicy.retryDelayMs();
    long deadline = delay == 0 ? 0 : SystemClock.elapsedRealtime() + delay;
    if (deadline == vendorRetryScheduledAt) return;
    if (vendorRetryScheduledAt != 0) h.removeCallbacks(vendorRateRetry);
    vendorRetryScheduledAt = deadline;
    if (delay > 0 && !h.postDelayed(vendorRateRetry, delay)) {
      vendorRetryScheduledAt = 0;
      fault = "vendor-retry-schedule-failed";
    }
  }

  private static void scheduleRateReport() {
    Handler h = worker;
    if (h == null || !RATE_REPORT_POSTED.compareAndSet(false, true)) return;
    if (!h.post(
        () -> {
          RATE_REPORT_POSTED.set(false);
          publishRateStatusIfChanged();
        })) {
      RATE_REPORT_POSTED.set(false);
      fault = "diagnostics-schedule-failed";
    }
  }

  private static final Runnable transitionNotify = () -> {
    Object d = director, lock = field(d, "mLock");
    if (lock != null) try {
      synchronized (lock) { notifySpecs.invoke(d); }
    } catch (Throwable t) { fault = "transition-notify-" + t.getClass().getSimpleName(); }
    scheduleRateReport();
  };
  static void transitionCapChanged() {
    Handler h = worker;
    if (h == null) return;
    h.removeCallbacks(transitionNotify);
    h.post(transitionNotify);
    h.postDelayed(transitionNotify, 850L);
  }

  static void animationVoteChanged() {
    scheduleRateReport();
  }

  static void pickerCandidateChanged() {
    scheduleRateReport();
  }

  private static StringBuilder buildRateStatusKey() {
    StringBuilder key = RATE_STATUS_KEY;
    key.setLength(0);
    key.append(shadeDetected()).append(':')
        .append(shadeSource()).append(':')
        .append(shadeStarts).append(':')
        .append(shadeEnds).append(':')
        .append(lastShadeTarget).append(':')
        .append(Config.shadeRate()).append(':')
        .append(AnimationPolicy.recentsStatus()).append(':')
        .append(OpFrameRequest.status()).append(':')
        .append(UNLOCK.status()).append(':')
        .append(Config.unlockRate()).append(':')
        .append(Config.rate()).append(':')
        .append(Config.effectiveRate()).append(':');
    if (cap > 0) key.append(cap);
    else key.append("none");
    return key.append(':')
        .append(VendorAppRatePolicy.diagnosticStatus()).append(':')
        .append(reason).append(':')
        .append(resolvedPhysicalMax).append(':')
        .append(resolvedRenderMax).append(':')
        .append(Config.animationRate()).append(':')
        .append(AnimationPolicy.trackedVoteStatus()).append(':')
        .append(AnimationPolicy.appTransitionCap()).append(':')
        .append(Hook.adaptivePickerStatus()).append(':')
        .append(lastImeBoundsStatus).append(':')
        .append(Config.loadFault()).append(':')
        .append(baseModeStatus);
  }

  // String form retained for the regression harness; production comparisons
  // use the reusable builder and materialize an immutable key only to publish.
  private static String rateStatusKey() {
    return buildRateStatusKey().toString();
  }

  private static void publishRateStatusIfChanged() {
    Context c = context;
    if (c == null) return;
    rateStatusChecks++;
    StringBuilder key = buildRateStatusKey();
    if (!failedRateStatus.contentEquals(key)) failedRateStatus = "";
    if (pendingRateStatus.contentEquals(key)
        || (pendingRateStatus.isEmpty() && lastPublishedRateStatus.contentEquals(key))
        || (pendingRateStatus.isEmpty()
            && failedRateStatus.contentEquals(key)
            && SystemClock.elapsedRealtime() < nextRateStatusAttempt)) {
      rateStatusSkips++;
      return;
    }
    String status = key.toString();
    rateStatusPublishes++;
    pendingRateStatus = status;
    DiagnosticsReporter.publish(
        c,
        "system_server",
        diagnosticSnapshot(),
        success -> {
          Handler h = worker;
          if (h == null
              || !h.post(
                  () -> finishRateStatusPublication(status, success))) {
            android.util.Log.i("LTPO-X-COS", "diagnostics completion scheduling failed");
          }
        });
  }

  private static void finishRateStatusPublication(String status, boolean success) {
    if (success) {
      lastPublishedRateStatus = status;
      if (status.equals(failedRateStatus)) failedRateStatus = "";
    } else if (status.equals(pendingRateStatus)) {
      failedRateStatus = status;
      nextRateStatusAttempt = SystemClock.elapsedRealtime() + RATE_STATUS_RETRY_COOLDOWN_MS;
    }
    if (status.equals(pendingRateStatus)) pendingRateStatus = "";
  }

  private static void refreshPanelState() {
    try {
      DisplayManager manager =
          context == null
              ? null
              : (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
      Display display = manager == null ? null : manager.getDisplay(Display.DEFAULT_DISPLAY);
      if (display == null) {
        panelState = WakeGate.PanelState.OTHER;
        return;
      }
      switch (display.getState()) {
        case Display.STATE_OFF:
          panelState = WakeGate.PanelState.OFF;
          break;
        case Display.STATE_DOZE:
        case Display.STATE_DOZE_SUSPEND:
          panelState = WakeGate.PanelState.DOZE;
          break;
        case Display.STATE_ON:
          panelState = WakeGate.PanelState.ON;
          break;
        default:
          panelState = WakeGate.PanelState.OTHER;
      }
    } catch (Throwable error) {
      panelState = WakeGate.PanelState.OTHER;
      fault = "display-state-" + error.getClass().getSimpleName();
    }
  }

  private static boolean isInteractive() {
    PowerManager pm =
        context == null ? null : (PowerManager) context.getSystemService(Context.POWER_SERVICE);
    return pm != null && pm.isInteractive();
  }

  private static boolean isPowerSaveMode() {
    PowerManager pm =
        context == null ? null : (PowerManager) context.getSystemService(Context.POWER_SERVICE);
    return pm != null && pm.isPowerSaveMode();
  }

  private static boolean isKeyguardLocked() {
    try {
      KeyguardManager manager =
          context == null
              ? null
              : (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
      boolean locked = manager != null && manager.isKeyguardLocked();
      keyguardStatus = manager == null ? "unavailable" : locked ? "locked" : "unlocked";
      return locked;
    } catch (Throwable error) {
      keyguardStatus = "error:" + error.getClass().getSimpleName();
      return false;
    }
  }

  private static void watchCameraActivity(Context owner) {
    try {
      AppOpsManager appOps =
          (AppOpsManager) owner.getSystemService(Context.APP_OPS_SERVICE);
      if (appOps == null) throw new IllegalStateException("AppOps service is unavailable");
      cameraOpListener = AdaptivePolicy::onCameraOpActiveChanged;
      appOps.startWatchingActive(
          new String[] {AppOpsManager.OPSTR_CAMERA}, owner.getMainExecutor(), cameraOpListener);
      cameraWatchStatus = "watching";
    } catch (Throwable error) {
      cameraWatchStatus = "error:" + error.getClass().getSimpleName();
    }
  }

  static void onCameraOpActiveChanged(String op, int uid, String packageName, boolean active) {
    if (!AppOpsManager.OPSTR_CAMERA.equals(op)
        || packageName == null
        || packageName.isEmpty()) return;
    String owner = uid + ":" + packageName;
    if (active) activeCameraOwners.add(owner);
    else activeCameraOwners.remove(owner);
    Handler h = worker;
    if (h != null) h.post(() -> recompute(RecomputeSource.CAMERA));
  }

  static boolean cameraInUse(String packageName) {
    if (packageName == null || packageName.isEmpty()) return false;
    // Match the same UID/package delimiter without allocating a suffix
    // string for every policy pass (including when there are no owners).
    for (String owner : activeCameraOwners) {
      int delimiter = owner.length() - packageName.length() - 1;
      if (delimiter >= 0 && owner.charAt(delimiter) == ':' && owner.endsWith(packageName))
        return true;
    }
    return false;
  }

  static boolean hasSpecialRateFor(String packageName) {
    return specialRateActive
        && activeSpecialRate > 0
        && packageName != null
        && packageName.equals(pkg);
  }

  static int rateForPackage(String packageName) {
    return hasSpecialRateFor(packageName)
        ? BatteryDisplayPolicy.limit(activeSpecialRate)
        : Config.profileRate(packageName);
  }

  static int configuredSceneRate() {
    return hasSpecialRateFor(pkg)
        ? BatteryDisplayPolicy.limit(activeSpecialRate)
        : Config.effectiveRate();
  }

  private static void loadLauncherPackages(Context owner) {
    Set<String> found = new HashSet<>();
    try {
      Intent home = new Intent(Intent.ACTION_MAIN);
      home.addCategory(Intent.CATEGORY_HOME);
      List<ResolveInfo> handlers =
          owner.getPackageManager().queryIntentActivities(home, 0);
      if (handlers != null)
        for (ResolveInfo info : handlers)
          if (info.activityInfo != null
              && info.activityInfo.packageName != null
              && !info.activityInfo.packageName.isEmpty()
              && !"com.android.settings".equals(info.activityInfo.packageName)
              && !isFallbackHomeActivity(info.activityInfo.name))
            found.add(info.activityInfo.packageName);
      launcherLookupStatus = "packages:" + found;
    } catch (Throwable error) {
      launcherLookupStatus = "error:" + error.getClass().getSimpleName();
    }
    launcherPackages = Collections.unmodifiableSet(found);
  }

  private static boolean isFallbackHomeActivity(String name) {
    return name != null && (name.equals("FallbackHome")
        || name.endsWith(".FallbackHome") || name.endsWith("$FallbackHome"));
  }

  static boolean isLauncherPackage(String packageName) {
    return packageName != null && launcherPackages.contains(packageName);
  }

  private static String launcherPackageForSource(String source) {
    if (isLauncherPackage(source)) return source;
    String launcher = "com.android.launcher";
    if (source == null
        || !isLauncherPackage(launcher)
        || !source.startsWith(launcher)
        || source.length() == launcher.length()) return null;
    for (int i = launcher.length(); i < source.length(); i++) {
      char digit = source.charAt(i);
      if (digit < '0' || digit > '9') return null;
    }
    return launcher;
  }

  static boolean isLauncherSource(String source) {
    return launcherPackageForSource(source) != null;
  }

  static boolean isForegroundLauncherSource(String source) {
    String launcher = launcherPackageForSource(source);
    return interactive && launcher != null && launcher.equals(pkg);
  }

  static int unlockTarget() {
    return ready && interactive && panelState == WakeGate.PanelState.ON && UNLOCK.active()
        && Config.on("refresh") && !BatteryDisplayPolicy.capEnabled() && coldAndUnrestricted()
        ? Math.min(Config.unlockRate(), RateProfile.HIGH) : 0;
  }

  static int animationSurfaceRate() {
    return specialRateActive ? activeSpecialRate : 0;
  }

  static boolean holdFixedRate() {
    return unlockTarget() == 0 && ready
        && interactive
        && Config.on("refresh")
        && Config.fixed()
        && !activeRequest()
        && !specialRateActive
        && !animationOverrideActive;
  }

  static boolean activeRequest() {
    return interactive && (ime || VideoIdlePolicy.watching() || Idle144Policy.active());
  }

  static boolean outsideKeyboard(float x, float y) {
    Rect bounds = imeBounds;
    return ime
        && bounds != null
        && (x < bounds.left || x >= bounds.right || y < bounds.top || y >= bounds.bottom);
  }

  static boolean coldAndUnrestricted() {
    try {
      PowerManager p = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
      return p != null
          && !p.isPowerSaveMode()
          && p.getCurrentThermalStatus() == PowerManager.THERMAL_STATUS_NONE;
    } catch (Throwable ignored) {
      return false;
    }
  }

  static String status() {
    return "LTPO-X (COS): unlockHint=" + UNLOCK.status() + " voteHook="
        + voteHook
        + " sceneHook="
        + sceneHook
        + " ready="
        + ready
        + " focusHook="
        + focusHook
        + " sceneReads="
        + sceneReads
        + " scenePackage="
        + pkg
        + " sceneFull="
        + sceneFull
        + " config="
        + Config.debugStatus()
        + " cap="
        + cap
        + " ime="
        + ime
        + " rawIme="
        + rawIme
        + " imeShowDelayMs=300"
        + " imeSource="
        + imeSource
        + " policyChanges="
        + policyChanges
        + " voteReads="
        + voteReads
        + " profile="
        + Config.effectiveRate()
        + " highAppEligible=" + highAppEligible + " highPeakOverrides=" + highPeakOverrides
        + " highRenderOverrides=" + highRenderOverrides
        + " highBaseOverrides=" + highBaseOverrides + " baseModeId=" + baseModeStatus
        + " baselinePriority="
        + baselinePriority
        + " specsDeoptimized="
        + specsDeoptimized
        + " resolvedPhysicalMax="
        + resolvedPhysicalMax
        + " resolvedRenderMax="
        + resolvedRenderMax
        + " rateMap="
        + Hook.rateMapStatus()
        + " oemHooks="
        + Hook.bindingStatus()
        + " animation="
        + AnimationPolicy.status()
        + " idle144="
        + Idle144Policy.status()
        + " video="
        + VideoIdlePolicy.status()
        + ","
        + Hook.videoCandidateStatus()
        + " specialRateActive="
        + specialRateActive
        + ",animationOverrideActive="
        + animationOverrideActive
        + ",surfaceRates="
        + Config.lockRate()
        + "/"
        + Config.cameraRate()
        + "/"
        + Config.shadeRate()
        + "/"
        + Config.launcherRate()
        + ",panel="
        + panelState
        + ",cameraActivity="
        + cameraWatchStatus
        + ",activeCameraOwners="
        + activeCameraOwners
        + ",launcherLookup="
        + launcherLookupStatus
        + ",launcher90Vote:" + (!launcher90VoteOwner.isEmpty())
        + ",launcher90Rewrites:" + launcher90VoteRewrites
        + ",app90Rewrites:" + app90VoteRewrites
        + ",keyguard="
        + keyguardStatus
        + " refreshCap="
        + BatteryDisplayPolicy.status()
        + " nativeAppRate="
        + VendorAppRatePolicy.status()
        + " reserve="
        + NativeReservePolicy.status()
        + " lowIdle="
        + Hook.lowBrightnessStatus()
        + " reason="
        + reason
        + " fault="
        + fault;
  }

  private static String loadedBuildInfo() {
    try {
      return (String) Class.forName("com.ltpoxcos.GeneratedBuildInfo", false, AdaptivePolicy.class.getClassLoader()).getField("VALUE").get(null);
    } catch (ReflectiveOperationException e) {
      return "buildMetadata=unavailable";
    }
  }

  private static String diagnosticSnapshot() {
    return loadedBuildInfo() + ",processId=" + android.os.Process.myPid()
        + ",wakeTimer={posts=" + wakeTimerPosts + ";reuses=" + wakeTimerReuses
        + ";cancels=" + wakeTimerCancels + "},imeTimer={posts=" + imeTimerPosts
        + ";cancels=" + imeTimerCancels + ";runs=" + imeTimerRuns + "},stateRecompute={requests=" + stateRecomputeRequests.get()
        + ";coalesced=" + stateRecomputeCoalesced.get() + ";runs=" + stateRecomputeRuns
        + "},policyRecompute={runs=" + recomputeRuns + ";unchanged=" + recomputeUnchanged
        + ";changed=" + policyChanges
        + "},recomputeSources={" + recomputeSourceCounts(false)
        + "},unchangedBySource={" + recomputeSourceCounts(true)
        + "},stateRequestsBySource={" + stateInvalidationCounts()
        + "},sceneWork={focusCallbacks=" + focusCallbacks + ";traversalCallbacks=" + traversalCallbacks
        + ";snapshotReuses=" + sceneSnapshotReuses + ";dispatches=" + sceneDispatches
        + ";duplicateApplicationsSkipped=" + sceneApplySkips + ";posts=" + scenePosts
        + ";postFailures=" + scenePostFailures
        + "},rateStatusWork={checks=" + rateStatusChecks + ";skips=" + rateStatusSkips
        + ";publishes=" + rateStatusPublishes
        + "},dynamicFrame={" + OpFrameRequest.status() + "},ready="
        + ready
        + ",voteHook="
        + voteHook
        + ",sceneHook="
        + sceneHook
        + ",focusHook="
        + focusHook
        + ",rateMap="
        + Hook.rateMapStatus()
        + ",oemHooks="
        + Hook.bindingStatus()
        + ",animation={"
        + AnimationPolicy.status()
        + "},rateStatus{requestedDefaultMax="
        + Config.rate()
        + ";effectiveAppRate="
        + Config.effectiveRate()
        + ";systemPolicyCap="
        + (cap > 0 ? cap : "none")
        + ";vendorAppRequest="
        + VendorAppRatePolicy.diagnosticStatus()
        + ";shadeDetected=" + shadeDetected()
        + ";shadeSource=" + shadeSource()
        + ";shadeStarts=" + shadeStarts
        + ";shadeEnds=" + shadeEnds
        + ";lastShadeTarget=" + lastShadeTarget
        + ";shadeRate=" + Config.shadeRate()
        + ";capReason="
        + reason
        + ";resolvedPhysicalMax="
        + rateDiagnosticValue(resolvedPhysicalMax)
        + ";resolvedRenderMax="
        + rateDiagnosticValue(resolvedRenderMax)
        + ";animationRate="
        + Config.animationRate()
        + ";unlockRate=" + Config.unlockRate()
        + ";unlockTarget=" + unlockTarget()
        + ";animationVotes="
        + AnimationPolicy.trackedVoteStatus()
        + ";appTransitionCap=" + AnimationPolicy.appTransitionCap()
        + ";highSurfaceEligible=" + highSurfaceEligible
        + ";highAppEligible=" + highAppEligible
        + ";highPeakOverrides=" + highPeakOverrides
        + ";highRenderOverrides=" + highRenderOverrides
        + ";highBaseOverrides=" + highBaseOverrides
        + ";baseModeId=" + baseModeStatus
        + ";adaptivePicker="
        + Hook.adaptivePickerStatus()
        + ";imeBounds="
        + lastImeBoundsStatus
        + ";configStatus="
        + Config.loadStatus()
        + ";panelRate=unverified}";
  }

  private static String rateDiagnosticValue(float value) {
    return value < 0 || !Float.isFinite(value) ? "unknown" : Float.toString(value);
  }

  private static int integer(Class<?> c, String name) throws Exception {
    Field f = c.getDeclaredField(name);
    f.setAccessible(true);
    return f.getInt(null);
  }

  private static Object field(Object o, String name) {
    if (o == null) return null;
    for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass())
      try {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
      } catch (NoSuchFieldException ignored) {
      } catch (Throwable ignored) {
        return null;
      }
    return null;
  }
}
