package com.ltpoxcos;

import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import com.ltpoxcos.xp.XposedBridge;
import com.android.server.display.mode.CombinedVote;
import com.android.server.display.mode.RateVote;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class OpFrameRequestTest {
  public static class FingerprintCore extends com.android.server.wm.OplusRefreshRateCore {
    public android.util.SparseArray<Vote> mVotes = new android.util.SparseArray<>();
    public boolean mFreezing;
    public boolean fail;

    @Override
    public void updateVoteLocked(int priority, Vote value) {
      if (fail) throw new IllegalStateException("vote update failed");
      if (value == null) mVotes.remove(priority);
      else mVotes.put(priority, value);
    }
  }

  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  private static void set(String name, Object value) throws Exception {
    Field field = AdaptivePolicy.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(null, value);
  }

  private static Object get(String name) throws Exception {
    Field field = AdaptivePolicy.class.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(null);
  }

  private static boolean hasRate(Object value, float min, float max) {
    if (value instanceof RateVote) {
      RateVote rate = (RateVote) value;
      return Math.abs(rate.min - min) < 0.001f && Math.abs(rate.max - max) < 0.001f;
    }
    if (value instanceof CombinedVote)
      for (Object vote : ((CombinedVote) value).mVotes)
        if (hasRate(vote, min, max)) return true;
    return false;
  }

  public static void main(String[] args) throws Exception {
    Build.MODEL = args[0];
    Build.DISPLAY = args[1];
    Build.VERSION.SDK_INT = Integer.parseInt(args[2]);
    check(OpFrameRequest.supported());
    check(OpFrameRequest.supported("CPH2745", "CPH2745_17.0.2.301(EX01)", 37));
    check(!OpFrameRequest.supported("CPH2747", "CPH2747_16.0.10.602(EX01)", 36));
    check(!OpFrameRequest.supported("CPH2745", "CPH2745_17.0.2.301evil", 37));
    check(!OpFrameRequest.supportedRate(144));

    set("context", new android.content.Context());
    set("ready", true);
    set("interactive", true);
    set("panelState", WakeGate.PanelState.ON);
    set("keyguardStatus", "unlocked");
    Field transitionField = AdaptivePolicy.class.getDeclaredField("OP_TRANSITION");
    transitionField.setAccessible(true);
    OpTransition state = (OpTransition) transitionField.get(null);
    state.observe(true, false, false, false, 0);
    Config.animationHz = 165;
    Config.hz = 165;
    ClassLoader cl = OpFrameRequestTest.class.getClassLoader();
    OpFrameRequest.install(cl, false);
    com.oplus.dynamicframerate.DynamicFrameRateManagerImpl manager =
        new com.oplus.dynamicframerate.DynamicFrameRateManagerImpl();
    Method request = manager.getClass().getDeclaredMethod("setFrameRateNoContextInner",
        Object.class, android.view.SurfaceControl.Transaction.class, int.class, int.class,
        Bundle.class);
    Object source = new com.android.server.wm.OplusRefreshRatePolicyImpl();
    Bundle original = new Bundle();
    original.putInt("frtc_specific_framerate", 120);
    XposedBridge.call(request, manager, source, null, 20201, -1, original);
    check(manager.bundle != original && manager.bundle.getInt("frtc_specific_framerate", 0) == 165);
    check(original.getInt("frtc_specific_framerate", 0) == 120);
    check(OpFrameRequest.status().contains("result:accepted"));
    manager.accept = false;
    XposedBridge.call(request, manager, source, null, 20201, -1, original);
    check(OpFrameRequest.status().contains("result:rejected"));
    manager.accept = true;
    state.observe(true, true, false, true, 1);
    XposedBridge.call(request, manager, source, null, 20201, -1, original);
    check(manager.bundle == original);
    state.observe(true, false, false, false, 2);
    PowerManager.thermal = 1;
    XposedBridge.call(request, manager, source, null, 20201, -1, original);
    check(manager.bundle == original);
    PowerManager.thermal = 0;
    PowerManager.saver = true;
    XposedBridge.call(request, manager, source, null, 20201, -1, original);
    check(manager.bundle == original);
    PowerManager.saver = false;
    XposedBridge.call(request, manager, source, new android.view.SurfaceControl.Transaction(),
        20201, -1, original);
    check(manager.bundle == original);
    Config.snapshot = false;
    XposedBridge.call(request, manager, source, null, 20201, -1, original);
    check(manager.bundle == original);
    Config.snapshot = true;

    OpFrameRequest.install(cl, true);
    Class<?> launcher = Class.forName("lf");
    Config.launcherHz = 90;
    XposedBridge.call(request, manager, launcher, null, 20201, -1, null);
    check(manager.bundle != null && manager.bundle.getInt("frtc_specific_framerate", 0) == 90);
    android.app.KeyguardManager.locked = true;
    XposedBridge.call(request, manager, launcher, null, 20202, -1, null);
    check(manager.bundle == null);
    android.app.KeyguardManager.locked = false;
    Config.lockHz = 60;
    XposedBridge.call(request, manager, launcher, null, 20202, -1, null);
    check(manager.bundle != null && manager.bundle.getInt("frtc_specific_framerate", 0) == 60);
    Config.animationHz = 144;
    Config.launcherHz = 0;
    XposedBridge.call(request, manager, launcher, null, 20201, -1, null);
    check(manager.bundle == null);

    set("worker", new android.os.Handler());
    AnimationPolicy.install(cl);
    FingerprintCore core = new FingerprintCore();
    Method update = com.android.server.wm.OplusRefreshRateCore.class.getDeclaredMethod(
        "updateVoteLocked", int.class, com.android.server.wm.OplusRefreshRateCore.Vote.class);
    set("interactive", false);
    set("panelState", WakeGate.PanelState.OFF);
    android.os.SystemClock.now = 500;
    XposedBridge.call(update, core, 130, new com.android.server.wm.OplusRefreshRateCore.Vote(120));
    check(state.status(500).equals("fingerprint"));
    android.os.SystemClock.now = 510;
    XposedBridge.call(update, core, 130, null);
    check(state.status(510).equals("pending"));
    check(state.active(true, 520));
    XposedBridge.call(update, core, 121, new com.android.server.wm.OplusRefreshRateCore.Vote(120));
    check(state.status(520).equals("protected") && !state.active(true, 520));

    AdaptivePolicy.install(cl);
    com.android.server.display.mode.DisplayModeDirector director =
        new com.android.server.display.mode.DisplayModeDirector();
    set("director", director);
    set("ready", true);
    set("interactive", true);
    set("panelState", WakeGate.PanelState.ON);
    set("keyguardStatus", "unlocked");
    set("cap", 120);
    set("specialRateActive", true);
    set("handoffRate", 90);
    Config.flags.put("disable_ltpo", true);
    Config.animationHz = 90;
    android.os.SystemClock.now = 1000;
    state.observe(true, true, false, true, 990);
    state.observe(true, false, false, false, 995);
    check(state.active(true, 1000));
    Object thermalVote = new Object(), fingerprintVote = new Object();
    director.mVotesStorage.votes.put(21, thermalVote);
    director.mVotesStorage.votes.put(24, fingerprintVote);
    Method votes = director.mVotesStorage.getClass().getDeclaredMethod("getVotes", int.class);
    android.util.SparseArray<?> copy =
        (android.util.SparseArray<?>) XposedBridge.call(votes, director.mVotesStorage, 0);
    check(copy.get(21) == thermalVote && copy.get(24) == fingerprintVote);
    check(hasRate(copy.get(10), 89.99f, 90.01f));
    check(!hasRate(copy.get(10), 165f, 165.01f));
    state.observe(true, false, true, false, 1001);
    copy = (android.util.SparseArray<?>) XposedBridge.call(votes, director.mVotesStorage, 0);
    check(copy.get(21) == thermalVote && copy.get(24) == fingerprintVote);
    check(!hasRate(copy.get(10), 89.99f, 90.01f));

    state.observe(true, false, false, false, 1100);
    core.fail = true;
    try {
      XposedBridge.call(update, core, 130, new com.android.server.wm.OplusRefreshRateCore.Vote(120));
      throw new AssertionError("expected native vote failure");
    } catch (java.lang.reflect.InvocationTargetException expected) {
      check(state.status(android.os.SystemClock.elapsedRealtime()).equals("unknown"));
    }
    core.fail = false;

    Method recompute = AdaptivePolicy.class.getDeclaredMethod("recompute");
    recompute.setAccessible(true);
    state.observe(true, false, false, false, 1100);
    PowerManager.thermalReads = 0;
    recompute.invoke(null);
    check(PowerManager.thermalReads == 0);

    android.os.SystemClock.now = 2000;
    android.os.SystemClock.elapsedOffset = 0;
    state.observe(true, true, false, true, 2000);
    state.observe(true, false, false, false, 2010);
    android.os.SystemClock.now = 2010;
    android.os.SystemClock.elapsedOffset = 10000;
    PowerManager.interactive = true;
    recompute.invoke(null);
    check((Integer) get("handoffRate") == 0);
    android.os.SystemClock.elapsedOffset = 0;

    android.os.Handler handler = new android.os.Handler();
    set("worker", handler);
    Runnable probe = (Runnable) get("handoffProbe");
    android.os.SystemClock.now = 3000;
    state.observe(true, true, false, true, 3000);
    state.observe(true, false, true, false, 3010);
    handler.postDelayed(probe, 40);
    handler.postDelayed(probe, 120);
    handler.postDelayed(probe, 220);
    set("handoffProbesPending", true);
    recompute.invoke(null);
    for (java.util.List<Runnable> tasks : handler.tasks.values())
      check(!tasks.contains(probe));
    System.out.println("PASS guarded dynamic-frame callback assertions for " + Build.DISPLAY);
  }
}
