package com.ltpoxcos.xp;

import io.github.libxposed.api.XposedInterface;

/** 兼容层：把旧 XposedBridge.hook* 接到 libxposed 的 hook().intercept() 上。 */
public final class XposedBridge {
  private static volatile XposedInterface sModule;
  private static volatile ClassLoader sClassLoader;
  private static final java.util.Set<String> LOGGED_HOOK_FAILURES =
      java.util.concurrent.ConcurrentHashMap.newKeySet();

  public static void init(XposedInterface module, ClassLoader cl) {
    sModule = module;
    sClassLoader = cl;
  }

  public static boolean deoptimize(java.lang.reflect.Method method) {
    try {
      return sModule != null && sModule.deoptimize(method);
    } catch (Throwable ignored) {
      return false;
    }
  }

  public static ClassLoader getClassLoader() {
    return sClassLoader;
  }

  public static void log(String msg) {
    XposedInterface m = sModule;
    if (m != null) m.log(4, "LTPO-X-COS", msg);
  }

  public static void hookAllMethods(Class<?> clazz, String methodName, XC_MethodHook callback) {
    hookAllMethodsStatus(clazz, methodName, callback);
  }

  public static String hookAllMethodsStatus(
      Class<?> clazz, String methodName, XC_MethodHook callback) {
    if (clazz == null) return "not-found";
    Class<?> c = clazz;
    int matches = 0, installed = 0;
    while (c != null) {
      for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
        if (m.getName().equals(methodName)) {
          matches++;
          if (hookExecutable(m, callback) != null) installed++;
        }
      }
      c = c.getSuperclass();
    }
    return matches == 0
        ? "not-found"
        : installed == matches ? "bound:" + installed : "partial:" + installed + "/" + matches;
  }

  public static XC_MethodHook.Unhook hookMethod(
      java.lang.reflect.Method method, XC_MethodHook callback) {
    return hookExecutable(method, callback);
  }

  private static XC_MethodHook.Unhook hookExecutable(
      java.lang.reflect.Executable ex, final XC_MethodHook callback) {
    final XposedInterface m = sModule;
    if (m == null || ex == null) return null;
    try {
      ex.setAccessible(true);
      XposedInterface.HookHandle handle =
          m.hook(ex)
              .intercept(
                  new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                      XC_MethodHook.MethodHookParam p = new XC_MethodHook.MethodHookParam();
                      p.thisObject = chain.getThisObject();
                      p.args = chain.getArgs().toArray();
                      if (chain.getExecutable() instanceof java.lang.reflect.Method) {
                        p.method = (java.lang.reflect.Method) chain.getExecutable();
                      }
                      callback.beforeHookedMethod(p);
                      if (p.resultSet) return p.result;
                      try {
                        p.result = chain.proceed(p.args);
                      } catch (Throwable t) {
                        p.throwable = t;
                        try {
                          callback.afterHookedMethod(p);
                        } catch (Throwable ignored) {
                        }
                        throw t;
                      }
                      callback.afterHookedMethod(p);
                      return p.result;
                    }
                  });
      if (handle == null) {
        logHookFailure(ex, "hook-returned-null");
        return null;
      }
      return new XC_MethodHook.Unhook(handle);
    } catch (Throwable ignored) {
      logHookFailure(ex, ignored.getClass().getSimpleName());
      return null;
    }
  }

  private static void logHookFailure(java.lang.reflect.Executable executable, String reason) {
    String target = executable.getDeclaringClass().getName() + "#" + executable.getName();
    if (LOGGED_HOOK_FAILURES.add(target))
      log("hook binding failed " + target + ": " + reason);
  }

  private XposedBridge() {}
}
