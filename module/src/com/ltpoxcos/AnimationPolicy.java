package com.ltpoxcos;

import com.ltpoxcos.xp.*;
import java.lang.reflect.*;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ordinary animations40/90 and observed native launcher85 use165. FOD120 is untouched. Native40
 * remains below thermal80. Native90 is promoted only after an explicit thermal80 clear/unrestricted
 * vote has actually been observed.
 */
final class AnimationPolicy {
  private static final ThreadLocal<ArrayDeque<Integer>> SCOPE = new ThreadLocal<>();
  private static final ThreadLocal<Boolean> INTERNAL = new ThreadLocal<>();
  private static volatile boolean requestHook, thermalHook, thermalKnown;
  private static volatile float thermalMax = Float.NaN;
  private static volatile long promoted40, promoted85, promoted90, guarded90, restored;
  private static volatile Object promotedCore, thermalCore;
  private static volatile boolean restoreRequested;
  private static volatile int trackedLauncherVote, trackedTransitionVote;
  private static volatile long appTransitionUntil, appTransitionStarts;
  private static volatile int lastAppTransitionTarget;
  private static volatile int appTransitionRate, appTransitionPriority;
  private static volatile Object recentsOwner;
  private static volatile long recentsUntil, recentsStarts, recentsEnds;
  private static volatile String recentsBinding = "not-attempted";
  static String recentsStatus() {
    return "binding:" + recentsBinding + ",starts:" + recentsStarts + ",ends:" + recentsEnds
        + ",active:" + (android.os.SystemClock.uptimeMillis() < recentsUntil);
  }
  private static boolean recentsAllowed() {
    return Config.snapshotReady() && Config.animationEnabled()
        && AdaptivePolicy.transitionCapAllowed() && AdaptivePolicy.unlockTarget() == 0
        && thermalHook && thermalKnown && thermalMax >= Config.effectiveRate()
        && !BatteryDisplayPolicy.capEnabled();
  }
  private static void installRecents(ClassLoader cl) {
    XC_MethodHook.Unhook endHook = null;
    try {
      Class<?> c = Class.forName("com.android.server.wm.RecentsAnimationController", false, cl);
      Method start = null, end = c.getDeclaredMethod("cleanupAnimation", int.class);
      for (Method m : c.getDeclaredMethods()) {
        if (!m.getName().equals("initialize") || m.getReturnType() != void.class
            || m.getParameterCount() == 0 || m.getParameterTypes()[0] != int.class) continue;
        if (start != null) throw new IllegalStateException("ambiguous-initialize");
        start = m;
      }
      if (start == null || end.getReturnType() != void.class)
        throw new NoSuchMethodException("recents-lifecycle");
      endHook = XposedBridge.hookMethod(end, new XC_MethodHook() {
        @Override protected void beforeHookedMethod(MethodHookParam p) {
          if (recentsOwner != p.thisObject) return;
          recentsOwner = null;
          recentsUntil = 0;
          recentsEnds++;
          AdaptivePolicy.transitionCapChanged();
        }
      });
      if (endHook == null) throw new IllegalStateException("cleanup-hook");
      XC_MethodHook.Unhook startHook = XposedBridge.hookMethod(start, new XC_MethodHook() {
        @Override protected void afterHookedMethod(MethodHookParam p) {
          if (p.getThrowable() != null) return;
          Object display = field(p.thisObject, "mDisplayId");
          if (!(display instanceof Integer)) {
            try { display = XposedHelpers.callMethod(field(p.thisObject, "mDisplayContent"), "getDisplayId"); }
            catch (Throwable ignored) { return; }
          }
          if (!Integer.valueOf(0).equals(display)) return;
          recentsStarts++;
          if (recentsAllowed() && AdaptivePolicy.coldAndUnrestricted()
              && targetRate() < Config.effectiveRate()) {
            recentsOwner = p.thisObject;
            recentsUntil = android.os.SystemClock.uptimeMillis() + 850L;
          }
          AdaptivePolicy.transitionCapChanged();
        }
      });
      if (startHook == null) throw new IllegalStateException("initialize-hook");
      recentsBinding = "bound";
    } catch (Throwable t) {
      if (endHook != null) endHook.unhook();
      recentsBinding = "unavailable:" + t.getClass().getSimpleName();
    }
    Hook.recordBinding("animation.recents-lifecycle", recentsBinding);
  }
  static int appTransitionCap() {
    if (android.os.SystemClock.uptimeMillis() < recentsUntil && recentsAllowed())
      return Math.min(Config.effectiveRate(), targetRate());
    return android.os.SystemClock.uptimeMillis() < appTransitionUntil
        && Config.snapshotReady() && Config.animationEnabled()
        && AdaptivePolicy.transitionCapAllowed() && AdaptivePolicy.unlockTarget() == 0
        ? BatteryDisplayPolicy.limit(appTransitionRate) : 0;
  }
  static int nativeSwitchTarget() {
    if (!Config.snapshotReady() || !Config.animationEnabled()
        || !AdaptivePolicy.transitionCapAllowed() || AdaptivePolicy.unlockTarget() != 0
        || !thermalHook || !thermalKnown || !AdaptivePolicy.coldAndUnrestricted()) return 0;
    int target = targetRate();
    return target < 120 && thermalMax >= Math.max(Config.effectiveRate(), target) ? target : 0;
  }
  private static void clearAppTransition(int priority) {
    if (appTransitionUntil != 0 && appTransitionPriority == priority) {
      appTransitionUntil = 0;
      AdaptivePolicy.transitionCapChanged();
    }
  }
  private static volatile String voteHookStatus = "not-installed";
  private static volatile String requestBinding = "not-attempted";
  private static volatile String boostBinding = "not-attempted";
  private static volatile String launcherRateIdBinding = "not-attempted";
  private static volatile String defaultMaxBinding = "not-attempted";
  private static final Map<Integer, OriginalVote> originals = new HashMap<>();

