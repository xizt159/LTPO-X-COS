package com.ltpoxcos;

import com.ltpoxcos.xp.IXposedHookLoadPackage;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import com.ltpoxcos.xp.XposedHelpers;
import com.ltpoxcos.xp.callbacks.XC_LoadPackage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

// No module file writes. Detailed status is available through dumpsys.
/**
 * OP15 r6: native165 profile, keep verified low-light LTPO adapters, and delegateIME and
 * idle-playback ceilings to AdaptivePolicy.
 */
public final class Hook implements IXposedHookLoadPackage {
  private static final String SYSTEM_PACKAGE = "android";
  private static volatile int highRateId = -1;
  private static volatile Class<?> rateUtils;
  private static volatile java.util.Map<Integer, Integer> rateIds =
      java.util.Collections.emptyMap();
  private static final Map<String, String> SYSTEM_BINDINGS = new LinkedHashMap<>();

  static synchronized void recordBinding(String name, String result) {
    SYSTEM_BINDINGS.put(name, result);
    if (!result.startsWith("bound:"))
      XposedBridge.log("hook binding " + name + " " + result);
  }

  static String hookAll(
      String name, Class<?> type, String methodName, XC_MethodHook callback) {
    int matches = 0;
    int installed = 0;
    for (Class<?> current = type; current != null; current = current.getSuperclass())
      for (Method method : current.getDeclaredMethods())
        if (method.getName().equals(methodName)) {
          matches++;
          if (XposedBridge.hookMethod(method, callback) != null) installed++;
        }
    String result =
        matches == 0
            ? "not-found"
            : installed == matches
                ? "bound:" + installed
                : "partial:" + installed + "/" + matches;
    recordBinding(name, result);
    return result;
  }

  static boolean hookExact(String name, Method method, XC_MethodHook callback) {
    boolean installed = XposedBridge.hookMethod(method, callback) != null;
    recordBinding(name, installed ? "bound:1" : "hook-failed");
    return installed;
  }

  static synchronized String bindingStatus() {
    StringBuilder status = new StringBuilder();
    for (Map.Entry<String, String> binding : SYSTEM_BINDINGS.entrySet()) {
      if (status.length() > 0) status.append(',');
      status.append(binding.getKey()).append('=').append(binding.getValue());
    }
    return status.length() == 0 ? "not-started" : status.toString();
  }

  static int idleAwareRateId() {
    return Idle144Policy.active() ? 3 : highRateId();
  }

  static int highRateId() {
    return configuredRateId();
  }

  static boolean hasExactRate(int rate) { return rateIds.containsKey(rate); }

  static int rateId(int rate) {
    java.util.Map<Integer, Integer> ids = rateIds;
    Integer standard = ids.get(60);
    return RateProfile.rateId(rate, ids, standard == null ? highRateId : standard);
  }

  static boolean mappedRate(int rate) { return rateIds.containsKey(rate); }

  static int configuredRateId() {
    return rateId(AdaptivePolicy.configuredSceneRate());
  }

  private static volatile Object lastDc;
  private static volatile int lastDcRequested = -1;
  private static volatile AdaptivePickerObservation adaptivePickerObservation;

  private static final class AdaptivePickerObservation {
    final String policy;
    final int candidate;

    AdaptivePickerObservation(String policy, int candidate) {
      this.policy = policy;
      this.candidate = candidate;
    }
  }

  private static void observeAdaptivePicker(String policy, int candidate) {
    AdaptivePickerObservation previous = adaptivePickerObservation;
    if (previous != null && previous.candidate == candidate && previous.policy.equals(policy))
      return;
    adaptivePickerObservation = new AdaptivePickerObservation(policy, candidate);
    AdaptivePolicy.pickerCandidateChanged();
  }

  static String adaptivePickerStatus() {
    AdaptivePickerObservation observation = adaptivePickerObservation;
    if (observation == null) return "not observed";
    for (Map.Entry<Integer, Integer> entry : rateIds.entrySet())
      if (entry.getValue() == observation.candidate)
        return observation.policy + ", candidate " + entry.getKey() + " Hz (ID "
            + observation.candidate + ")";
    return observation.policy + ", candidate ID " + observation.candidate + " (unmapped)";
  }

  static void configurationChanged() {
    Object dc = lastDc;
    int nativeLimit = lastDcRequested;
    if (dc != null && nativeLimit >= 0)
      try {
        XposedHelpers.callMethod(dc, "setLimitMaxRefreshRateId", nativeLimit);
      } catch (Throwable ignored) {
      }
    refreshVideoPolicy();
  }

