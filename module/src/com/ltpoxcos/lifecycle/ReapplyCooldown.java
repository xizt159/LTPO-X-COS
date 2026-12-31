package com.ltpoxcos;

final class ReapplyCooldown {
  private static final long COOLDOWN_MS = 3000;
  private boolean pending;
  private long availableAt;

  boolean begin(long now) {
    if (pending || now < availableAt) return false;
    pending = true;
    return true;
  }

  void finish(long now, boolean requested) {
    pending = false;
    if (requested) availableAt = now + COOLDOWN_MS;
  }

  boolean available(long now) {
    return !pending && now >= availableAt;
  }

  long remaining(long now) {
    return Math.max(0, availableAt - now);
  }
}
