package com.ltpoxcos;

import com.ltpoxcos.xp.XC_MethodHook;
import com.ltpoxcos.xp.XposedBridge;
import java.lang.reflect.Method;

/** Native AOD method discovery and hook installation; shared policy retains eligibility. */
final class AodHookAdapterOplus {
  private AodHookAdapterOplus() {}

  /** Null on successful exact binding; otherwise the original failure label. */
  static String install(ClassLoader cl, String type, String name, Class<?> result,
      Class<?>[] args, XC_MethodHook callback) {
    String failure = null;
    try {
      Method m = Class.forName(type, false, cl).getDeclaredMethod(name, args);
      if (m.getReturnType() != result)
        failure = "return-type-" + m.getReturnType().getSimpleName();
      else if (XposedBridge.hookMethod(m, callback) == null) failure = "hook-returned-null";
    } catch (Throwable error) {
      failure = error.getClass().getSimpleName();
    }
    return failure;
  }

  static boolean installTapCallbacks(ClassLoader cl) {
    // Resolve event from the actual callback signature: its package changed across releases.
    int tapClasses = 0, tapMatches = 0, tapInstalled = 0;
    String tapFailure = null;
    for (String type :
        new String[] {
          "com.oplus.systemui.aod.display.OplusWakeUpController$AodSingleClickWakeUpCallback",
          "com.oplus.systemui.aod.scene.AodSceneViewHolder$AodSceneGestureCallback",
          "com.oplus.systemui.aod.scene.AodViewSingleClickWakeUpHolder$AodSingleClickWakeUpCallback",
          "com.oplus.systemui.aod.scene.PanoramicAodGestureController$PanoramicAodGestureCallback"
        }) {
      try {
        Class<?> c = Class.forName(type, false, cl);
        tapClasses++;
        for (Method m : c.getDeclaredMethods())
          if (m.getName().equals("onClick")
              && m.getReturnType() == void.class
              && m.getParameterCount() == 1
              && m.getParameterTypes()[0].getSimpleName().equals("OplusBlackScreenGestureEvent")) {
            tapMatches++;
            if (XposedBridge.hookMethod(
                    m,
                    new XC_MethodHook() {
                      @Override
                      protected void beforeHookedMethod(MethodHookParam p) {
                        if (AodTapPolicy.block(p.thisObject, p.args[0])) p.setResult(null);
                      }
                    })
                != null) tapInstalled++;
            else tapFailure = "hook-returned-null";
          }
      } catch (ClassNotFoundException ignored) {
      } catch (Throwable error) {
        tapFailure = error.getClass().getSimpleName();
      }
    }
    String tapStatus =
        tapInstalled > 0
            ? tapInstalled == tapMatches
                ? "bound:" + tapInstalled + "/" + tapMatches
                : "partial:" + tapInstalled + "/" + tapMatches
            : tapMatches > 0
                ? "hook-failed:" + tapFailure
                : tapClasses > 0 ? "signature-not-found:" + tapClasses + "-classes" : "not-found";
    AodPolicy.recordFeatureBinding("tap-callback", tapStatus);
    return tapInstalled > 0 && tapInstalled == tapMatches;
  }
}
