package com.ltpoxcos;

import static com.ltpoxcos.NativeFields.fieldContinuing;

import com.ltpoxcos.xp.IXposedHookLoadPackage;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import com.ltpoxcos.xp.XposedHelpers;
import com.ltpoxcos.xp.callbacks.XC_LoadPackage;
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

  static int rateId(int rate) { return RatePickerAdapterOplus.rateId(rate); }

  static boolean mappedRate(int rate) { return RatePickerAdapterOplus.mappedRate(rate); }

  static int configuredRateId() {
    return rateId(AdaptivePolicy.configuredSceneRate());
  }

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
    for (Map.Entry<Integer, Integer> entry : RatePickerAdapterOplus.rateIds().entrySet())
      if (entry.getValue() == observation.candidate)
        return observation.policy + ", candidate " + entry.getKey() + " Hz (ID "
            + observation.candidate + ")";
    return observation.policy + ", candidate ID " + observation.candidate + " (unmapped)";
  }

  static void configurationChanged() {
    DcRateAdapterOplus.refresh();
    refreshVideoPolicy();
  }

  private static volatile Object videoPolicy;
  private static volatile long videoCandidates;

  static void refreshVideoPolicy() {
    Object p = videoPolicy;
    if (p != null)
      try {
        XposedHelpers.callMethod(p, "requestUpadate", "ltpoxcos-video-idle");
      } catch (Throwable ignored) {
      }
  }

  static String videoCandidateStatus() {
    return "candidateCaps:" + videoCandidates;
  }

  private static final java.util.concurrent.atomic.AtomicBoolean INSTALLED =
      new java.util.concurrent.atomic.AtomicBoolean();

  private static volatile int selectedSettingMode = -1;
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
    boolean rateMapCompatible = hasExpectedRateMap(lp.classLoader);
    android.util.Log.i(
        "LTPO-X-COS",
        "system refresh adapter="
            + (rateMapCompatible ? "ready" : "disabled")
            + " ("
            + rateMapStatus()
            + ")");
    if (rateMapCompatible) {
      hookVendorRateClamp(lp.classLoader);
      recordBinding("default-rate-mapping", "native-preserved");
      hookDefaultWindowRate(lp.classLoader);
      DcRateAdapterOplus.installRateCap(lp.classLoader);
      AdaptivePolicy.install(lp.classLoader);
      AnimationPolicy.install(lp.classLoader);
      DynamicFrameAdapterOplus.install(lp.classLoader, false);
      DcRateAdapterOplus.installBrightnessPreserve(lp.classLoader);
      TouchIdleAdapterOplus.install(lp.classLoader);
      ReserveTableAdapterOplus.install(lp.classLoader);
    }
  }


  static String rateMapStatus() {
    return RatePickerAdapterOplus.status();
  }

  private static boolean hasExpectedRateMap(ClassLoader cl) {
    return RatePickerAdapterOplus.discover(cl);
  }

  static String lowBrightnessStatus() {
    return TouchIdleAdapterOplus.status();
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
              Object observer = fieldContinuing(p.thisObject, "mSettingsObserver");
              Object modeValue = fieldContinuing(observer, "mCurrentPickMode");
              int mode =
                  modeValue instanceof Number
                      ? ((Number) modeValue).intValue()
                      : selectedSettingMode;
              int picked = ((Number) p.args[0]).intValue();
              int unlock = AdaptivePolicy.unlockTarget();
              if (unlock > 0 && picked >= 0) { p.args[0] = rateId(unlock); return; }
              if (Idle144Policy.owner(RatePickerAdapterOplus.candidatePackage(fieldContinuing(p.thisObject, "mPickRefreshRateData")))
                  && (picked == 4 || picked == 3 || picked == 7)) {
                p.args[0] = 3;
                return;
              }
              videoPolicy = p.thisObject;
              if (VideoIdlePolicy.watching()) {
                Object candidate = fieldContinuing(p.thisObject, "mPickRefreshRateData");
                if (VideoIdlePolicy.watchingPackage(RatePickerAdapterOplus.candidatePackage(candidate))) {
                  if (picked == 1 || picked == 3 || picked == 4 || picked == 7) {
                    p.args[0] = Integer.valueOf(2);
                    videoCandidates++;
                  }
                  return;
                }
              }

              // App-specific rules and surface overrides may also replace non-120 candidates.
              Object selectedPicker = fieldContinuing(p.thisObject, "mPickRefreshRateData");
              String selectedPkg = RatePickerAdapterOplus.candidatePackage(selectedPicker);
              AppProfiles.Rule appRule = Config.profile(selectedPkg);
              // Only ordinary foreground windows with no explicit window rate request.
              // Keep OEM low-rate exceptions and never change global boot mappings.
              if (Config.foregroundOwner(selectedPkg)) {
                boolean eligible = AdaptivePolicy.highAppRateAllowed(selectedPkg)
                    && RatePickerAdapterOplus.candidateWindowRequestRate(selectedPicker) == 0;
                // COS17 default app correction must not override an explicit OEM
                // user app setting or an unknown picker source.
                if (eligible && AdaptivePolicy.cos17App90Target(selectedPkg, Config.effectiveRate()))
                  eligible = RatePickerAdapterOplus.explicitUserOverrideRate(p.thisObject, selectedPkg, mode) == 0
                      && (picked == 1 || picked == 3 || picked == rateId(Config.effectiveRate()));
                AdaptivePolicy.highPickerObserved(selectedPkg, eligible);
              }
              if (picked == 3 && Config.effectiveRate() > 120
                  && AdaptivePolicy.highAppRateAllowed(selectedPkg)
                  && !STOCK_LOW_RATE_PACKAGES.contains(selectedPkg)
                  && RatePickerAdapterOplus.candidateWindowRequestRate(selectedPicker) == 0
                  && mappedRate(Config.effectiveRate())) {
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
              if (Config.app(selectedPkg) && RatePickerAdapterOplus.candidateWindowRequestRate(selectedPicker) == 0) {
                p.args[0] = configuredRateId();
                return;
              }
              Object picker = fieldContinuing(p.thisObject, "mPickRefreshRateData");
              String pkg = RatePickerAdapterOplus.candidatePackage(picker);
              boolean specialRate = AdaptivePolicy.hasSpecialRateFor(pkg);
              if (pkg.isEmpty()
                  || (!specialRate && STOCK_LOW_RATE_PACKAGES.contains(pkg))
                  || (!specialRate
                      && RatePickerAdapterOplus.candidateWindowRequestRate(picker) != 0
                      && !("com.android.launcher".equals(pkg)
                          && RatePickerAdapterOplus.candidateWindowRequestRate(picker) == 3))
                  || (!specialRate && RatePickerAdapterOplus.explicitUserOverrideRate(p.thisObject, pkg, mode) != 0)) {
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

}
