package com.ltpoxcos;

/** Delay the opening cap; debounce brief hidden samples after activation. */
final class ImeLatch {
  static final long SHOW_DELAY_MS = 300, HIDE_GRACE_MS = 100, SCROLL_GRACE_MS = 500;
  private boolean shown;
  private long showAt = -1, hideAt = -1, scrollUntil = -1;

  synchronized boolean observe(boolean visible, long now) {
    value(now);
    if (visible) {
      hideAt = -1;
      if (!shown && showAt < 0) showAt = now + SHOW_DELAY_MS;
    } else if (!shown) {
      showAt = -1;
    } else if (hideAt < 0) hideAt = now + HIDE_GRACE_MS;
    return value(now);
  }

  synchronized boolean value(long now) {
    if (showAt >= 0 && now >= showAt) {
      shown = true;
      showAt = -1;
    }
    if (hideAt >= 0 && now >= hideAt) {
      shown = false;
      hideAt = -1;
      scrollUntil = -1;
    }
    if (scrollUntil >= 0 && now >= scrollUntil) scrollUntil = -1;
    return shown;
  }

  synchronized boolean scrollInteraction(long now) {
    value(now);
    if (!shown) return false;
    scrollUntil = now + SCROLL_GRACE_MS;
    return true;
  }

  synchronized boolean scrolling(long now) {
    return value(now) && scrollUntil > now;
  }

  synchronized long deadline() {
    long deadline = showAt >= 0 ? showAt : hideAt;
    return scrollUntil >= 0 && (deadline < 0 || scrollUntil < deadline)
        ? scrollUntil
        : deadline;
  }

  synchronized void clear() {
    shown = false;
    showAt = hideAt = scrollUntil = -1;
  }
}
