package com.ltpoxcos;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Method;

/** Existing OPlus dynamic-frame protocol adapter, gated by exact inspected firmware. */
final class DynamicFrameAdapterOplus {
    static final boolean C86;
    private static final String FRAME_KEY = "frtc_specific_framerate";
    private static final boolean SUPPORTED;
    // Exact CPH2747 COS17 build inspected in the tester's framework/launcher files.
    private static final boolean COS17_SUPPORTED_BUILD = FirmwareCompatibility.cos17Cph2747();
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
    static boolean supportedRate(int i) {
        return i == 60 || i == 90 || i == 120 || i == 165;
    }

    DynamicFrameAdapterOplus() {
    }

    static {
        C86 = FirmwareCompatibility.c86(Build.MODEL, Build.DISPLAY,
            Build.VERSION.SDK_INT, Build.VERSION.INCREMENTAL);
        SUPPORTED = FirmwareCompatibility.dynamicFrameSupported(Build.MODEL, Build.DISPLAY,
            Build.VERSION.SDK_INT, Build.VERSION.INCREMENTAL);
        binding = "not-attempted";
        lastResult = "none";
    }

    static boolean supported() {
        return SUPPORTED;
    }

    // Only the newly inspected launcher build receives a new process-local hook.
    static void installCos17Launcher(ClassLoader classLoader) {
        if (COS17_SUPPORTED_BUILD && launcherInstalled.compareAndSet(false, true))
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
            if (z && COS17_SUPPORTED_BUILD) {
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
            if (XposedBridge.hookMethod(declaredMethod, new XC_MethodHook() { // from class: com.ltpoxcos.DynamicFrameAdapterOplus.1
                @Override // com.ltpoxcos.xp.XC_MethodHook
                protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    if (SystemClock.elapsedRealtime() < DynamicFrameAdapterOplus.retryAfter) {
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
                                        int iUnlockTarget = !z && DynamicFrameAdapterOplus.C86 ? AdaptivePolicy.unlockTarget() : 0;
                                        if (iUnlockTarget <= 0 || (iIntValue != DynamicFrameAdapterOplus.SWITCH && iIntValue != DynamicFrameAdapterOplus.UNLOCK)) {
                                            z2 = false;
                                        }
                                        if (Config.animationEnabled() || z2) {
                                            Bundle bundle = (Bundle) methodHookParam.args[4];
                                            Object obj = methodHookParam.args[0];
                                            if (z) {
                                                if (!(obj instanceof Class) || (launcherCaller != null ? obj != launcherCaller : !"lf".equals(((Class) obj).getName())) || bundle != null) {
                                                    return;
                                                }
                                                if (iIntValue != DynamicFrameAdapterOplus.SWITCH && iIntValue != DynamicFrameAdapterOplus.UNLOCK) {
                                                    return;
                                                }
                                                if (!z2) {
                                                    iUnlockTarget = COS17_SUPPORTED_BUILD ? DynamicFrameAdapterOplus.cos17LauncherTarget(iIntValue) : DynamicFrameAdapterOplus.launcherTarget(iIntValue);
                                                }
                                            } else {
                                                if (obj != null && "com.android.server.wm.OplusRefreshRatePolicyImpl".equals(obj.getClass().getName())) {
                                                    iUnlockTarget = DynamicFrameAdapterOplus.systemTarget(iIntValue, bundle == null ? 0 : bundle.getInt(DynamicFrameAdapterOplus.FRAME_KEY, 0));
                                                    if (iUnlockTarget <= 0) {
                                                        return;
                                                    }
                                                } else { return; }
                                            }
                                            if (DynamicFrameAdapterOplus.supportedRate(iUnlockTarget)) {
                                                if (bundle == null || bundle.getInt(DynamicFrameAdapterOplus.FRAME_KEY, 0) != iUnlockTarget) {
                                                    Bundle bundle2 = bundle == null ? new Bundle() : new Bundle(bundle);
                                                    bundle2.putInt(DynamicFrameAdapterOplus.FRAME_KEY, iUnlockTarget);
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
                        DynamicFrameAdapterOplus.retryAfter = SystemClock.elapsedRealtime() + 5000;
                        DynamicFrameAdapterOplus.reportBinding(z, "callback-error:" + e.getClass().getSimpleName());
                    }
                }

                @Override // com.ltpoxcos.xp.XC_MethodHook
                protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                    String str;
                    try {
                        if (methodHookParam.getExtra() instanceof Integer) {
                            int iIntValue = ((Integer) methodHookParam.getExtra()).intValue();
                            if (methodHookParam.getThrowable() != null) {
                                str = "error";
                            } else {
                                str = Boolean.TRUE.equals(methodHookParam.getResult()) ? "accepted" : "rejected";
                            }
                            if (DynamicFrameAdapterOplus.lastTarget == iIntValue && DynamicFrameAdapterOplus.lastResult.equals(str)) {
                                return;
                            }
                            DynamicFrameAdapterOplus.lastTarget = iIntValue;
                            DynamicFrameAdapterOplus.lastResult = str;
                            if (!z) {
                                AdaptivePolicy.animationVoteChanged();
                                return;
                            }
                            if (!COS17_SUPPORTED_BUILD || !"accepted".equals(str))
                                XposedBridge.log("launcher dynamic frame " + iIntValue + "Hz: " + str);
                        }
                    } catch (LinkageError | RuntimeException e) {
                        DynamicFrameAdapterOplus.retryAfter = SystemClock.elapsedRealtime() + 5000;
                        DynamicFrameAdapterOplus.reportBinding(z, "callback-error:" + e.getClass().getSimpleName());
                    }
                }
            }) == null) {
                reportBinding(z, "hook-failed");
                return;
            }
            reportBinding(z, XposedBridge.deoptimize(declaredMethod) ? "bound:deoptimized" : "bound:deopt-failed");
            if (z && C86) {
                HomeReturnAdapterC86.install(classLoader, cls2);
            }
        } catch (LinkageError | ReflectiveOperationException | RuntimeException e) {
            reportBinding(z, "adapter-error:" + e.getClass().getSimpleName());
        }
    }

    static int systemTarget(int scene, int requested) {
        // Only rewrite an existing native switch request; leave unlock and releases untouched.
        if (scene == SWITCH && requested == 120)
            return AnimationPolicy.nativeSwitchTarget(COS17_SUPPORTED_BUILD);
        return 0;
    }

    static int cos17LauncherTarget(int scene) {
        if (scene != SWITCH && scene != UNLOCK) return 0;
        return DynamicFramePolicy.limitLauncherTargetCos17(
            launcherTarget(scene), scene == SWITCH, scene == UNLOCK);
    }

    static int launcherTarget(int i) {
        Context context = Config.context();
        if (context == null) {
            return 0;
        }
        try {
            return DynamicFramePolicy.launcherTarget(context, C86, i == UNLOCK);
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
        } else {
            binding = str;
            Hook.recordBinding("animation.dynamic-frame", str);
        }
    }

    static String status() {
        return "binding:" + binding + ",lastTarget:" + String.valueOf(lastTarget > 0 ? Integer.valueOf(lastTarget) : "none") + ",result:" + lastResult + ",requests:" + requests.get() + ",switches:" + switches.get() + ",lastSwitch:" + lastSwitch;
    }
}
