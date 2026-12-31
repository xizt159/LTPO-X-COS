package com.ltpoxcos;

/**
 * Hidden AOD: two taps reveal it. Visible AOD: a separate next tap wakes. Duplicate delivery of the
 * reveal event must not become that next tap.
 */
final class AodTapSequence {
  static final int BLOCK = 0, REVEAL = 1, WAKE = 2;
  private static final long DUPLICATE_MS = 70;
  // OxygenOS delivered two native click events 651 ms apart in the M4.1 device trace.
  private static final long DOUBLE_TAP_MS = 750;
  private static final long WAKE_GUARD_MS = 100;
  private static long first = -1, reveal = -10000, lastWake = -10000, lastEvent = -1;

  static synchronized int tap(long now, boolean visible) {
    // A delayed callback carrying an older event must not wake a newly revealed AOD.
    if (now < lastEvent) return BLOCK;
    lastEvent = now;
    if (now - lastWake < WAKE_GUARD_MS) return BLOCK;
    if (now - reveal >= 0 && now - reveal < DUPLICATE_MS) return REVEAL;
    if (visible) {
      first = -1;
      lastWake = now;
      return WAKE;
    }
    if (first >= 0 && now - first < DUPLICATE_MS) return BLOCK;
    if (first >= 0 && now - first <= DOUBLE_TAP_MS) {
      first = -1;
      reveal = now;
      return REVEAL;
    }
    first = now;
    return BLOCK;
  }

  static synchronized void clear() {
    first = -1;
    reveal = -10000;
    lastWake = -10000;
    lastEvent = -1;
  }
}
