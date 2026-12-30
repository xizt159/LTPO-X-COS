package com.ltpoxcos;

import android.content.Context;
import android.hardware.SensorEvent;
import android.os.Build;
import com.ltpoxcos.xp.XC_MethodHook;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Optional native two-level partial-AOD adapter. Never sends its own panel requests. */
final class AodPanelLightPolicy {
  private static final String CONTROLLER =
      "com.oplus.systemui.aod.sensor.backlight.OplusWorkShopAODLightController";
  private static final String BASE =
      "com.oplus.systemui.aod.sensor.backlight.OplusAODLightController";
  private static final String MANAGER = "com.oplus.systemui.aod.utils.OplusOSAodManager";
  private static final ThreadLocal<Object> SENSOR = new ThreadLocal<>();
  private static volatile boolean bound;

  private AodPanelLightPolicy() {}

  static void install(ClassLoader cl) {
    if (!"CPH2747".equals(Build.MODEL) || !"CPH2747_16.0.10.601(EX01)".equals(Build.DISPLAY)) {
      AodPolicy.recordFeatureBinding("partial-brightness", "unsupported-firmware");
      return;
    }
    boolean sensor = AodPolicy.hook(cl, CONTROLLER, "onAodLightSensorChanged", void.class,
        new Class<?>[] {SensorEvent.class}, new XC_MethodHook() {
          @Override
          protected void beforeHookedMethod(MethodHookParam p) {
            // Nested callbacks invalidate the outer scope. Never carry it to another thread.
            if (SENSOR.get() != null) {
              SENSOR.remove();
              return;
            }
            if (bound && active() && p.args[0] != null) SENSOR.set(p.thisObject);
          }

          @Override
          protected void afterHookedMethod(MethodHookParam p) {
            SENSOR.remove();
          }
        });
    boolean request = sensor && AodPolicy.hook(cl, MANAGER, "setAODLightMode", void.class,
        new Class<?>[] {int.class}, new XC_MethodHook() {
          @Override
          protected void beforeHookedMethod(MethodHookParam p) {
            Object controller = SENSOR.get();
            if (controller == null) return;
            // Consume once; no adjustment of unrelated calls or second requests.
            SENSOR.remove();
            if (!bound || !active()) return;
            try {
              int nativeMode = (Integer) p.args[0];
              Context context = context(controller);
              if (context == null || !AodAccess.asleep(context)
                  || AodAccess.showing(context) != 1
                  || AodAccess.partialPowerSaving(context) != null
                  || AodAccess.field(controller, "isFullScreenWithMultiLightSensor", boolean.class)
                      .getBoolean(controller)) return;
              boolean dark = AodAccess.field(controller, "isDarkEnv", boolean.class)
                  .getBoolean(controller);
              if (nativeMode != (dark ? 1 : 0)) return;
              int low = level(controller, "levelOfDark");
              int high = level(controller, "levelOfLight");
              boolean fixed = Config.aod("fixed_brightness");
              int target = fixed ? Config.number("fixed", 80, 2, 255)
                  : AodValues.scaleLevel(dark ? low : high,
                      Config.number("multiplier", 100, 25, 300));
              int selected = chooseMode(nativeMode, low, high, target);
              AodTrace.recordFollowup("partial-light-adjust",
                  nativeMode + "->" + selected + " levels=" + low + "/" + high
                      + " target=" + target + (fixed ? " fixed" : " adaptive"));
              p.args[0] = selected;
            } catch (Throwable unavailable) {
              // No native mutation if the verified field layout/state is unavailable.
            }
          }
        });
    bound = sensor && request;
    AodPolicy.recordFeatureBinding("partial-brightness", bound ? "bound:2/2" : "hook-failed");
  }

  private static boolean active() {
    return Config.snapshotReady() && Config.aod("partial_aod_light")
        && (Config.aod("fixed_brightness") || (Config.aod("running_brightness")
            && Config.number("multiplier", 100, 25, 300) != 100));
  }

  private static Context context(Object owner) throws Exception {
    Class<?> base = Class.forName(BASE, false, owner.getClass().getClassLoader());
    if (!base.isInstance(owner)) return null;
    Method method = base.getDeclaredMethod("getContext");
    if (method.getReturnType() != Context.class) return null;
    method.setAccessible(true);
    return (Context) method.invoke(owner);
  }

  private static int level(Object controller, String name) throws Exception {
    Field field = AodAccess.field(controller, name, int.class);
    if (!Modifier.isStatic(field.getModifiers())) throw new NoSuchFieldException(name);
    return field.getInt(null);
  }

  /** Select the closer native level in ratio space; ties retain the native mode. */
  static int chooseMode(int nativeMode, int low, int high, int target) {
    if ((nativeMode != 0 && nativeMode != 1) || low <= 0 || high <= low || high > 255
        || target <= 0 || target > 255) return nativeMode;
    int difference = target * target - low * high;
    return difference == 0 ? nativeMode : difference < 0 ? 1 : 0;
  }
}
