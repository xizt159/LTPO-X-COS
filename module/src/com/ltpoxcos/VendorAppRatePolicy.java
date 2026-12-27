package com.ltpoxcos;

import android.os.SystemClock;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Applies OnePlus's per-package refresh request only for an explicit fixed app profile. */
final class VendorAppRatePolicy {
  private static final String SERVICE = "oplusscreenmode";
  private static final String INTERFACE = "com.oplus.screenmode.IOplusScreenMode";
  private static ClassLoader classLoader;
  private static Object service;
  private static Method request;
  private static String requestedPackage = "";
  private static int requestedRate;
  private static String activePackage = "";
  private static int activeRate;
  private static String state = "inactive";
  private static final int MAX_ATTEMPTS = 5;
  private static final long INITIAL_RETRY_MS = 1000;
  private static long retryAt;
  private static long retryDelay = INITIAL_RETRY_MS;
  private static int attempts;
  private static boolean exhausted;

  private VendorAppRatePolicy() {}

  static synchronized void install(ClassLoader loader) {
    classLoader = loader;
  }

  static synchronized void update(String packageName, int rateId) {
    String nextPackage =
        AppProfiles.packageName(packageName) && rateId > 0 ? packageName : "";
    int nextRate = nextPackage.isEmpty() ? 0 : rateId;
    boolean changed =
        !nextPackage.equals(requestedPackage) || nextRate != requestedRate;
    requestedPackage = nextPackage;
    requestedRate = nextRate;
    if (changed) clearRetry();

    if (nextPackage.equals(activePackage) && nextRate == activeRate) {
      state = nextPackage.isEmpty() ? "inactive" : "active";
      clearRetry();
      return;
    }
    if (exhausted) return;
    if (!changed && retryAt > SystemClock.elapsedRealtime()) return;
    attempts++;
    if (!activePackage.isEmpty() && !activePackage.equals(nextPackage)) {
      String previous = activePackage;
      if (!call(previous, 0)) {
        markFailure("release");
        return;
      }
      activePackage = "";
      activeRate = 0;
    }
    if (nextPackage.isEmpty()) {
      state = "inactive";
      clearRetry();
      return;
    }
    if (call(nextPackage, nextRate)) {
      activePackage = nextPackage;
      activeRate = nextRate;
      state = "active";
      clearRetry();
      return;
    }
    if (nextPackage.equals(activePackage) && call(nextPackage, 0)) {
      activePackage = "";
      activeRate = 0;
    }
    markFailure("request");
  }

  static synchronized void invalidate() {
    service = null;
    request = null;
    clearRetry();
    // Keep ownership so a subsequent update can release the previous package.
    activeRate = -1;
  }

  private static String failure = "none";

  private static void clearRetry() {
    retryAt = 0;
    retryDelay = INITIAL_RETRY_MS;
    attempts = 0;
    exhausted = false;
  }

  private static void markFailure(String operation) {
    if (attempts >= MAX_ATTEMPTS) {
      state = operation + "-gave-up-after-" + attempts + "-" + failure;
      retryAt = 0;
      exhausted = true;
      return;
    }
    state = operation + "-failed-" + failure;
    scheduleRetry();
  }

  private static void scheduleRetry() {
    retryAt = SystemClock.elapsedRealtime() + retryDelay;
    retryDelay *= 2;
  }

  static synchronized long retryDelayMs() {
    return retryAt == 0 ? 0 : Math.max(0, retryAt - SystemClock.elapsedRealtime());
  }

  private static boolean call(String packageName, int rateId) {
    try {
      Method method = requestMethod();
      Object target = service;
      Object result = method.invoke(target, packageName, Integer.valueOf(rateId));
      if (result instanceof Boolean) {
        if (!((Boolean) result)) failure = "refused";
        return (Boolean) result;
      }
      if (result instanceof Number) {
        boolean accepted = ((Number) result).intValue() != 0;
        if (!accepted) failure = "refused";
        return accepted;
      }
      if (method.getReturnType() == Void.TYPE) return true;
      failure = "unexpected-result";
      return false;
    } catch (Throwable error) {
      service = null;
      request = null;
      Throwable cause =
          error instanceof InvocationTargetException && error.getCause() != null
              ? error.getCause()
              : error;
      failure = cause.getClass().getSimpleName();
      return false;
    }
  }

  private static Method requestMethod() throws Exception {
    if (request != null && service != null) return request;
    if (classLoader == null) throw new IllegalStateException("not-installed");

    Class<?> manager = Class.forName("android.os.ServiceManager", false, classLoader);
    Method getService = manager.getDeclaredMethod("getService", String.class);
    getService.setAccessible(true);
    Object binder = getService.invoke(null, SERVICE);
    if (binder == null) throw new IllegalStateException("service-unavailable");

    Class<?> binderType = Class.forName("android.os.IBinder", false, classLoader);
    Class<?> stub =
        Class.forName(INTERFACE + "$Stub", false, classLoader);
    Method asInterface = stub.getDeclaredMethod("asInterface", binderType);
    asInterface.setAccessible(true);
    Object candidate = asInterface.invoke(null, binder);
    if (candidate == null) throw new IllegalStateException("interface-unavailable");

    for (Method method : candidate.getClass().getMethods()) {
      Class<?>[] parameters = method.getParameterTypes();
      if (method.getName().equals("requestGameRefreshRate")
          && parameters.length == 2
          && parameters[0] == String.class
          && (parameters[1] == Integer.TYPE || parameters[1] == Integer.class)
          && (method.getReturnType() == Boolean.TYPE
              || method.getReturnType() == Boolean.class
              || method.getReturnType() == Integer.TYPE
              || method.getReturnType() == Integer.class
              || method.getReturnType() == Void.TYPE)) {
        service = candidate;
        request = method;
        return method;
      }
    }
    throw new NoSuchMethodException("requestGameRefreshRate(String,int)");
  }

  static synchronized String status() {
    return activePackage.isEmpty()
        ? state
        : state + ":" + activePackage + "@" + activeRate;
  }

  static synchronized String diagnosticStatus() {
    if (activePackage.isEmpty()) return state;
    String active = "active (rate ID " + activeRate + ")";
    return "active".equals(state) ? active : state + "/" + active;
  }
}
