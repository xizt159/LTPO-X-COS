package com.ltpoxcos;

import android.os.Build;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

public class OpFrameRequestUnsupportedTest {
  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  public static void main(String[] args) throws Exception {
    Build.MODEL = args[0];
    Build.DISPLAY = args[1];
    Build.VERSION.SDK_INT = Integer.parseInt(args[2]);
    check(!OpFrameRequest.supported(Build.MODEL, Build.DISPLAY, Build.VERSION.SDK_INT));
    check(!OpFrameRequest.supported());

    ClassLoader cl = OpFrameRequestUnsupportedTest.class.getClassLoader();
    Method request = com.oplus.dynamicframerate.DynamicFrameRateManagerImpl.class
        .getDeclaredMethod("setFrameRateNoContextInner", Object.class,
            android.view.SurfaceControl.Transaction.class, int.class, int.class,
            android.os.Bundle.class);
    Field hooksField = XposedBridge.class.getDeclaredField("hooks");
    hooksField.setAccessible(true);
    Map<?, ?> hooks = (Map<?, ?>) hooksField.get(null);
    OpFrameRequest.install(cl, false);
    OpFrameRequest.install(cl, true);
    check(!hooks.containsKey(request));
    check(OpFrameRequest.status().contains("binding:unsupported-build"));

    AnimationPolicy.install(cl);
    OpFrameRequestTest.FingerprintCore core = new OpFrameRequestTest.FingerprintCore();
    Method update = com.android.server.wm.OplusRefreshRateCore.class.getDeclaredMethod(
        "updateVoteLocked", int.class, com.android.server.wm.OplusRefreshRateCore.Vote.class);
    XposedBridge.call(update, core, 130, new com.android.server.wm.OplusRefreshRateCore.Vote(120));
    Field transitionField = AdaptivePolicy.class.getDeclaredField("OP_TRANSITION");
    transitionField.setAccessible(true);
    OpTransition state = (OpTransition) transitionField.get(null);
    check(state.status(android.os.SystemClock.elapsedRealtime()).equals("unknown"));
    System.out.println("PASS experimental hooks skipped for unsupported " + Build.DISPLAY);
  }
}
