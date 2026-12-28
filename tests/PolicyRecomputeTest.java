package com.ltpoxcos;

import android.content.Context;
import com.android.server.display.mode.DisplayModeDirector;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Test all comparison fields and exercise the real recompute notification guard. */
public final class PolicyRecomputeTest {
  private static int checks;

  private static void yes(boolean condition, String detail) {
    checks++;
    if (!condition) throw new AssertionError(detail);
  }

  private static Field policyField(String name) throws Exception {
    Field f = AdaptivePolicy.class.getDeclaredField(name);
    f.setAccessible(true);
    return f;
  }

  private static long count(String name) throws Exception {
    return policyField(name).getLong(null);
  }

  private static void keyFields() throws Exception {
    AdaptivePolicy.PolicyState a = new AdaptivePolicy.PolicyState();
    AdaptivePolicy.PolicyState b = new AdaptivePolicy.PolicyState();
    a.pkg = new String("com.example.app");
    b.pkg = new String("com.example.app");
    a.panel = b.panel = WakeGate.PanelState.ON;
    yes(a.sameAs(b), "package is compared by content, not identity");
    for (Field f : AdaptivePolicy.PolicyState.class.getDeclaredFields()) {
      Object previous = f.get(b);
      if (f.getType() == boolean.class) f.setBoolean(b, !f.getBoolean(b));
      else if (f.getType() == int.class) f.setInt(b, f.getInt(b) + 1);
      else if (f.getType() == String.class) f.set(b, "com.example.other");
      else if (f.getType() == WakeGate.PanelState.class) f.set(b, WakeGate.PanelState.DOZE);
      else throw new AssertionError("untested key field " + f.getName());
      yes(!a.sameAs(b) && !b.sameAs(a), "changed field " + f.getName());
      f.set(b, previous);
      yes(a.sameAs(b), "restored field " + f.getName());
    }
  }

  public static void main(String[] args) throws Exception {
    keyFields();
    Config.flags.put("ime", false);
    Config.flags.put("video", false);
    Config.flags.put("shade_open", false);
    Config.hz = 120;
    Config.shadeHz = 0;
    AdaptivePolicy.install(PolicyRecomputeTest.class.getClassLoader());
    DisplayModeDirector director = new DisplayModeDirector();
    policyField("context").set(null, new Context());
    policyField("director").set(null, director);
    policyField("ready").setBoolean(null, true);
    Method recompute = AdaptivePolicy.class.getDeclaredMethod("recompute");
    recompute.setAccessible(true);
    recompute.invoke(null);
    yes(policyField("cap").getInt(null) == 120, "initial cap");
    yes(director.notifyCount == 1, "initial policy applied");
    Object applied = policyField("appliedAppPolicy").get(null);
    Object next = policyField("nextAppPolicy").get(null);
    long runs = count("recomputeRuns"), unchanged = count("recomputeUnchanged");
    long changed = count("policyChanges");
    long statusChecks = count("rateStatusChecks"), statusSkips = count("rateStatusSkips");
    long statusPublishes = count("rateStatusPublishes");
    Object scratchKey = policyField("RATE_STATUS_KEY").get(null);
    Object pendingKey = policyField("pendingRateStatus").get(null);
    for (int i = 0; i < 50; i++) recompute.invoke(null);
    yes(count("rateStatusChecks") - statusChecks == 50, "all diagnostic checks retained");
    yes(count("rateStatusSkips") - statusSkips == 50
        && count("rateStatusPublishes") == statusPublishes, "stable keys skip publication");
    yes(policyField("RATE_STATUS_KEY").get(null) == scratchKey
        && policyField("pendingRateStatus").get(null) == pendingKey,
        "reuse mutable comparison key without replacing immutable publication key");
    yes(count("recomputeRuns") - runs == 50, "all lifecycle calculations still run");
    yes(count("recomputeUnchanged") - unchanged == 50, "unchanged policies counted");
    yes(count("policyChanges") == changed && director.notifyCount == 1,
        "unchanged policies do not notify native director");
    yes(policyField("appliedAppPolicy").get(null) == applied
        && policyField("nextAppPolicy").get(null) == next, "records reused on stable policy");

    Config.shadeHz = 90;
    recompute.invoke(null);
    yes(policyField("cap").getInt(null) == 120 && director.notifyCount == 2,
        "changed policy with unchanged cap still notifies");
    yes(policyField("appliedAppPolicy").get(null) == next
        && policyField("nextAppPolicy").get(null) == applied, "records swap without allocating");
    recompute.invoke(null);
    yes(director.notifyCount == 2, "new stable policy not notified again");

    Config.flags.put("shade_open", true);
    recompute.invoke(null);
    yes(policyField("cap").getInt(null) == 90 && director.notifyCount == 3, "shade ceiling applied");
    Config.flags.put("shade_open", false);
    recompute.invoke(null);
    yes(policyField("cap").getInt(null) == 120 && director.notifyCount == 4, "default restored");
    policyField("cap").setInt(null, -1);
    recompute.invoke(null);
    yes(director.notifyCount == 5 && policyField("cap").getInt(null) == 120,
        "forced configuration reapply preserved");
    yes(count("recomputeRuns") == count("recomputeUnchanged") + count("policyChanges"),
        "diagnostic counters partition completed passes");
    yes(count("rateStatusChecks") == count("rateStatusSkips") + count("rateStatusPublishes"),
        "diagnostic checks partition into skips and publication requests");
    String camera = android.app.AppOpsManager.OPSTR_CAMERA;
    String owner = "com.example.camera";
    yes(!AdaptivePolicy.cameraInUse(owner), "no active camera owner");
    AdaptivePolicy.onCameraOpActiveChanged(camera, 1000, "other." + owner, true);
    yes(!AdaptivePolicy.cameraInUse(owner), "suffix of another package is not its owner");
    AdaptivePolicy.onCameraOpActiveChanged(camera, 1001, owner, true);
    AdaptivePolicy.onCameraOpActiveChanged(camera, 1002, owner, true);
    yes(AdaptivePolicy.cameraInUse(owner), "exact owner detected");
    AdaptivePolicy.onCameraOpActiveChanged(camera, 1001, owner, false);
    yes(AdaptivePolicy.cameraInUse(owner), "second UID still using camera");
    AdaptivePolicy.onCameraOpActiveChanged(camera, 1002, owner, false);
    yes(!AdaptivePolicy.cameraInUse(owner), "no matching active owner after both stop");
    yes(!AdaptivePolicy.cameraInUse(null) && !AdaptivePolicy.cameraInUse(""),
        "null and empty packages rejected");
    android.os.Handler worker = (android.os.Handler) policyField("worker").get(null);
    worker.until(android.os.SystemClock.now);
    Method sources = AdaptivePolicy.class.getDeclaredMethod("recomputeSourceCounts", boolean.class);
    sources.setAccessible(true);
    String breakdown = (String) sources.invoke(null, false);
    yes(breakdown.contains("camera=5;"), "all camera callback passes attributed");
    yes(breakdown.endsWith("direct=" + (runs + 55)), "direct calls independently attributed");
    System.out.println("PASS " + checks + " typed policy equality / record reuse / native notification assertions");
  }
}
