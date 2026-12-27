package com.ltpoxcos;
import android.os.Handler;
import android.os.SystemClock;
public final class UnlockBoostTest {
  public static void main(String[] args) {
    Handler h = new Handler(); UnlockBoost b = new UnlockBoost();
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
    System.out.println("PASS 6 unlock lifecycle assertions");
  }
}