  private static final class OriginalVote {
    final Method method;
    final Object[] arguments;

    OriginalVote(Method method, Object[] arguments) {
      this.method = method;
      this.arguments = arguments;
    }
  }

  private static void push(int priority) {
    ArrayDeque<Integer> s = SCOPE.get();
    if (s == null) {
      s = new ArrayDeque<>();
      SCOPE.set(s);
    }
    s.push(priority);
  }

  private static void pop() {
    ArrayDeque<Integer> s = SCOPE.get();
    if (s != null && !s.isEmpty()) s.pop();
    if (s == null || s.isEmpty()) SCOPE.remove();
  }

  private static boolean inside() {
    ArrayDeque<Integer> s = SCOPE.get();
    return s != null && !s.isEmpty() && s.peek() != 0;
  }

  private static boolean insideLow() {
    ArrayDeque<Integer> s = SCOPE.get();
    return s != null && !s.isEmpty() && s.peek() == 40;
  }

  private static boolean scopeAllowed(int priority) {
    if (priority == 40 || priority == 85 || priority == 90) Idle144Policy.interaction();
    return Config.snapshotReady() && Config.animationEnabled() && !AdaptivePolicy.activeRequest();
  }

  private static boolean allowed(int priority) {
    if (!scopeAllowed(priority)) return false;
    if (priority == 40) return true;
    boolean yes =
        thermalHook
            && thermalKnown
            && thermalMax >= Math.max(Config.effectiveRate(), targetRate())
            && AdaptivePolicy.coldAndUnrestricted();
    if (!yes) guarded90++;
    return yes;
  }

  /**
   * Animation cap may exceed the default, but active surfaces and app profiles still constrain it.
   */
  static int targetRate() {
    int unlock = AdaptivePolicy.unlockTarget();
    if (unlock > 0) return unlock;
    int target = Config.animationRate();
    int surfaceRate = AdaptivePolicy.animationSurfaceRate();
    if (surfaceRate > 0) target = Math.min(target, surfaceRate);
    else if (Config.explicitProfile()) target = Math.min(target, Config.effectiveRate());
    return BatteryDisplayPolicy.limit(target);
  }

  private static List<Method> updateVoteMethods(Class<?> core, Class<?> vote) {
    List<Method> methods = new ArrayList<>();
    for (Class<?> type = core; type != null; type = type.getSuperclass())
      for (Method method : type.getDeclaredMethods()) {
        if (!"updateVoteLocked".equals(method.getName())) continue;
        Class<?>[] parameters = method.getParameterTypes();
        int votes = 0;
        for (Class<?> parameter : parameters) if (parameter == vote) votes++;
        if (votes != 1) continue;
        int voteIndex = voteIndex(method, vote);
        int priority = priorityIndex(method, vote);
        if (priority >= 0 && priority != voteIndex) methods.add(method);
      }
    return methods;
  }

