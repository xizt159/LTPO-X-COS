package com.ltpoxcos;

import android.os.SystemClock;

/** Applies OnePlus's per-package refresh request only for an explicit fixed app profile. */
final class VendorAppRatePolicy {
  private static final AppRateAdapterOplus ADAPTER = new AppRateAdapterOplus();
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
    ADAPTER.install(loader);
  }

  static synchronized void update(String packageName, int rateId) {
    String nextPackage =
        rateId > 0 && AppProfiles.packageName(packageName) ? packageName : "";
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
      if (!ADAPTER.request(previous, 0)) {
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
    if (ADAPTER.request(nextPackage, nextRate)) {
      activePackage = nextPackage;
      activeRate = nextRate;
      state = "active";
      clearRetry();
      return;
    }
    if (nextPackage.equals(activePackage) && ADAPTER.request(nextPackage, 0)) {
      activePackage = "";
      activeRate = 0;
    }
    markFailure("request");
  }

  private static void clearRetry() {
    retryAt = 0;
    retryDelay = INITIAL_RETRY_MS;
    attempts = 0;
    exhausted = false;
  }

  private static void markFailure(String operation) {
    if (attempts >= MAX_ATTEMPTS) {
      state = operation + "-gave-up-after-" + attempts + "-" + ADAPTER.failure();
      retryAt = 0;
      exhausted = true;
      return;
    }
    state = operation + "-failed-" + ADAPTER.failure();
    scheduleRetry();
  }

  private static void scheduleRetry() {
    retryAt = SystemClock.elapsedRealtime() + retryDelay;
    retryDelay *= 2;
  }

  static synchronized long retryDelayMs() {
    return retryAt == 0 ? 0 : Math.max(0, retryAt - SystemClock.elapsedRealtime());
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
