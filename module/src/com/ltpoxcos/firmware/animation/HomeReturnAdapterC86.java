package com.ltpoxcos;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Existing C86 launcher workspace request/release adapter. */
final class HomeReturnAdapterC86 {
    private final Method request;
    private Object workspace;
    private final Object owner = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::finish;

    private HomeReturnAdapterC86(Method method) {
        this.request = method;
    }

    static void install(ClassLoader classLoader, Class<?> cls) {
        try {
            Class<?> cls2 = Class.forName("com.android.launcher3.OplusWorkspace", false, classLoader);
            Class<?> cls3 = Class.forName("com.oplus.dynamicframerate.DynamicFrameRateManager", false, classLoader);
            Method declaredMethod = cls2.getDeclaredMethod("moveToDefaultScreen", new Class[0]);
            Method declaredMethod2 = cls2.getDeclaredMethod("onPageEndTransition", new Class[0]);
            Method method = cls3.getMethod("setFrameRateNoContext", Object.class, cls, Integer.TYPE, Integer.TYPE, Bundle.class);
            if (method.getReturnType() == Boolean.TYPE && Modifier.isStatic(method.getModifiers())) {
                HomeReturnAdapterC86 homeReturn = new HomeReturnAdapterC86(method);
                if (XposedBridge.hookMethod(declaredMethod2, new XC_MethodHook() { // from class: com.ltpoxcos.HomeReturnAdapterC86.1
                    @Override // com.ltpoxcos.xp.XC_MethodHook
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                        if (homeReturn.workspace == methodHookParam.thisObject) {
                            homeReturn.finish();
                        }
                    }
                }) == null || XposedBridge.hookMethod(declaredMethod, new XC_MethodHook() { // from class: com.ltpoxcos.HomeReturnAdapterC86.2
                    @Override // com.ltpoxcos.xp.XC_MethodHook
                    protected void beforeHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                        homeReturn.begin(methodHookParam.thisObject);
                    }

                    @Override // com.ltpoxcos.xp.XC_MethodHook
                    protected void afterHookedMethod(XC_MethodHook.MethodHookParam methodHookParam) {
                        if (methodHookParam.getThrowable() != null) {
                            homeReturn.finish();
                        }
                    }
                }) == null) {
                    return;
                }
                XposedBridge.deoptimize(declaredMethod);
                XposedBridge.deoptimize(declaredMethod2);
            }
        } catch (Throwable unused) {
            XposedBridge.log("Home page return API unavailable");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void begin(Object obj) {
        try {
            if (this.workspace == null && Config.snapshotReady() && Config.on("refresh") && Config.animationEnabled()) {
                int iLauncherTarget = DynamicFrameAdapterOplus.launcherTarget(20201);
                if (DynamicFrameAdapterOplus.supportedRate(iLauncherTarget)) {
                    Bundle bundle = new Bundle();
                    bundle.putInt("frtc_specific_framerate", iLauncherTarget);
                    if (Boolean.TRUE.equals(this.request.invoke(null, this.owner, null, 20201, -1, bundle))) {
                        this.workspace = obj;
                        if (this.main.postDelayed(this.timeout, 850L)) {
                            return;
                        }
                        finish();
                    }
                }
            }
        } catch (Throwable unused) {
            finish();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void finish() {
        if (this.workspace == null) {
            return;
        }
        this.workspace = null;
        try {
            this.main.removeCallbacks(this.timeout);
            this.request.invoke(null, this.owner, null, 20201, -2, null);
        } catch (Throwable unused) {
            XposedBridge.log("Home page return request could not be released");
        }
    }
}
