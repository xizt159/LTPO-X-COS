package com.ltpoxcos;

import android.content.Context;
import android.os.Looper;
import com.ltpoxcos.xp.XC_MethodHook;
import java.lang.reflect.Method;
import java.util.WeakHashMap;
import org.json.JSONObject;

/**
 * Use the OEM fixed black/white mode only in the clock plugin's rendering copy.
 * The saved style and wallpaper/theme settings are never written.
 */
final class AodClockColorPolicy {
  private static final String BIG_CLOCK = "com.oplus.keyguard.clock.big";
  private static final String BINDING = "backdrop-clock-color";

  static void install(ClassLoader cl) {
    if (!AodAccess.verifiedWorkshopFirmware()) {
      AodPolicy.recordFeatureBinding(BINDING, "unsupported-firmware");
      return;
    }
    try {
      Adapter a = new Adapter(cl);
      boolean bound = AodPolicy.hook(
          cl, a.clock.getName(), "render",
          Class.forName("com.oplus.keyguard.IOplusKeyguardStyle", false, cl),
          new Class<?>[0],
          new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
              if (Looper.myLooper() != Looper.getMainLooper()) return;
              try {
                a.prepare(p.thisObject);
              } catch (Throwable ignored) {
                // Leave native rendering intact even if the OEM signature/data changes.
              }
            }
          });
      AodPolicy.recordFeatureBinding(BINDING, bound ? "bound:1/1" : "hook-failed");
    } catch (Throwable error) {
      AodPolicy.recordFeatureBinding(BINDING, "adapter-error:" + error.getClass().getSimpleName());
    }
  }

  static boolean aodState(int state) {
    // Verified SmoothTransitionUiState ordinals: workshop, normal, panoramic AOD.
    return state == 3 || state == 4 || state == 5;
  }

  static String fixedColorData(String raw) {
    if (raw == null || raw.isEmpty()) return null;
    try {
      JSONObject config = new JSONObject(raw);
      // Verified style 7, translucent wallpaper-through mode 1, primary color 0.
      // Fixed (2), custom (3), and wallpaper palette (4) must remain native.
      if (!Integer.valueOf(7).equals(config.opt("clockStyle"))
          || !Integer.valueOf(1).equals(config.opt("coloringType"))
          || !Integer.valueOf(0).equals(config.opt("primaryColor"))) return null;
      config.put("coloringType", 2);
      return config.toString();
    } catch (Exception malformed) {
      return null;
    }
  }

  static final class RenderOverride {
    final Object original, applied;

    RenderOverride(Object original, Object applied) {
      this.original = original;
      this.applied = applied;
    }
  }

  static final class Adapter {
    final Class<?> clock;
    private final Method context, params, rendering, style, ui, value, set, state, data,
        pkg, owner, origin, exclude, reason, copy;
    // Accessed only from the native main-thread render hook. Values do not own tracker keys.
    private final WeakHashMap<Object, RenderOverride> overrides = new WeakHashMap<>();

    Adapter(ClassLoader cl) throws Exception {
      String base = "com.oplus.keyguard.plugin.";
      clock = Class.forName(base + "ClockPlugin", false, cl);
      Class<?> parent = Class.forName(base + "KeyguardPlugin", false, cl);
      Class<?> param = Class.forName(base + "KeyguardPluginParams", false, cl);
      Class<?> clockParam = Class.forName(base + "ClockPluginParams", false, cl);
      Class<?> tracker = Class.forName("com.oplus.keyguard.util.ext.VariableTracker", false, cl);
      Class<?> uiState = Class.forName(base + "UiState", false, cl);
      Class<?> styleData = Class.forName(base + "StyleData", false, cl);
      context = exact(parent, "getContext", Context.class);
      params = exact(clock, "getParams", clockParam);
      rendering = exact(clock, "getRenderingParams", clockParam);
      style = exact(param, "getStyleData", tracker);
      ui = exact(param, "getUiState", tracker);
      value = exact(tracker, "getValue", Object.class);
      set = exact(tracker, "setValue", void.class, Object.class);
      state = exact(uiState, "getUiState", int.class);
      data = exact(styleData, "getStyleData", String.class);
      pkg = exact(styleData, "getPluginPkgName", String.class);
      owner = exact(styleData, "getStyleOwner", String.class);
      origin = exact(styleData, "getOriginStyleData", String.class);
      exclude = exact(styleData, "getExcludeFontHeight", boolean.class);
      reason = exact(styleData, "getReason", String.class);
      copy = exact(styleData, "copy", styleData, String.class, String.class, String.class,
          String.class, boolean.class, String.class);
    }

    private static Method exact(Class<?> c, String name, Class<?> result, Class<?>... args)
        throws Exception {
      // Kotlin generates bridge methods with the same arguments but different returns.
      for (Method m : c.getDeclaredMethods()) {
        if (m.getName().equals(name) && m.getReturnType() == result
            && java.util.Arrays.equals(m.getParameterTypes(), args)) {
          m.setAccessible(true);
          return m;
        }
      }
      throw new NoSuchMethodException(c.getName() + "." + name);
    }

    void prepare(Object plugin) throws Exception {
      boolean enabled = Config.snapshotReady() && Config.aod("hide_wallpaper");
      if (!enabled && overrides.isEmpty()) return;

      Object rp = rendering.invoke(plugin);
      Object tracker = style.invoke(rp);
      Object current = value.invoke(tracker);
      RenderOverride old = overrides.get(tracker);
      // A fresh OEM style replaces our copy, even while AOD is visible.
      if (old != null && current != old.applied) {
        overrides.remove(tracker);
        old = null;
      }
      boolean useFixed = false;
      if (enabled && AodAccess.asleep((Context) context.invoke(plugin))) {
        Object uiState = value.invoke(ui.invoke(rp));
        useFixed = uiState != null && aodState((Integer) state.invoke(uiState));
      }
      if (old != null && !useFixed) {
        set.invoke(tracker, old.original);
        overrides.remove(tracker);
        android.util.Log.i("LTPO-X-COS", "aod-clock-color restored");
        return;
      }
      if (!useFixed || old != null || current == null) return;

      // Native fallback/preview configurations must not be changed. The normal
      // renderer deep-copies the saved native tracker value without cloning it.
      Object nativeTracker = style.invoke(params.invoke(plugin));
      if (tracker == nativeTracker) return;
      Object nativeStyle = value.invoke(nativeTracker);
      if (current != nativeStyle || !BIG_CLOCK.equals(pkg.invoke(current))) return;
      String fixed = fixedColorData((String) data.invoke(current));
      if (fixed == null) return;
      Object replacement = copy.invoke(current, fixed, pkg.invoke(current), owner.invoke(current),
          origin.invoke(current), exclude.invoke(current), reason.invoke(current));
      if (replacement == null || replacement == current) return;
      set.invoke(tracker, replacement);
      overrides.put(tracker, new RenderOverride(current, replacement));
      android.util.Log.i("LTPO-X-COS", "aod-clock-color applied");
    }
  }
}