  static Method selectUpdateVoteMethod(Class<?> core, Class<?> vote) {
    List<Method> methods = updateVoteMethods(core, vote);
    for (Method method : methods) {
      Class<?>[] parameters = method.getParameterTypes();
      if (parameters.length == 2 && parameters[0] == int.class && parameters[1] == vote)
        return method;
    }
    return methods.size() == 1 ? methods.get(0) : null;
  }

  private static int voteIndex(Method method, Class<?> vote) {
    Class<?>[] parameters = method.getParameterTypes();
    for (int i = 0; i < parameters.length; i++)
      if (parameters[i] == vote) return i;
    return -1;
  }

  static int priorityIndex(Method method, Class<?> vote) {
    Class<?>[] parameters = method.getParameterTypes();
    int voteIndex = voteIndex(method, vote);
    if (voteIndex > 0 && parameters[voteIndex - 1] == int.class) return voteIndex - 1;
    for (int i = 0; i < parameters.length; i++)
      if (parameters[i] == int.class) return i;
    return -1;
  }

  private static String voteSignature(Method method) {
    StringBuilder signature = new StringBuilder("updateVoteLocked(");
    Class<?>[] parameters = method.getParameterTypes();
    for (int i = 0; i < parameters.length; i++) {
      if (i > 0) signature.append(',');
      signature.append(parameters[i].getSimpleName());
    }
    return signature.append(')').toString();
  }

