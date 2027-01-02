package com.ltpoxcos;

import android.os.Bundle;

/** Saved video preference and conservative cadence selection; no synthetic panel timings. */
final class VideoMode {
  static final String KEY = "video_mode";
  static final int SYSTEM = 0, BATTERY = 1, CINEMA = 2;

  static int valid(int mode) {
    return mode >= SYSTEM && mode <= CINEMA ? mode : SYSTEM;
  }

  static int mode(Bundle state) {
    return state.containsKey(KEY) ? valid(state.getInt(KEY, SYSTEM))
        : (!state.containsKey("video") || state.getBoolean("video")) ? BATTERY : SYSTEM;
  }

  static Bundle select(int mode) {
    Bundle b = new Bundle();
    b.putInt(KEY, valid(mode));
    return b;
  }

  static String label(int mode) {
    return mode == BATTERY ? "Battery" : mode == CINEMA ? "Cinema" : "System default";
  }

  private static final double[] CADENCES = {24, 25, 30, 48, 50, 60};

  // Counter-derived approximate cadence families, not exact fractional-rate detection.
  static double cadence(double fps) {
    for (double family : CADENCES)
      if (Math.abs(fps - family) <= 0.45) return family;
    return 0;
  }

  // Existing sample stream only: pool frame deltas by elapsed time, not an
  // arithmetic mean of rounded FPS samples. Keep 24 and 25 separate and
  // reject abrupt cadence changes rather than retaining stale evidence.
  static final class CadenceWindow {
    private static final int SIZE = 3;
    private static final long MIN_MS = 2000;
    private final long[] frames = new long[SIZE], times = new long[SIZE];
    private int count, next;
    private long generation = Long.MIN_VALUE, totalFrames, totalMs;

    void reset(long token) {
      generation = token;
      count = next = 0;
      totalFrames = totalMs = 0;
    }

    double add(long token, long frameDelta, long elapsedMs) {
      if (token != generation) reset(token);
      if (frameDelta <= 0 || elapsedMs < 300 || elapsedMs > 2500) {
        reset(token);
        return 0;
      }
      double instantaneous = frameDelta * 1000d / elapsedMs;
      if (instantaneous < 2 || instantaneous > 70) {
        reset(token);
        return 0;
      }
      if (count > 0 && Math.abs(instantaneous - fps()) > 2.0) reset(token);
      if (count == SIZE) {
        totalFrames -= frames[next];
        totalMs -= times[next];
      } else count++;
      frames[next] = frameDelta;
      times[next] = elapsedMs;
      totalFrames += frameDelta;
      totalMs += elapsedMs;
      next = (next + 1) % SIZE;
      if (!ready()) return 0;
      double family = cadence(fps());
      // Do not renew a stale family on an individually inconsistent interval.
      if (family <= 0 || Math.abs(instantaneous - family) > 1.25) return 0;
      return family;
    }

    // Three independently consistent intervals can confirm without waiting for
    // a fourth, overlapping aggregate. Ambiguous jitter still needs the old
    // two-window confirmation. Never shortcut a conflicting cadence family.
    boolean consistent(double family) {
      if (!ready() || family <= 0) return false;
      for (int i = 0; i < count; i++) {
        double interval = frames[i] * 1000d / times[i];
        double individual = cadence(interval);
        if (Math.abs(interval - family) > 1.25
            || (individual > 0 && individual != family)) return false;
      }
      return true;
    }

    boolean ready() { return count == SIZE && totalMs >= MIN_MS; }
    double fps() { return totalMs > 0 ? totalFrames * 1000d / totalMs : -1; }
    String status(double family) {
      return "samples:" + count + ",durationMs:" + totalMs
          + ",fps:" + Math.round(fps() * 100d) / 100d + ",family:" + family;
    }
  }

  static boolean matches(float hz, double cadence) {
    if (cadence <= 0 || !Float.isFinite(hz)) return false;
    long multiple = Math.round(hz / cadence);
    return multiple >= 1 && Math.abs(hz - multiple * cadence) <= 0.2;
  }
}
