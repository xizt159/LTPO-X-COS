package com.ltpoxcos;

/** Tracks a short handoff only after an observed fingerprint vote is released. */
final class OpTransition {
  private static final long RELEASE_WINDOW_MS = 240;
  private static final long HANDOFF_MS = 450;

  private boolean fingerprint;
  private boolean armed;
  private boolean protectedScene = true;
  private boolean observed;
  private long releaseDeadline;
  private long handoffDeadline;

  synchronized boolean observe(boolean known, boolean fod, boolean protectedVotes, boolean asleep,
      long now) {
    if (!known) {
      boolean changed = observed || fingerprint || armed || releaseDeadline != 0
          || handoffDeadline != 0;
      observed = false;
      fingerprint = false;
      armed = false;
      protectedScene = true;
      releaseDeadline = handoffDeadline = 0;
      return changed;
    }
    boolean changed = !observed || fingerprint != fod || protectedScene != (protectedVotes || fod);
    observed = true;
    protectedScene = protectedVotes || fod;
    if (fod && !fingerprint) {
      armed = asleep;
      releaseDeadline = handoffDeadline = 0;
    } else if (!fod && fingerprint) {
      releaseDeadline = armed ? now + RELEASE_WINDOW_MS : 0;
      armed = false;
    }
    fingerprint = fod;
    if (protectedScene) handoffDeadline = 0;
    return changed;
  }

  synchronized boolean active(boolean screenReady, long now) {
    if (protectedScene) return false;
    if (screenReady && releaseDeadline > 0 && now <= releaseDeadline) {
      releaseDeadline = 0;
      handoffDeadline = now + HANDOFF_MS;
    }
    if (!screenReady) handoffDeadline = 0;
    if (now > releaseDeadline) releaseDeadline = 0;
    return handoffDeadline > now;
  }

  synchronized long remaining(long now) {
    return Math.max(0, Math.max(releaseDeadline, handoffDeadline) - now);
  }

  synchronized boolean pending(long now) {
    return !protectedScene && releaseDeadline > now;
  }

  synchronized boolean isActive(long now) {
    return !protectedScene && handoffDeadline > now;
  }

  synchronized boolean unrestricted() {
    return !protectedScene;
  }

  synchronized String status(long now) {
    if (!observed) return "unknown";
    if (fingerprint) return "fingerprint";
    if (protectedScene) return "protected";
    if (handoffDeadline > now) return "handoff";
    if (releaseDeadline > now) return "pending";
    return "ready";
  }
}