  private static volatile Object videoPolicy;
  private static volatile long videoCandidates;
  // Temporary M6.2 evidence: last actual Cinema picker decision, not a
  // measurement of panel timing. No owner name or additional native reads.
  private static volatile CinemaPickerObservation cinemaPickerObservation;
  private static final class CinemaPickerObservation {
    final int target, picked, returned;
    final String decision;
    final long at;
    CinemaPickerObservation(int target, int picked, int returned, String decision) {
      this.target = target; this.picked = picked; this.returned = returned;
      this.decision = decision; this.at = android.os.SystemClock.elapsedRealtime();
    }
  }

  private static void observeCinemaPicker(int target, int picked, int returned, String decision) {
    CinemaPickerObservation before = cinemaPickerObservation;
    // Keep an observation across repeated calls without churn on the picker path.
    if (before == null || before.target != target || before.picked != picked
        || before.returned != returned || !before.decision.equals(decision))
      cinemaPickerObservation = new CinemaPickerObservation(target, picked, returned, decision);
  }


  static void refreshVideoPolicy() {
    Object p = videoPolicy;
    if (p != null)
      try {
        XposedHelpers.callMethod(p, "requestUpadate", "ltpoxcos-video-idle");
      } catch (Throwable ignored) {
      }
  }

  static String videoCandidateStatus() {
    CinemaPickerObservation observation = cinemaPickerObservation;
    return "candidateCaps:" + videoCandidates + ",lastCinemaPicker:{"
        + (observation == null ? "none" : "ceilingHz:" + observation.target
            + ",pickedId:" + observation.picked + ",returnedId:" + observation.returned
            + ",decision:" + observation.decision
            + ",unchangedForMs:" + Math.max(0, android.os.SystemClock.elapsedRealtime() - observation.at))
        + "}";
  }

  private static final java.util.concurrent.atomic.AtomicBoolean INSTALLED =
      new java.util.concurrent.atomic.AtomicBoolean();

  private static volatile int selectedSettingMode = -1;
  private static volatile String rateMapStatus = "not-checked";
  private static final Set<String> STOCK_LOW_RATE_PACKAGES =
      new HashSet<>(
          Arrays.asList(
              // C.61 adfr_to_hw list
              "tv.danmaku.bili",
              "com.hunantv.imgo.activity",
              "com.ss.android.article.video",
              "com.tencent.qqlive",
              "com.qiyi.video",
              "com.sina.weibo",
              // C.61 short-video/content-idle list
              "com.ss.android.ugc.aweme",
              "com.ss.android.ugc.aweme.lite",
              "com.ss.android.ugc.live",
              "com.smile.gifmaker",
              "com.kuaishou.nebula",
              "com.tencent.wemeet.app",
              "com.sankuai.meituan"));

  @Override
  public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
    android.util.Log.i("LTPO-X-COS", "load pkg=" + lp.packageName);
    if ("com.android.settings".equals(lp.packageName)) {
      Config.bootstrap(lp.classLoader);
      SettingsIntegration.install(lp.classLoader);
      SupportedAppsIntegration.install(lp.classLoader);
      return;
    }
    if (!SYSTEM_PACKAGE.equals(lp.packageName) && !"system".equals(lp.packageName)) {
      return;
    }
    // 不限制机型：非 OPPO 设备上各 Hook 找不到类会自行跳过，不会影响系统。

