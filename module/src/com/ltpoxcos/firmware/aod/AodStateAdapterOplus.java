package com.ltpoxcos;

import android.content.Context;
import com.ltpoxcos.xp.XposedHelpers;
import java.lang.reflect.*;

/** Native OPlus AOD state access; preserve observed signatures and fallback values. */
final class AodStateAdapterOplus {
  private AodStateAdapterOplus() {}

  static Context context(Object owner) {
    if (owner instanceof android.view.View) return ((android.view.View) owner).getContext();
    for (Class<?> c = owner == null ? null : owner.getClass(); c != null; c = c.getSuperclass())
      for (Field f : c.getDeclaredFields())
        try {
          if (Context.class.isAssignableFrom(f.getType())) {
            f.setAccessible(true);
            Object value = f.get(owner);
            if (value instanceof Context) return (Context) value;
          }
        } catch (Throwable ignored) {
        }
    return Config.context();
  }

  static Object data(Context c) {
    if (c == null) return null;
    try {
      return XposedHelpers.callStaticMethod(
          Class.forName(
              "com.oplus.systemui.aod.aodclock.constant.AodData", false, c.getClassLoader()),
          "getInstance",
          c);
    } catch (Throwable ignored) {
      return null;
    }
  }

  static boolean panoramic(Context c) {
    Object d = data(c);
    try {
      return d != null && Boolean.TRUE.equals(XposedHelpers.callMethod(d, "isPanoramicAod"));
    } catch (Throwable ignored) {
      return false;
    }
  }

  static int showing(Context c) {
    Object d = data(c);
    try {
      if (d == null) return -1;
      Field f = d.getClass().getDeclaredField("mAodIsInShow");
      f.setAccessible(true);
      return f.getBoolean(d) ? 1 : 0;
    } catch (Throwable ignored) {
      return -1;
    }
  }

  static boolean asleep(Context c) {
    try {
      android.os.PowerManager pm =
          (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
      return pm != null && !pm.isInteractive();
    } catch (Throwable ignored) {
      return false;
    }
  }

  static boolean pocketClear(Context c) {
    try {
      Class<?> type =
          Class.forName(
              "com.oplus.systemui.aod.display.OplusWakeUpController", false, c.getClassLoader());
      Field companion = type.getDeclaredField("Companion");
      companion.setAccessible(true);
      Object controller = XposedHelpers.callMethod(companion.get(null), "getInstance", c);
      Field upside = type.getDeclaredField("isUpsideDown"),
          near = type.getDeclaredField("proximityNear");
      upside.setAccessible(true);
      near.setAccessible(true);
      return !upside.getBoolean(controller) && !near.getBoolean(controller);
    } catch (Throwable ignored) {
      return false;
    }
  }

  /** Null only for the verified native partial, power-saving mode. */
  static String partialPowerSaving(Context context) {
    try {
      Object data = data(context);
      if (data == null) return "no-data";
      Class<?> optionsType = Class.forName(
          "com.oplus.systemui.aod.aodclock.constant.AodOptionsManager", false,
          data.getClass().getClassLoader());
      Object options = field(data, "mAodOptionsMgr", optionsType).get(data);
      if (options == null) return "no-options";
      if (!predicate(options, "isCurrentAodSwitchEnable")) return "aod-disabled";
      if (predicate(options, "isCurrentFullScreen")) return "full-screen";
      if (!predicate(options, "isCurrentEnergySavingOpen")
          || predicate(options, "isCurrentAodEnableImmediateOpen")
          || predicate(options, "isCurrentAodEnableTimeOpen")) return "mode";
      return null;
    } catch (Throwable unavailable) {
      return "unavailable";
    }
  }

  static Field field(Object owner, String name, Class<?> type) throws Exception {
    for (Class<?> c = owner.getClass(); c != null; c = c.getSuperclass()) {
      Field f;
      try {
        f = c.getDeclaredField(name);
      } catch (NoSuchFieldException absent) {
        continue;
      }
      if (f.getType() != type) throw new NoSuchFieldException(name);
      f.setAccessible(true);
      return f;
    }
    throw new NoSuchFieldException(name);
  }

  static boolean predicate(Object owner, String name) throws Exception {
    Method method = owner.getClass().getDeclaredMethod(name);
    if (method.getReturnType() != boolean.class) throw new NoSuchMethodException(name);
    method.setAccessible(true);
    return (Boolean) method.invoke(owner);
  }
}