  static void install(ClassLoader cl) {
    installRecents(cl);
    try {
      Class<?> core = Class.forName("com.android.server.wm.OplusRefreshRateCore", false, cl);
      Class<?> vote = Class.forName("com.android.server.wm.OplusRefreshRateCore$Vote", false, cl);
      Method factory = vote.getDeclaredMethod("forRefreshRate", float.class, float.class);
      factory.setAccessible(true);
      List<Method> candidates = updateVoteMethods(core, vote);
      Method selected = selectUpdateVoteMethod(core, vote);
      List<Method> selectedMethods = new ArrayList<>();
      if (selected != null) selectedMethods.add(selected);
      List<String> installed = new ArrayList<>();
      for (Method updateVote : selectedMethods) {
        updateVote.setAccessible(true);
        int voteIndex = voteIndex(updateVote, vote);
        int priorityIndex = priorityIndex(updateVote, vote);
        if (voteIndex < 0 || priorityIndex < 0) continue;
        final int hookedVoteIndex = voteIndex;
        final int hookedPriorityIndex = priorityIndex;
        if (XposedBridge.hookMethod(
                updateVote,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                      if (Boolean.TRUE.equals(INTERNAL.get())) return;
                      if (restoreRequested && promotedCore == p.thisObject) {
                        boolean restoredVotes = false;
                        try {
                          INTERNAL.set(true);
                          for (OriginalVote original : originals.values())
                            original.method.invoke(p.thisObject, original.arguments);
                          restoredVotes = true;
                        } catch (Throwable error) {
                          XposedBridge.log(
                              "animation vote restore failed: "
                                  + error.getClass().getSimpleName());
                        } finally {
                          INTERNAL.remove();
                          originals.clear();
                          promotedCore = null;
                          restoreRequested = false;
                          clearTrackedVotes(restoredVotes);
                        }
                      }
                      int priority = (Integer) p.args[hookedPriorityIndex];
                      if (priority == 80) {
                        thermalCore = p.thisObject;
                        Object voteValue = p.args[hookedVoteIndex];
                        Object rate = field(voteValue, "mRefreshRate");
                        thermalKnown = voteValue == null || rate instanceof Number;
                        thermalMax =
                            voteValue == null
                                ? Float.POSITIVE_INFINITY
                                : rate instanceof Number ? ((Number) rate).floatValue() : Float.NaN;
                        if ((!thermalKnown
                                || thermalMax < Math.max(Config.effectiveRate(), targetRate()))
                            && promotedCore == p.thisObject) {
                          boolean restoredVotes = false;
                          try {
                            INTERNAL.set(true);
                            for (OriginalVote original : originals.values()) {
                              original.method.invoke(p.thisObject, original.arguments);
                              restored++;
                            }
                            restoredVotes = true;
                          } catch (Throwable error) {
                            XposedBridge.log(
                                "animation thermal restore failed: "
                                    + error.getClass().getSimpleName());
                          } finally {
                            INTERNAL.remove();
                            originals.clear();
                            promotedCore = null;
                            clearTrackedVotes(restoredVotes);
                          }
                        }
                      }
                      if (priority == 85 || priority == 90) {
                        if (promotedCore != null && promotedCore != p.thisObject) return;
                        originals.remove(priority);
                        clearAppTransition(priority);
                        trackVote(priority, 0);
                        Object nativeVote = p.args[hookedVoteIndex],
                            rate = field(nativeVote, "mRefreshRate"),
                            source = field(nativeVote, "mRequestSource");
                        boolean launcher =
                            priority == 85
                                && source instanceof String
                                && (AdaptivePolicy.isForegroundLauncherSource((String) source)
                                    || (AdaptivePolicy.isLauncherSource((String) source)
                                        && targetRate() < ((rate instanceof Number)
                                            ? ((Number) rate).floatValue() : 0f)));
                        if (rate instanceof Number
                            && (Math.abs(((Number) rate).floatValue() - 120f) < 0.1f
                                || (source instanceof String
                                    && AdaptivePolicy.isLauncherSource((String) source)
                                    && ((Number) rate).floatValue() > targetRate()))
                            && (launcher || priority == 90 && (inside()
                                || (source instanceof String
                                    && AdaptivePolicy.isLauncherSource((String) source))))) {
                          // Read the actual current vote map, including a clear80 vote,
                          // rather than waiting for a future thermal callback.
                          thermalKnown = false;
                          try {
                            Object votes = field(p.thisObject, "mVotes");
                            if (votes != null) {
                              Object heat = XposedHelpers.callMethod(votes, "get", 80),
                                  value = field(heat, "mRefreshRate");
                              thermalCore = p.thisObject;
                              thermalKnown = heat == null || value instanceof Number;
                              thermalMax =
                                  heat == null
                                      ? Float.POSITIVE_INFINITY
                                      : value instanceof Number
                                          ? ((Number) value).floatValue()
                                          : Float.NaN;
                            }
                          } catch (Throwable ignored) {
                            thermalKnown = false;
                          }
                          if (thermalCore == p.thisObject && allowed(priority))
                            try {
                              int target = targetRate();
                              if (source instanceof String
                                  && AdaptivePolicy.isLauncherSource((String) source)
                                  && !AdaptivePolicy.isForegroundLauncherSource((String) source)
                                  && target < ((Number) rate).floatValue()) {
                                appTransitionStarts++;
                                lastAppTransitionTarget = target;
                                appTransitionRate = target;
                                appTransitionPriority = priority;
                                appTransitionUntil = android.os.SystemClock.uptimeMillis() + 850L;
                                AdaptivePolicy.transitionCapChanged();
                                return;
                              }
                              Object replacement =
                                  factory.invoke(
                                      null,
                                      (float) target,
                                      (float) target);
                              if (source != null) {
                                Field f = vote.getDeclaredField("mRequestSource");
                                f.setAccessible(true);
                                f.set(replacement, source);
                              }
                              Object[] originalArguments = p.args.clone();
                              originalArguments[hookedVoteIndex] = nativeVote;
                              p.args[hookedVoteIndex] = replacement;
                              originals.put(
                                  priority, new OriginalVote(updateVote, originalArguments));
                              promotedCore = p.thisObject;
                              trackVote(priority, target);
                              if (priority == 85) promoted85++;
                              else promoted90++;
                            } catch (Throwable ignored) {
                            }
                        }
                      }
                    }
                })
            != null) installed.add(voteSignature(updateVote));
      }
      thermalHook = !installed.isEmpty();
      voteHookStatus =
          candidates.isEmpty()
              ? "not-found"
              : selected == null
                  ? "ambiguous:" + candidates.size()
                  : installed.size() + "/" + candidates.size() + ":" + String.join(",", installed);
      Hook.recordBinding(
          "animation.thermal-vote",
          thermalHook ? "bound:" + String.join(",", installed) : voteHookStatus);
      if (selected == null && !candidates.isEmpty())
        XposedBridge.log("ambiguous updateVoteLocked signatures; animation vote hook skipped");
    } catch (Throwable ignored) {
      thermalHook = false;
      voteHookStatus = "error:" + ignored.getClass().getSimpleName();
      Hook.recordBinding("animation.thermal-vote", voteHookStatus);
      XposedBridge.log("animation vote hook failed: " + ignored.getClass().getSimpleName());
    }
    int requestMatches = 0, requestInstalled = 0, boostMatches = 0, boostInstalled = 0;
    try {
      Class<?> policy =
          Class.forName("com.android.server.wm.OplusRefreshRatePolicyImpl", false, cl);
      Class<?> utils = Class.forName("com.android.server.wm.OplusRefreshRateUtils", false, cl);
      for (Method method : policy.getDeclaredMethods()) {
        if (method.getName().equals("requestRefreshRate")
            && method.getParameterCount() == 4
            && method.getParameterTypes()[0] == int.class
            && method.getParameterTypes()[2] == float.class) {
          requestMatches++;
          boolean hooked =
              XposedBridge.hookMethod(
                      method,
                      new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                          int priority = (Integer) p.args[0];
                          boolean eligible = false, foregroundLauncher = false;
                          if ((priority == 40 || priority == 90)
                              && p.args[2] instanceof Float
                              && Math.abs((Float) p.args[2] - 120f) < 0.1f
                              && (priority == 40 ? allowed(priority) : scopeAllowed(priority))) {
                            try {
                              Object source =
                                  XposedHelpers.callStaticMethod(
                                      utils, "getRequestSource", field(p.thisObject, "mContext"));
                              eligible =
                                  source instanceof String
                                      && AdaptivePolicy.isLauncherSource((String) source);
                              foregroundLauncher = eligible && AdaptivePolicy.isForegroundLauncherSource((String) source);
                            } catch (Throwable ignored) {
                            }
                          }
                          push(eligible ? priority : 0);
                          // Start the bounded ceiling at the recognized request, before the
                          // core vote callback, rather than waiting for its later promotion.
                          if (eligible && !foregroundLauncher && thermalHook && thermalKnown
                              && thermalMax >= Math.max(Config.effectiveRate(), targetRate())
                              && AdaptivePolicy.coldAndUnrestricted()
                              && AdaptivePolicy.transitionCapAllowed()
                              && AdaptivePolicy.unlockTarget() == 0
                              && targetRate() < Config.effectiveRate()) {
                            appTransitionStarts++;
                            lastAppTransitionTarget = targetRate();
                            appTransitionRate = lastAppTransitionTarget;
                            appTransitionPriority = priority;
                            appTransitionUntil = android.os.SystemClock.uptimeMillis() + 850L;
                            AdaptivePolicy.transitionCapChanged();
                          }
                          // The low-priority request can be promoted directly. Priority90
                          // is promoted at core update so its original can be restored on heat.
                          if (eligible && priority == 40) {
                            p.args[2] = (float) targetRate();
                            promoted40++;
                          }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                          pop();
                        }
                      })
                  != null;
          if (hooked) requestInstalled++;
          requestHook |= hooked;
        }
        if (method.getName().equals("startAppSwitchBoost") && method.getParameterCount() == 1) {
          boostMatches++;
          boolean hooked =
              XposedBridge.hookMethod(
                  method,
                  new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam p) {
                      boolean yes = false;
                      if (scopeAllowed(90))
                        try {
                          yes =
                              Boolean.FALSE.equals(
                                  XposedHelpers.callMethod(
                                      p.thisObject, "isActivityDisableBoostForHome", p.args[0]));
                        } catch (Throwable ignored) {
                        }
                      push(yes ? 90 : 0);
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam p) {
                      pop();
                    }
                  })
              != null;
          if (hooked) boostInstalled++;
        }
      }
      requestBinding = bindingResult(requestMatches, requestInstalled);
      boostBinding = bindingResult(boostMatches, boostInstalled);
      Hook.recordBinding("animation.request-refresh", requestBinding);
      Hook.recordBinding("animation.app-switch-boost", boostBinding);
      // Restore only helper mappings scoped by native ordinary animation requests.
      launcherRateIdBinding =
          Hook.hookAll(
              "animation.launcher-rate-map",
              policy,
              "getLauncherRateId",
              new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                  if (insideLow()
                      && p.getThrowable() == null
                      && Integer.valueOf(3).equals(p.getResult())
                      && p.args.length == 1
                      && (Integer.valueOf(3).equals(p.args[0])
                          || Integer.valueOf(7).equals(p.args[0])
                          || Integer.valueOf(Hook.highRateId()).equals(p.args[0])))
                    p.setResult(Hook.rateId(targetRate()));
                }
              });
      defaultMaxBinding =
          Hook.hookAll(
              "animation.default-max-map",
              policy,
              "adjustRefreshForDefaultMax",
              new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                  if (insideLow()
                      && p.getThrowable() == null
                      && Integer.valueOf(3).equals(p.getResult())
                      && p.args.length == 2
                      && "limit appSwitchBoost".equals(p.args[1])
                      && (Integer.valueOf(3).equals(p.args[0])
                          || Integer.valueOf(7).equals(p.args[0])
                          || Integer.valueOf(Hook.highRateId()).equals(p.args[0])))
                    p.setResult(Hook.rateId(targetRate()));
                }
              });
    } catch (Throwable error) {
      String failure = "adapter-error:" + error.getClass().getSimpleName();
      if ("not-attempted".equals(requestBinding)) requestBinding = failure;
      if ("not-attempted".equals(boostBinding)) boostBinding = failure;
      if ("not-attempted".equals(launcherRateIdBinding)) launcherRateIdBinding = failure;
      if ("not-attempted".equals(defaultMaxBinding)) defaultMaxBinding = failure;
      Hook.recordBinding("animation.request-refresh", requestBinding);
      Hook.recordBinding("animation.app-switch-boost", boostBinding);
      Hook.recordBinding("animation.launcher-rate-map", launcherRateIdBinding);
      Hook.recordBinding("animation.default-max-map", defaultMaxBinding);
    }
  }

  private static String bindingResult(int matches, int installed) {
    if (matches == 0) return "not-found";
    if (installed == matches) return "bound:" + installed;
    return "partial:" + installed + "/" + matches;
  }

  // Restore inside the next native vote callback, under its owning WM lock.
  static void refresh() {
    if (recentsUntil != 0) {
      recentsUntil = 0;
      recentsOwner = null;
      AdaptivePolicy.transitionCapChanged();
    }
    if (appTransitionUntil != 0) {
      appTransitionUntil = 0;
      AdaptivePolicy.transitionCapChanged();
    }
    if (promotedCore != null) restoreRequested = true;
  }

  private static void trackVote(int priority, int rate) {
    int previous;
    if (priority == 85) {
      previous = trackedLauncherVote;
      trackedLauncherVote = rate;
    } else {
      previous = trackedTransitionVote;
      trackedTransitionVote = rate;
    }
    if (previous != rate) AdaptivePolicy.animationVoteChanged();
  }

  private static void clearTrackedVotes(boolean restoredVotes) {
    appTransitionUntil = 0;
    AdaptivePolicy.transitionCapChanged();
    int value = restoredVotes ? 0 : -1;
    trackVote(85, value);
    trackVote(90, value);
  }

  static String trackedVoteStatus() {
    return "launcher:" + trackedRate(trackedLauncherVote)
        + ",transition:" + trackedRate(trackedTransitionVote);
  }

  private static String trackedRate(int rate) {
    return rate < 0 ? "unknown" : rate == 0 ? "none" : rate + "Hz";
  }

  static String status() {
    return "requestHook:"
        + requestHook
        + ",thermalHook:"
        + thermalHook
        + ",voteHooks:"
        + voteHookStatus
        + ",requestBinding:"
        + requestBinding
        + ",boostBinding:"
        + boostBinding
        + ",launcherRateIdBinding:"
        + launcherRateIdBinding
        + ",defaultMaxBinding:"
        + defaultMaxBinding
        + ",thermalKnown:"
        + thermalKnown
        + ",thermalMax:"
        + thermalMax
        + ",promoted40:"
        + promoted40
        + ",promoted85:"
        + promoted85
        + ",promoted90:"
        + promoted90
        + ",guarded90:"
        + guarded90
        + ",restored:"
        + restored
        + ",appTransitionStarts:" + appTransitionStarts
        + ",lastAppTransitionTarget:" + lastAppTransitionTarget
        + ",trackedVotes:"
        + trackedVoteStatus() + ",recents={" + recentsStatus() + "},dynamicFrame=" + OpFrameRequest.status();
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