    if (!INSTALLED.compareAndSet(false, true)) return;
    rateMapCompatible = hasExpectedRateMap(lp.classLoader);
    android.util.Log.i(
        "LTPO-X-COS",
        "system refresh adapter="
            + (rateMapCompatible ? "ready" : "disabled")
            + " ("
            + rateMapStatus
            + ")");
    if (rateMapCompatible) {
      hookVendorRateClamp(lp.classLoader);
      recordBinding("default-rate-mapping", "native-preserved");
      hookDefaultWindowRate(lp.classLoader);
      removeDcRateCap(lp.classLoader);
      AdaptivePolicy.install(lp.classLoader);
      AnimationPolicy.install(lp.classLoader);
      OpFrameRequest.install(lp.classLoader, false);
      preserveFullBrightnessDc(lp.classLoader);
      NativeIdlePolicy.install(lp.classLoader);
      NativeReservePolicy.install(lp.classLoader);
    }
  }

  private static volatile int labelFixed;
  private static volatile boolean rateMapCompatible;

  static String rateMapStatus() {
    return rateMapStatus;
  }

  private static boolean hasExpectedRateMap(ClassLoader cl) {
    rateMapStatus = "checking";
    try {
      Class<?> utils = XposedHelpers.findClass("com.android.server.wm.OplusRefreshRateUtils", cl);
      rateUtils = utils;
      java.util.Map<Integer, Integer> map = new java.util.HashMap<>();
      for (int id = 1; id <= 16; id++)
        try {
          Object n = XposedHelpers.callStaticMethod(utils, "getRefreshRateById", id);
          if (n instanceof Number) {
            float hz = ((Number) n).floatValue();
            for (int rate : new int[] {60, 90, 120, 144, 165, 185})
              if (Math.abs(hz - rate) < 0.1f && !map.containsKey(rate)) map.put(rate, id);
          }
        } catch (Throwable ignored) {
        }
      rateIds = java.util.Collections.unmodifiableMap(map);
      int[] ids = {1, 2, 3};
      float[] rates = {90f, 60f, 120f};
      for (int i = 0; i < ids.length; i++) {
        Object value = XposedHelpers.callStaticMethod(utils, "getRefreshRateById", ids[i]);
        if (!(value instanceof Number)
            || Math.abs(((Number) value).floatValue() - rates[i]) >= 0.1f) {
          rateMapStatus = "unexpected-rate-id-" + ids[i] + ":" + value;
          return false;
        }
      }
      highRateId =
          RateProfile.highRateId(
              id -> {
                Object value = XposedHelpers.callStaticMethod(utils, "getRefreshRateById", id);
                return value instanceof Number ? ((Number) value).floatValue() : Float.NaN;
              });
      if (highRateId < 0) {
        rateMapStatus = "high-rate-id-not-found";
        return false;
      }
      rateMapStatus = "ready:highRateId=" + highRateId + ",ids=" + rateIds;
      return true;
    } catch (Throwable ignored) {
      rateMapStatus = "adapter-error:" + ignored.getClass().getSimpleName();
      return false;
    }
  }

  static String lowBrightnessStatus() {
    return NativeIdlePolicy.status();
  }

  private static void preserveFullBrightnessDc(ClassLoader cl) {
    String binding = "dc-brightness-preserve";
    try {
      Class<?> manager =
          XposedHelpers.findClass("com.oplus.vrr.OPlusExternalRefreshRateManager", cl);
      Method reset = manager.getDeclaredMethod("handleDcModeStatus");
      if (reset.getReturnType() != Void.TYPE) {
        recordBinding(binding, "signature-mismatch:" + reset.getReturnType().getSimpleName());
        return;
      }
      hookExact(
          binding,
          reset,
          new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
              if (!Config.refresh("low_light") || p.args == null || p.args.length != 0) {
                return;
              }
              Object lock = field(p.thisObject, "mStateLock");
              if (lock == null) {
                return;
              }
              synchronized (lock) {
                Object mode = field(p.thisObject, "mCurrentEPMode");
                Object enabled = field(p.thisObject, "mIsGameDcFpsEnable");
                if (Integer.valueOf(2).equals(mode) && Boolean.TRUE.equals(enabled)) {
                  p.setResult(null);
                }
              }
            }
          });
    } catch (Throwable error) {
      recordBinding(binding, "adapter-error:" + error.getClass().getSimpleName());
      // Unknown builds/classes keep their original behavior.
    }
  }

  private static void removeDcRateCap(ClassLoader cl) {
    String setBinding = "dc-set-cap";
    String getBinding = "dc-get-cap";
    try {
      Class<?> dc =
          XposedHelpers.findClass("com.android.server.wm.OplusRefreshRateDCController", cl);
      hookAll(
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
      hookAll(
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
      recordBinding(setBinding, "adapter-error:" + error.getClass().getSimpleName());
      recordBinding(getBinding, "adapter-error:" + error.getClass().getSimpleName());
      // Leave any unavailable vendor entry unmodified.
    }
  }

  private static void hookDefaultWindowRate(ClassLoader cl) {
    String binding = "default-window-rate";
    try {
      Class<?> policy =
          XposedHelpers.findClass("com.android.server.wm.OplusRefreshRatePolicyImpl", cl);
      hookAll(
          binding,
          policy,
          "getWindowPreferredModeId",
          new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
              if (p.args == null || p.args.length < 1 || !(p.args[0] instanceof Number)) {
                return;
              }
              if (!Config.snapshotReady() || !Config.on("refresh")) return;
              Object observer = field(p.thisObject, "mSettingsObserver");
              Object modeValue = field(observer, "mCurrentPickMode");
              int mode =
                  modeValue instanceof Number
                      ? ((Number) modeValue).intValue()
                      : selectedSettingMode;
              int picked = ((Number) p.args[0]).intValue();
              int unlock = AdaptivePolicy.unlockTarget();
              if (unlock > 0 && picked >= 0) { p.args[0] = rateId(unlock); return; }
              if (Idle144Policy.owner(candidatePackage(field(p.thisObject, "mPickRefreshRateData")))
                  && (picked == 4 || picked == 3 || picked == 7)) {
                p.args[0] = 3;
                return;
              }
              videoPolicy = p.thisObject;
              if (VideoIdlePolicy.watching()) {
                Object candidate = field(p.thisObject, "mPickRefreshRateData");
                if (VideoIdlePolicy.watchingPackage(candidatePackage(candidate))) {
                  int target = VideoIdlePolicy.targetRate();
                  int videoMode = Config.videoMode();
                  if (videoMode == VideoMode.BATTERY) {
                    if (picked == 1 || picked == 3 || picked == 4 || picked == 7) {
                      p.args[0] = Integer.valueOf(2);
                      videoCandidates++;
                    }
                  } else if (videoMode == VideoMode.CINEMA && target > 0) {
                    // Cinema can only lower a known OEM candidate; never promote an OEM vote.
                    int returned = picked;
                    String decision = "window-request-or-unknown";
                    if (candidateWindowRequestRate(candidate) == 0) {
                      Map<Integer, Integer> ids = rateIds;
                      Integer targetId = ids.get(target);
                      decision = "unmapped";
                      for (Map.Entry<Integer, Integer> entry : ids.entrySet())
                        if (targetId != null && entry.getValue() == picked) {
                          decision = "native-at-or-below-ceiling";
                          if (entry.getKey() > target) {
                            returned = targetId;
                            p.args[0] = targetId;
                            videoCandidates++;
                            decision = "lowered";
                          }
                          break;
                        }
                    }
                    observeCinemaPicker(target, picked, returned, decision);
                  }
                  return;
                }
              }

              // App-specific rules and surface overrides may also replace non-120 candidates.
              Object selectedPicker = field(p.thisObject, "mPickRefreshRateData");
              String selectedPkg = candidatePackage(selectedPicker);
              AppProfiles.Rule appRule = Config.profile(selectedPkg);
              // Only ordinary foreground windows with no explicit window rate request.
              // Keep OEM low-rate exceptions and never change global boot mappings.
              if (Config.foregroundOwner(selectedPkg)) {
                boolean eligible = AdaptivePolicy.highAppRateAllowed(selectedPkg)
                    && candidateWindowRequestRate(selectedPicker) == 0;
                // COS17 default app correction must not override an explicit OEM
                // user app setting or an unknown picker source.
                if (eligible && AdaptivePolicy.cos17App90Target(selectedPkg, Config.effectiveRate()))
                  eligible = explicitUserOverrideRate(p.thisObject, selectedPkg, mode) == 0
                      && (picked == 1 || picked == 3 || picked == rateId(Config.effectiveRate()));
                AdaptivePolicy.highPickerObserved(selectedPkg, eligible);
              }
              if (picked == 3 && Config.effectiveRate() > 120
                  && AdaptivePolicy.highAppRateAllowed(selectedPkg)
                  && !STOCK_LOW_RATE_PACKAGES.contains(selectedPkg)
                  && candidateWindowRequestRate(selectedPicker) == 0
                  && rateIds.containsKey(Config.effectiveRate())) {
                p.args[0] = rateId(Config.effectiveRate());
                return;
              }
              if (appRule != null) {
                if (!Config.foregroundOwner(selectedPkg)) return;
                if (appRule.explicit()
                    && !appRule.fixed()
                    && !"com.ltpoxcos".equals(selectedPkg)
                    && !"com.android.settings".equals(selectedPkg)
                    && !AdaptivePolicy.isLauncherPackage(selectedPkg)
                    && !AdaptivePolicy.activeRequest()
                    && !AdaptivePolicy.hasSpecialRateFor(selectedPkg))
                  observeAdaptivePicker(appRule.mode.equals("follow") ? "follow" : "variable", picked);
                if (appRule.explicit()
                    && (appRule.fixed() || AdaptivePolicy.hasSpecialRateFor(selectedPkg))
                    && (picked == 1 || picked == 2 || picked == 3 || picked == 4 || picked == 7))
                  p.args[0] = rateId(AdaptivePolicy.rateForPackage(selectedPkg));
                return;
              }
              if (Config.app(selectedPkg) && candidateWindowRequestRate(selectedPicker) == 0) {
                p.args[0] = configuredRateId();
                return;
              }
              Object picker = field(p.thisObject, "mPickRefreshRateData");
              String pkg = candidatePackage(picker);
              boolean specialRate = AdaptivePolicy.hasSpecialRateFor(pkg);
              if (pkg.isEmpty()
                  || (!specialRate && STOCK_LOW_RATE_PACKAGES.contains(pkg))
                  || (!specialRate
                      && candidateWindowRequestRate(picker) != 0
                      && !("com.android.launcher".equals(pkg)
                          && candidateWindowRequestRate(picker) == 3))
                  || (!specialRate && explicitUserOverrideRate(p.thisObject, pkg, mode) != 0)) {
                return;
              }
              if (specialRate
                  && (picked == 1 || picked == 2 || picked == 3 || picked == 4 || picked == 7)) {
                p.args[0] = Integer.valueOf(rateId(AdaptivePolicy.rateForPackage(pkg)));
                return;
              }
              if (picked != 3) return;
              p.args[0] = Integer.valueOf(configuredRateId());
            }
          });
    } catch (Throwable error) {
      recordBinding(binding, "adapter-error:" + error.getClass().getSimpleName());
      // Preserve system behavior if a vendor hook cannot be installed.
    }
  }

  static boolean ordinaryHighRatePackage(String owner) {
    return owner != null && !owner.isEmpty() && !STOCK_LOW_RATE_PACKAGES.contains(owner);
  }

  private static String candidatePackage(Object picker) {
    if (picker == null) {
      return "";
    }
    try {
      Object value = XposedHelpers.callMethod(picker, "candidateWinPkgName");
      return value == null ? "" : String.valueOf(value);
    } catch (Throwable t) {
      return "";
    }
  }

  private static int candidateWindowRequestRate(Object picker) {
    if (picker == null) {
      return -1;
    }
    try {
      Object value = XposedHelpers.callMethod(picker, "candidateWinReqRateId");
      return value instanceof Number ? ((Number) value).intValue() : -1;
    } catch (Throwable t) {
      return -1;
    }
  }

  private static int explicitUserOverrideRate(Object policy, String pkg, int mode) {
    if (policy == null || pkg == null || pkg.isEmpty()) {
      return -1;
    }
    try {
      Object configs = field(policy, "mConfigs");
      if (configs == null) {
        return -1;
      }
      Object data = XposedHelpers.callMethod(configs, "getPreferredRefreshRateData", pkg, null);
      if (data == null) {
        return 0;
      }
      Object value =
          XposedHelpers.callMethod(
              data, "getOverridePreferredRefreshRateId", Integer.valueOf(mode == 0 ? 0 : 3));
      return value instanceof Number ? ((Number) value).intValue() : -1;
    } catch (Throwable t) {
      // Fail safe: preserve the stock candidate when its source is unknown.
      return 3;
    }
  }

  private static void hookVendorRateClamp(ClassLoader cl) {
    String binding = "vendor-rate-clamp";
    try {
      Class<?> policy =
          XposedHelpers.findClass("com.android.server.wm.OplusRefreshRatePolicyImpl", cl);
      hookAll(
          binding,
          policy,
          "forceMaxRefreshRateSettings",
          new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
              if (p.args == null || p.args.length != 1 || !(p.args[0] instanceof Number)) {
                return;
              }
              int requested = ((Number) p.args[0]).intValue();
              boolean changed = selectedSettingMode != requested;
              selectedSettingMode = requested;
              if (changed) AdaptivePolicy.systemModeChanged();
              // Observe mode changes, but never replace the global OEM mode mapping.
            }
          });
    } catch (Throwable error) {
      recordBinding(binding, "adapter-error:" + error.getClass().getSimpleName());
      // Preserve system behavior if a vendor hook cannot be installed.
    }
  }

  private static Object field(Object obj, String name) {
    if (obj == null) {
      return null;
    }
    Class<?> c = obj.getClass();
    while (c != null) {
      try {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(obj);
      } catch (Throwable ignored) {
        c = c.getSuperclass();
      }
    }
    return null;
  }
}
