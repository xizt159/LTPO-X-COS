package com.ltpoxcos;

/** Main-thread state for the asynchronous, root-backed refresh-rate overlay switch. */
final class OverlaySwitchState {
  private boolean read, known, enabled, reading, writing, requested;
  private long revision;

  boolean needsRead() { return !read && !reading && !writing; }
  boolean visible() { return known || read || writing; }
  boolean checked() { return writing ? requested : enabled; }
  boolean interactive() { return read && !reading && !writing; }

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
