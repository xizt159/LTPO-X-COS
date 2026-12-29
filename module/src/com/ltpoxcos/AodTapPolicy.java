package com.ltpoxcos;

import android.content.Context;
import android.os.SystemClock;
import com.ltpoxcos.xp.*;

/** Native reveal path first; wake only an already-visible AOD, never dismiss keyguard. */
final class AodTapPolicy {
  static boolean block(Object owner, Object event) {
    if (!Config.aod("block_tap")) return false;
    Context c = AodAccess.context(owner);
    if (c == null || !AodAccess.asleep(c)) return false;
    int showing = AodAccess.showing(c);
    if (showing < 0) return traced(owner, showing, -1, "unknown-state", false);
    long time = SystemClock.uptimeMillis();
    try {
      Object stamp =
          event instanceof android.view.MotionEvent
              ? ((android.view.MotionEvent) event).getEventTime()
              : XposedHelpers.callMethod(event, "getTime");
      if (stamp instanceof Long && (Long) stamp > 0) {
        long value = (Long) stamp;
        if (Math.abs(time - value) < 5000) time = value;
        else if (Math.abs(System.currentTimeMillis() - value) < 5000)
          time -= System.currentTimeMillis() - value;
      }
    } catch (Throwable ignored) {
    }
    int action = AodTapSequence.tap(time, showing == 1);
    if (action == AodTapSequence.BLOCK) return traced(owner, showing, time, "block", true);
    if (action == AodTapSequence.REVEAL)
      return traced(owner, showing, time, "reveal", showing == 1);
    if (!AodAccess.pocketClear(c))
      return traced(owner, showing, time, "pocket-block", true);
    try {
      Object pm = c.getSystemService(Context.POWER_SERVICE);
      XposedHelpers.callMethod(
          pm, "wakeUp", SystemClock.uptimeMillis(), 4, "LTPO-X-COS:AOD_NEXT_TAP");
    } catch (Throwable ignored) {
      return traced(owner, showing, time, "wake-failed", false);
    }
    return traced(owner, showing, time, "wake", true);
  }

  /** Observe the separate keyguard double-tap path; never consume it or advance the sequence. */
  static void observeNativeDoubleTap(Object owner, android.view.MotionEvent event) {
    if (!Config.aod("block_tap")) return;
    Context c = AodAccess.context(owner);
    if (c == null || !AodAccess.asleep(c)) return;
    traced(owner, AodAccess.showing(c), event == null ? -1 : event.getEventTime(),
        "native-double-tap-observed", false);
  }

  private static boolean traced(
      Object owner, int showing, long eventTime, String decision, boolean consumed) {
    // Tap-driven only: no timers, provider writes, event coordinates, or interactive-screen logs.
    try {
      android.util.Log.i(
          "LTPO-X-COS",
          "aod-tap callback="
              + (owner == null ? "unknown" : owner.getClass().getName())
              + " showing=" + showing
              + " uptime=" + SystemClock.uptimeMillis()
              + " event=" + eventTime
              + " decision=" + decision
              + " consumed=" + consumed);
    } catch (RuntimeException ignored) {
      // Diagnostics must not change the original hook decision.
    }
    return consumed;
  }
}
