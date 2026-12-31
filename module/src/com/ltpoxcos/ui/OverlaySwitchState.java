package com.ltpoxcos;

/** Main-thread state for the asynchronous, root-backed refresh-rate overlay switch. */
final class OverlaySwitchState {
  private boolean read, known, enabled, reading, writing, requested;
  private long revision;

  boolean needsRead() { return !read && !reading && !writing; }
  boolean visible() { return known || read || writing; }
  boolean checked() { return writing ? requested : enabled; }
  boolean interactive() { return read && !reading && !writing; }

  /** Separate presentation timing: the actual read/write state is never delayed. */
  static final class Presentation {
    private static final long MIN_PENDING_MS = 300L;
    private long pendingSince = -1;

    /** -1 while waiting for the query, >0 while settling, 0 to show the switch. */
    long remaining(boolean ready, long now) {
      if (!ready) {
        if (pendingSince < 0) pendingSince = now;
        return -1;
      }
      if (pendingSince < 0) return 0;
      long remaining = Math.max(0, MIN_PENDING_MS - (now - pendingSince));
      if (remaining == 0) reset();
      return remaining;
    }

    void reset() { pendingSince = -1; }
  }

  void invalidate() {
    read = false;
    revision++;
  }

  long beginRead() {
    reading = true;
    return revision;
  }

  boolean finishRead(long ticket, Boolean actual) {
    reading = false;
    if (ticket != revision) return false;
    if (actual != null) {
      known = true;
      enabled = actual;
    }
    // Preserve the existing failure/retry behavior if the root query was rejected.
    read = true;
    return true;
  }

  long beginWrite(boolean desired) {
    writing = true;
    requested = desired;
    return revision;
  }

  boolean finishWrite(long ticket, boolean success) {
    writing = false;
    if (ticket != revision) return false;
    if (success) {
      known = true;
      enabled = requested;
    }
    read = true;
    return true;
  }
}
