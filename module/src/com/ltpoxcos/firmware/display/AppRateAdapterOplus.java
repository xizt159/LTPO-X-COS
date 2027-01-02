package com.ltpoxcos;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Existing OPlus app-rate Binder transport.
 * Invoked only under the owner's VendorAppRatePolicy monitor, no new retries.
 */
final class AppRateAdapterOplus {
  private static final String SERVICE = "oplusscreenmode";
  private static final String INTERFACE = "com.oplus.screenmode.IOplusScreenMode";
  private ClassLoader classLoader;
  private Object service;
  private Method request;
  private String failure = "none";

  void install(ClassLoader loader) {
    classLoader = loader;
  }

  String failure() {
    return failure;
  }

  boolean request(String packageName, int rateId) {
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

  private Method requestMethod() throws Exception {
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

}
