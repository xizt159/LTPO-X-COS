package com.ltpoxcos;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Method;

/* JADX INFO: loaded from: classes.dex */
final class OpFrameRequest {
    static final boolean C86;
    private static final String FRAME_KEY = "frtc_specific_framerate";
    private static final boolean SUPPORTED;
    // Exact CPH2747 COS17 build inspected in the tester's framework/launcher files.
    private static final boolean COS17_TEST = cos17TestBuild(Build.MODEL, Build.DISPLAY, Build.VERSION.SDK_INT);
    private static final java.util.concurrent.atomic.AtomicBoolean launcherInstalled =
        new java.util.concurrent.atomic.AtomicBoolean();
    private static final int SWITCH = 20201;
    private static final int UNLOCK = 20202;
    private static volatile String binding;
    private static volatile String lastResult;
    private static volatile int lastTarget;
    private static final java.util.concurrent.atomic.AtomicLong requests = new java.util.concurrent.atomic.AtomicLong();
    private static volatile long retryAfter;
    private static final java.util.concurrent.atomic.AtomicLong switches = new java.util.concurrent.atomic.AtomicLong();
    private static volatile String lastSwitch = "none";
    // Temporary exact-build evidence only: naturally occurring system app-switch calls.
    private static final java.util.concurrent.atomic.AtomicLong nativeStarts = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong nativeHighAccepted = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong nativeEnds = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong nativeEndAccepted = new java.util.concurrent.atomic.AtomicLong();
    private static volatile long nativeLastHighMs = -1, nativeLastAcceptedEndMs = -1;
    private static volatile String nativeLastStart = "none", nativeLastEnd = "none";


    static boolean supportedRate(int i) {
        return i == 60 || i == 90 || i == 120 || i == 165;
    }

    OpFrameRequest() {
    }

    static {
        boolean z = true;
        boolean z2 = "CPH2745".equals(Build.MODEL) && Build.VERSION.SDK_INT == 37 && (supported(Build.MODEL, Build.DISPLAY, 37) || "B.R4T3.9e0c88_1d54cf4_1d4dd3d".equals(Build.VERSION.INCREMENTAL));
        C86 = z2;
        if (!z2 && !supported(Build.MODEL, Build.DISPLAY, Build.VERSION.SDK_INT)) {
            z = false;
        }
        SUPPORTED = z;
        binding = "not-attempted";
        lastResult = "none";
    }

    static boolean cos17TestBuild(String model, String display, int sdk) {
        return "CPH2747".equals(model) && sdk == 37
            && ("CPH2747_17.0.2.301".equals(display)
                || "CPH2747_17.0.2.301(EX01)".equals(display));
    }

    static boolean supported(String str, String str2, int i) {
        if (str2 == null) {
            return false;
        }
        if (cos17TestBuild(str, str2, i)) return true;
        if ("CPH2745".equals(str) && i == 37) {
            return buildMatches(str2, "CPH2745_17.0.2.301");
        }
        if ("CPH2747".equals(str) && i == 36) {
            return buildMatches(str2, "CPH2747_16.0.10.601");
        }
        return false;
    }

    private static boolean buildMatches(String str, String str2) {
        if (!str.equals(str2)) {
            if (!str.startsWith(str2 + "(")) {
                return false;
            }
        }
        return true;
    }

    static boolean supported() {
        return SUPPORTED;
    }

    // Only the newly inspected launcher build receives a new process-local hook.
    static void installCos17Launcher(ClassLoader classLoader) {
        if (COS17_TEST && launcherInstalled.compareAndSet(false, true))
            install(classLoader, true);
    }

