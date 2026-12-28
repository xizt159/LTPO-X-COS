package com.ltpoxcos;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.SystemClock;
import android.view.Display;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicLong;

/** Host integration regression: exercise real notification registration and worker queue. */
public final class StateRecomputeTest {
  private static int checks;

  private static Field field(String name) throws Exception {
    Field f = AdaptivePolicy.class.getDeclaredField(name);
    f.setAccessible(true);
    return f;
  }

  private static long count(String name) throws Exception {
    Object value = field(name).get(null);
    return value instanceof AtomicLong ? ((AtomicLong) value).get() : (Long) value;
  }

  private static void yes(boolean condition, String detail) {
    checks++;
    if (!condition) throw new AssertionError(detail);
  }

  private static final class TestContext extends Context {
    boolean invalidateDuringRead;
    @Override public Object getSystemService(String service) {
      if (invalidateDuringRead && POWER_SERVICE.equals(service)) {
        invalidateDuringRead = false;
        AdaptivePolicy.systemModeChanged();
      }
      return super.getSystemService(service);
    }
  }

  private static final class RejectOnceHandler extends Handler {
    boolean reject = true;
    @Override public boolean post(Runnable task) {
      if (reject) { reject = false; return false; }
      return super.post(task);
    }
  }

  public static void main(String[] args) throws Exception {
    Config.flags.put("ime", false);
    Config.flags.put("video", false);
    Config.flags.put("shade_open", false);
    Config.hz = 120;
    Config.shadeHz = 90;
    AdaptivePolicy.install(StateRecomputeTest.class.getClassLoader());
    TestContext context = new TestContext();
    field("context").set(null, context);
    Method init = AdaptivePolicy.class.getDeclaredMethod("initialize");
    init.setAccessible(true);
    init.invoke(null);
    Handler h = (Handler) field("worker").get(null);
    h.until(SystemClock.now);
    DisplayManager.DisplayListener display = DisplayManager.registeredListener;
    Runnable shade = Config.shadeListener;
    yes(display != null && shade != null, "notification registration");
    yes(field("cap").getInt(null) == 120, "initial rate");
    long requests = count("stateRecomputeRequests");
    long coalesced = count("stateRecomputeCoalesced");
    long runs = count("stateRecomputeRuns");
    display.onDisplayChanged(1);
    yes(count("stateRecomputeRequests") == requests, "ignore secondary display");

    for (int i = 0; i < 10; i++) {
      display.onDisplayChanged(Display.DEFAULT_DISPLAY);
      AdaptivePolicy.systemModeChanged();
      shade.run();
    }
    Config.flags.put("shade_open", true);
    yes(count("stateRecomputeRequests") - requests == 30, "all three sources counted");
    yes(count("stateRecomputeCoalesced") - coalesced == 29, "burst coalesced");
    yes(count("stateRecomputeRuns") == runs, "no synchronous policy work");
    h.until(SystemClock.now);
    yes(count("stateRecomputeRuns") - runs == 1, "one immediate pass, no timer");
    yes(field("cap").getInt(null) == 90, "latest fallback shade rate applied");

    Config.flags.put("shade_open", false);
    shade.run();
    context.invalidateDuringRead = true;
    runs = count("stateRecomputeRuns");
    h.until(SystemClock.now);
    yes(count("stateRecomputeRuns") - runs == 2, "invalidation during pass is not lost");
    yes(field("cap").getInt(null) == 120, "shade close restores default");

    RejectOnceHandler replacement = new RejectOnceHandler();
    field("worker").set(null, replacement);
    runs = count("stateRecomputeRuns");
    AdaptivePolicy.systemModeChanged();
    yes(replacement.tasks.isEmpty(), "mock rejected first post");
    AdaptivePolicy.systemModeChanged();
    replacement.until(SystemClock.now);
    yes(count("stateRecomputeRuns") - runs == 1, "failed post does not wedge queue");
    field("worker").set(null, h);

    System.out.println("PASS " + checks + " shared state invalidation / deadline-free coalescing assertions");
  }
}
