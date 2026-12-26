package com.ltpoxcos.idlepatch;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Integrated system_server hook; deliberately isolated from Test7 unlock-policy classes. */
public final class IdleReapplyEntry extends XposedModule {
    private static final String TAG = "LTPO-IdleReapply";
    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);

    @Override
    public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        if (param == null || param.getClassLoader() == null || !INSTALLED.compareAndSet(false, true)) return;
        try {
            Class<?> manager = Class.forName("com.oplus.vrr.OPlusExternalRefreshRateManager", false, param.getClassLoader());
            int found = 0;
            int hooked = 0;
            for (Method method : manager.getDeclaredMethods()) {
                if (!"notifyDisableOtiMode".equals(method.getName())) continue;
                Class<?>[] params = method.getParameterTypes();
                if (params.length != 1 || params[0] != boolean.class) continue;
                found++;
                method.setAccessible(true);
                XposedInterface.HookHandle handle = hook(method).intercept(new UnlockIdleHooker(this));
                if (handle != null) hooked++;
            }
            log(4, TAG, "notifyDisableOtiMode boolean hook " + hooked + "/" + found);
        } catch (Throwable t) {
            log(5, TAG, "system_server hook unavailable: " + t.getClass().getSimpleName());
        }
    }

    private static boolean reapply(Object manager) throws Exception {
        if (manager == null) return false;
        Field lockField = findField(manager.getClass(), "mStateLock");
        Method configure = findMethod(manager.getClass(), "handleTouchIdleConfig", boolean.class);
        lockField.setAccessible(true);
        configure.setAccessible(true);
        Object lock = lockField.get(manager);
        if (lock == null) return false;
        synchronized (lock) { configure.invoke(manager, false); }
        return true;
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try { return c.getDeclaredField(name); }
            catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(name);
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameters) throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try { return c.getDeclaredMethod(name, parameters); }
            catch (NoSuchMethodException ignored) {}
        }
        throw new NoSuchMethodException(name);
    }

    private static final class UnlockIdleHooker implements XposedInterface.Hooker {
        private final IdleReapplyEntry module;
        UnlockIdleHooker(IdleReapplyEntry module) { this.module = module; }
        @Override public Object intercept(XposedInterface.Chain chain) throws Throwable {
            Object result = chain.proceed(chain.getArgs().toArray());
            try {
                List<Object> args = chain.getArgs();
                if (args != null && args.size() == 1 && Boolean.FALSE.equals(args.get(0))) {
                    if (reapply(chain.getThisObject())) {
                        module.log(4, TAG, "native idle profile re-applied after OTI release");
                    }
                }
            } catch (Throwable t) {
                module.log(5, TAG, "reapply skipped: " + t.getClass().getSimpleName());
            }
            return result;
        }
    }
}