    static void install(ClassLoader classLoader, final boolean z) {
        if (!supported()) {
            reportBinding(z, "unsupported-build");
            return;
        }
        try {
            Class<?> cls = Class.forName("com.oplus.dynamicframerate.DynamicFrameRateManagerImpl", false, classLoader);
            Class<?> cls2 = Class.forName("android.view.SurfaceControl$Transaction", false, classLoader);
            // Require the exact native launcher helper class and its void(int,int) entry.
            final Class<?> launcherCaller;
            if (z && COS17_TEST) {
                launcherCaller = Class.forName("lf", false, classLoader);
                Method helper = launcherCaller.getDeclaredMethod("a", int.class, int.class);
                if (helper.getReturnType() != void.class
                    || !java.lang.reflect.Modifier.isStatic(helper.getModifiers())) {
                    reportBinding(true, "launcher-helper-signature-mismatch");
                    return;
                }
            } else launcherCaller = null;
            Method declaredMethod = cls.getDeclaredMethod("setFrameRateNoContextInner", Object.class, cls2, Integer.TYPE, Integer.TYPE, Bundle.class);
            if (declaredMethod.getReturnType() != Boolean.TYPE) {
                reportBinding(z, "signature-mismatch");
                return;
            }
            if (XposedBridge.hookMethod(declaredMethod, new XC_MethodHook() { // from class: com.ltpoxcos.OpFrameRequest.1
                @Override // com.ltpoxcos.xp.XC_MethodHook
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (SystemClock.elapsedRealtime() < OpFrameRequest.retryAfter) {
                        return;
                    }
                    try {
                        if (Config.snapshotReady() && Config.on("refresh") && (z || AdaptivePolicy.coldAndUnrestricted()) && methodHookParam.args.length == 5) {
                            boolean z2 = true;
                            if (methodHookParam.args[1] == null) {
                                Integer num = -1;
                                if (num.equals(methodHookParam.args[3]) && (methodHookParam.args[2] instanceof Integer)) {
                                    if (methodHookParam.args[4] == null || (methodHookParam.args[4] instanceof Bundle)) {
                                        int iIntValue = ((Integer) methodHookParam.args[2]).intValue();
                                        if (!z && iIntValue == SWITCH) {
                                            switches.incrementAndGet();
                                            Bundle observed = (Bundle) methodHookParam.args[4];
                                            Object caller = methodHookParam.args[0];
                                            lastSwitch = (caller == null ? "null" : caller.getClass().getName())
                                                + ":rate=" + (observed == null ? 0 : observed.getInt(FRAME_KEY, 0));
                                            AdaptivePolicy.animationVoteChanged();
                                        }
                                        int iUnlockTarget = !z && OpFrameRequest.C86 ? AdaptivePolicy.unlockTarget() : 0;
                                        if (iUnlockTarget <= 0 || (iIntValue != OpFrameRequest.SWITCH && iIntValue != OpFrameRequest.UNLOCK)) {
                                            z2 = false;
                                        }
                                        if (Config.animationEnabled() || z2) {
                                            Bundle bundle = (Bundle) methodHookParam.args[4];
                                            Object obj = methodHookParam.args[0];
                                            if (z) {
                                                if (!(obj instanceof Class) || (launcherCaller != null ? obj != launcherCaller : !"lf".equals(((Class) obj).getName())) || bundle != null) {
                                                    return;
                                                }
                                                if (iIntValue != OpFrameRequest.SWITCH && iIntValue != OpFrameRequest.UNLOCK) {
                                                    return;
                                                }
                                                if (!z2) {
                                                    iUnlockTarget = COS17_TEST ? OpFrameRequest.cos17LauncherTarget(iIntValue) : OpFrameRequest.launcherTarget(iIntValue);
                                                }
                                            } else {
                                                if (obj != null && "com.android.server.wm.OplusRefreshRatePolicyImpl".equals(obj.getClass().getName())) {
                                                    iUnlockTarget = OpFrameRequest.systemTarget(iIntValue, bundle == null ? 0 : bundle.getInt(OpFrameRequest.FRAME_KEY, 0));
                                                    if (iUnlockTarget <= 0) {
                                                        return;
                                                    }
                                                } else { return; }
                                            }
                                            if (OpFrameRequest.supportedRate(iUnlockTarget)) {
                                                if (bundle == null || bundle.getInt(OpFrameRequest.FRAME_KEY, 0) != iUnlockTarget) {
                                                    Bundle bundle2 = bundle == null ? new Bundle() : new Bundle(bundle);
                                                    bundle2.putInt(OpFrameRequest.FRAME_KEY, iUnlockTarget);
                                                    requests.incrementAndGet();
                                                    methodHookParam.setExtra(Integer.valueOf(iUnlockTarget));
                                                    methodHookParam.args[4] = bundle2;
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } catch (LinkageError | RuntimeException e) {
                        OpFrameRequest.retryAfter = SystemClock.elapsedRealtime() + 5000;
                        OpFrameRequest.reportBinding(z, "callback-error:" + e.getClass().getSimpleName());
                    }
                }

                @Override // com.ltpoxcos.xp.XC_MethodHook
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    // Observe the actual native return even when no bundle rewrite occurred.
                    // Keep this separate from policy error/retry handling.
                    if (COS17_TEST && !z) observeNativeSwitch(methodHookParam);
                    String str;
                    try {
                        if (methodHookParam.getExtra() instanceof Integer) {
                            int iIntValue = ((Integer) methodHookParam.getExtra()).intValue();
                            if (methodHookParam.getThrowable() != null) {
                                str = "error";
                            } else {
                                str = Boolean.TRUE.equals(methodHookParam.getResult()) ? "accepted" : "rejected";
                            }
                            if (OpFrameRequest.lastTarget == iIntValue && OpFrameRequest.lastResult.equals(str)) {
                                return;
                            }
                            OpFrameRequest.lastTarget = iIntValue;
                            OpFrameRequest.lastResult = str;
                            if (!z) {
                                AdaptivePolicy.animationVoteChanged();
                                return;
                            }
                            XposedBridge.log("launcher dynamic frame " + iIntValue + "Hz: " + str);
                            if (COS17_TEST) android.util.Log.i("LTPO-X-COS",
                                "COS17 launcher dynamic frame " + iIntValue + "Hz: " + str);
                        }
                    } catch (LinkageError | RuntimeException e) {
                        OpFrameRequest.retryAfter = SystemClock.elapsedRealtime() + 5000;
                        OpFrameRequest.reportBinding(z, "callback-error:" + e.getClass().getSimpleName());
                    }
                }
            }) == null) {
                reportBinding(z, "hook-failed");
                return;
            }
            reportBinding(z, XposedBridge.deoptimize(declaredMethod) ? "bound:deoptimized" : "bound:deopt-failed");
            if (z && C86) {
                HomeReturn.install(classLoader, cls2);
            }
        } catch (LinkageError | ReflectiveOperationException | RuntimeException e) {
            reportBinding(z, "adapter-error:" + e.getClass().getSimpleName());
        }
    }

    private static void observeNativeSwitch(XC_MethodHook.MethodHookParam p) {
        try {
            if (p.args.length != 5 || p.args[1] != null || p.args[0] == null
                || !"com.android.server.wm.OplusRefreshRatePolicyImpl".equals(p.args[0].getClass().getName())
                || !Integer.valueOf(SWITCH).equals(p.args[2])) return;
            boolean start = Integer.valueOf(-1).equals(p.args[3]);
            if (!start && !Integer.valueOf(-2).equals(p.args[3])) return;
            String result = p.getThrowable() != null ? "error"
                : Boolean.TRUE.equals(p.getResult()) ? "accepted" : "rejected";
            long now = SystemClock.elapsedRealtime();
            if (start) {
                nativeStarts.incrementAndGet();
                int rate = p.args[4] instanceof Bundle ? ((Bundle) p.args[4]).getInt(FRAME_KEY, 0) : 0;
                nativeLastStart = rate + "/" + result + "@" + now;
                if (rate == 165 && "accepted".equals(result)) {
                    nativeHighAccepted.incrementAndGet();
                    nativeLastHighMs = now;
                }
            } else {
                nativeEnds.incrementAndGet();
                nativeLastEnd = result + "@" + now;
                if ("accepted".equals(result)) {
                    nativeEndAccepted.incrementAndGet();
                    nativeLastAcceptedEndMs = now;
                }
            }
        } catch (LinkageError | RuntimeException ignored) {
            // Diagnostics must not change native results or policy retry behavior.
        }
    }

    static int systemTarget(int i, int i2) {
        // Only rewrite an existing native switch request; leave unlock and releases untouched.
        if (i == SWITCH && i2 == 120)
            return AnimationPolicy.nativeSwitchTarget(COS17_TEST);
        return 0;
    }

    // No synthetic requests, no locked-screen changes, and no new high-rate override for
    // workspace/unlock scene 20202. The system-server policy remains authoritative.
    static int cos17LauncherTarget(int scene) {
        if (scene != SWITCH && scene != UNLOCK) return 0;
        int target = launcherTarget(scene);
        if (scene == UNLOCK) {
            if (Config.unlockRate() <= 0) return 0;
            target = Math.min(target, Config.unlockRate());
            if (target > 120) return 0;
        }
        // Raising a launcher request is experimental: require an explicit 165 Hz launcher
        // selection, not just the default/app rate, and preserve explicit launcher app limits.
        if (target > 120) {
            if (scene != SWITCH || Config.launcherRate() != 165 || target != 165) return 0;
            AppProfiles.Rule rule = Config.profile("com.android.launcher");
            if (Config.fixed() || (rule != null && (rule.fixed()
                || (rule.explicit() && Config.profileRate("com.android.launcher") < target))))
                return 0;
        }
        return target;
    }

    static int launcherTarget(int i) {
        Context context = Config.context();
        if (context == null) {
            return 0;
        }
        try {
            PowerManager powerManager = (PowerManager) context.getSystemService("power");
            KeyguardManager keyguardManager = (KeyguardManager) context.getSystemService("keyguard");
            if (powerManager == null || keyguardManager == null || !powerManager.isInteractive() || ((keyguardManager.isKeyguardLocked() && !(C86 && i == UNLOCK)) || powerManager.isPowerSaveMode() || powerManager.getCurrentThermalStatus() != 0)) {
                return 0;
            }
            if (C86 && i == UNLOCK) {
                return Math.min(165, Config.rate());
            }
            int iAnimationRate = Config.animationRate();
            int iLauncherRate = Config.launcherRate();
            if (iLauncherRate > 0) {
                iAnimationRate = Math.min(iAnimationRate, iLauncherRate);
            } else {
                AppProfiles.Rule ruleProfile = Config.profile("com.android.launcher");
                if (ruleProfile != null && ruleProfile.explicit()) {
                    iAnimationRate = Math.min(iAnimationRate, ruleProfile.rate > 0 ? ruleProfile.rate : Config.rate());
                }
            }
            return (i != UNLOCK || Config.lockRate() <= 0) ? iAnimationRate : Math.min(iAnimationRate, Config.lockRate());
        } catch (LinkageError | RuntimeException e) {
            retryAfter = SystemClock.elapsedRealtime() + 5000;
            reportBinding(true, "guard-error:" + e.getClass().getSimpleName());
            return 0;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void reportBinding(boolean z, String str) {
        if (z) {
            XposedBridge.log("launcher dynamic frame hook: " + str);
            if (COS17_TEST) android.util.Log.i("LTPO-X-COS", "COS17 launcher dynamic frame hook: " + str);
        } else {
            binding = str;
            Hook.recordBinding("animation.dynamic-frame", str);
        }
    }

    static String status() {
        return "binding:" + binding + ",lastTarget:" + String.valueOf(lastTarget > 0 ? Integer.valueOf(lastTarget) : "none") + ",result:" + lastResult + ",requests:" + requests.get() + ",switches:" + switches.get() + ",lastSwitch:" + lastSwitch
            + (COS17_TEST ? ",nativeStarts:" + nativeStarts.get() + ",nativeHighAccepted:" + nativeHighAccepted.get()
                + ",nativeEnds:" + nativeEnds.get() + ",nativeEndAccepted:" + nativeEndAccepted.get()
                + ",nativeLastStart:" + nativeLastStart + ",nativeLastEnd:" + nativeLastEnd
                + ",nativeLastHighMs:" + nativeLastHighMs + ",nativeLastAcceptedEndMs:" + nativeLastAcceptedEndMs : "");
    }
}
