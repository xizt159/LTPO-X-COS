package com.ltpoxcos;
import android.os.Handler;
import android.os.SystemClock;
public final class UnlockBoostTest {
  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }
  private static final class CountingHandler extends Handler {
    int removals;
    @Override public void removeCallbacks(Runnable r) {
      removals++;
      super.removeCallbacks(r);
    }
  }
  public static void main(String[] args) {
    CountingHandler h = new CountingHandler(); UnlockBoost b = new UnlockBoost();
    b.install(UnlockBoostTest.class.getClassLoader(), h, () -> {});
    SystemClock.now = 100; h.until(100);
    b.update(true,false,true,true,true);
    b.update(false,true,true,true,true);
    if (!b.active()) throw new AssertionError("unlock starts");
    h.until(1849); if (!b.active()) throw new AssertionError("early timeout");
    h.until(1850); if (b.active()) throw new AssertionError("watchdog");
    b.update(false,true,true,true,true); if (b.active()) throw new AssertionError("duplicate");
    b.reset(); b.update(true,false,true,true,true); b.update(false,false,true,true,true);
    if (!b.active()) throw new AssertionError("dismiss fallback");
    b.update(false,false,true,true,false); if (b.active()) throw new AssertionError("safety cancellation");
    b.reset();
    h.until(SystemClock.now);
    Config.ready = false;
    SystemClock.now = 2000;
    b.update(true,false,true,true,true);
    b.update(false,true,true,true,true);
    check(h.tasks.firstKey() == 2050, "initial config retry");
    for (int i = 0; i < 30; i++) {
      SystemClock.now = 2001 + i;
      b.update(false,false,true,true,true);
    }
    check(h.tasks.size() == 1 && h.tasks.firstKey() == 2050
        && h.tasks.get(2050L).size() == 1, "focus does not postpone or duplicate retry");
    h.until(2050);
    check(h.tasks.firstKey() == 2100, "retry continues after focus burst");
    Config.ready = true;
    b.update(false,false,true,true,true);
    check(b.active() && !h.tasks.containsKey(2100L), "successful config readiness cancels obsolete retry");
    b.reset();
    check(h.tasks.keySet().stream().noneMatch(t -> t > SystemClock.now), "reset cancels timeout");
    h.until(SystemClock.now);
    Config.ready = false;
    b.update(true,false,true,true,true);
    b.update(false,true,true,true,true);
    check(!h.tasks.isEmpty(), "new retry armed");
    b.update(false,false,true,true,false);
    check(h.tasks.isEmpty() && !b.active(), "unsafe state cancels config retry");
    Config.ready = true;
    h.until(SystemClock.now + 100);
    check(!b.active(), "cancelled retry cannot start boost");
    int removals = h.removals;
    for (int i = 0; i < 20; i++) b.update(false,false,true,false,false);
    check(h.removals == removals && h.tasks.isEmpty(), "idle disabled evaluations do not scan queue");
    System.out.println("PASS 15 unlock lifecycle and retry coalescing assertions");
  }
}
