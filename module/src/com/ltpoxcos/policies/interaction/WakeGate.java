package com.ltpoxcos;

final class WakeGate {
  enum PanelState {
    OFF,
    DOZE,
    ON,
    OTHER
  }

  private boolean asleep;
  private boolean sawKeyguard;
  private long wakeUntil;
  private long unlockUntil;

  long remaining(long now) {
    return Math.max(0L, Math.max(wakeUntil, unlockUntil) - now);
  }

  boolean wantsLock(
      PanelState state, boolean interactive, boolean keyguard, long now, boolean userPresent) {
    if (state == PanelState.OTHER) {
      reset();
      return false;
    }
    if (!interactive) {
      reset();
      asleep = true;
      return state != PanelState.DOZE;
    }
    if (asleep) {
      wakeUntil = now + 900L;
      asleep = false;
    }
    if (keyguard) wakeUntil = 0L;

    boolean dismissed = sawKeyguard && !keyguard;
    if ((userPresent || dismissed) && remaining(now) == 0L) {
      unlockUntil = now + 900L;
      wakeUntil = 0L;
    }
    sawKeyguard = keyguard && remaining(now) == 0L;
    return state == PanelState.OFF || keyguard || remaining(now) > 0L;
  }

  void reset() {
    asleep = false;
    sawKeyguard = false;
    wakeUntil = 0L;
    unlockUntil = 0L;
  }
}
