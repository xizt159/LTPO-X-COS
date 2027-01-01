package com.ltpoxcos;

import android.content.*;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.*;
import java.util.*;

/** Immutable, validated snapshots. No provider calls on render/WM hot paths. */
final class Config {
  static final Uri URI = Uri.parse("content://com.ltpoxcos.config");
  static final Uri SHADE_URI = Uri.parse("content://com.ltpoxcos.config/shade");
  static final String[] KEYS = {
    "refresh",
    "low_light",
    "tables",
    "fast_idle",
    "ime",
    "video",
    "menu",
    "disable_ltpo",
    "bulk_apps",
    "gate144",
    "aod",
    "panoramic",
    "all_day",
    "block_tap",
    "dark_visible",
    "initial_dark",
    "initial_bright",
    "running_brightness",
    "hide_wallpaper",
    "block_lift",
    "fixed_brightness",
    "app_policies",
    "refresh_cap",
    "battery_saver_cap",
    "lock_camera_120",
    "shade_open",
    "shorten_initial_aod",
    "partial_aod_light"
  };
  static final boolean[] DEFAULTS = {
    true, true, true, true, true, true, true, false, false, false, false, true, true, true,
    true, false, false, false, false, false, false, true, false, true, true, false, false, false
  };
  // Bundle.getBoolean evaluates its default argument even for a saved value.
  // Index the existing defaults once to avoid scanning KEYS on hot hook paths.
  private static final Map<String, Boolean> DEFAULT_BY_KEY = createDefaultLookup();
  private static volatile Bundle values = new Bundle();
  private static volatile Map<String, AppProfiles.Rule> profiles = Collections.emptyMap();
  private static volatile Context context;

  static Context context() {
    return context;
  }

  private static volatile Handler handler;
  private static boolean observerRegistered;
  private static volatile long successfulLoads, failedLoads;
  private static volatile String loadFault = "not-loaded";
  private static volatile String attachHookBinding = "not-installed";
  private static boolean retryPending;
  private static volatile long retryPosts, retryCancels, retryRuns;
  // Stable identity lets a successful provider read remove an obsolete retry.
  private static final Runnable RETRY_LOAD = () -> {
    synchronized (Config.class) {
      if (!retryPending) return;
      retryPending = false;
      retryRuns++;
    }
    registerAndLoad();
  };

  static String debugStatus() {
    AppProfiles.Rule r = currentProfile();
    return "loads:"
        + successfulLoads
        + ",failures:"
        + failedLoads
        + ",fault:"
        + loadFault
        + ",attachHook:"
        + attachHookBinding
        + ",profiles:"
        + profiles.size()
        + ",enabled:"
        + on("app_policies")
        + ",owner:"
        + foreground
        + ",rule:"
        + (r == null ? "none" : r.wire());
  }

  static boolean snapshotReady() { return successfulLoads > 0; }

  static String loadStatus() {
    return "loads:" + successfulLoads + ",failures:" + failedLoads + ",fault:" + loadFault
        + ",retryPosts:" + retryPosts + ",retryCancels:" + retryCancels + ",retryRuns:" + retryRuns;
  }

  static String loadFault() {
    return loadFault;
  }

  private static final List<Runnable> listeners = new ArrayList<>();
  private static final List<Runnable> shadeListeners = new ArrayList<>();
  private static final List<Runnable> loadStatusListeners = new ArrayList<>();
  private static final Object LOAD_LOCK = new Object();

  private static Map<String, Boolean> createDefaultLookup() {
    Map<String, Boolean> defaults = new HashMap<>(KEYS.length * 2);
    for (int i = 0; i < KEYS.length; i++) defaults.putIfAbsent(KEYS[i], DEFAULTS[i]);
    return Collections.unmodifiableMap(defaults);
  }

  static boolean defaultOn(String key) {
    return Boolean.TRUE.equals(DEFAULT_BY_KEY.get(key));
  }

  static boolean on(String key) {
    return values.getBoolean(key, defaultOn(key));
  }

  static int videoMode() {
    Bundle snapshot = values;
    return snapshot.getBoolean("refresh", defaultOn("refresh")) ? VideoMode.mode(snapshot) : VideoMode.SYSTEM;
  }

  static boolean refresh(String key) {
    return on("refresh") && on(key);
  }

  static boolean aod(String key) {
    Bundle snapshot = values;
    if (!snapshot.getBoolean("aod", defaultOn("aod"))) return false;
    switch (key) {
      case "fixed_brightness":
      case "running_brightness":
      case "initial_dark":
      case "initial_bright":
        return AodBrightnessSettings.enabled(snapshot, key);
      default:
        return snapshot.getBoolean(key, defaultOn(key));
    }
  }

  private static volatile String foreground = "";

  static void scene(String pkg, boolean full) {
    foreground = full && pkg != null ? pkg : "";
  }

  static AppProfiles.Rule profile(String pkg) {
    return refresh("app_policies") ? profiles.get(pkg) : null;
  }

  static boolean foregroundOwner(String pkg) {
    return !foreground.isEmpty() && foreground.equals(pkg);
  }

  static AppProfiles.Rule currentProfile() {
    return profile(foreground);
  }

  static int profileRate(String pkg) {
    AppProfiles.Rule r = profile(pkg);
    return BatteryDisplayPolicy.limit(r != null && r.rate > 0 ? r.rate : rate());
  }

  static int effectiveRate() {
    return profileRate(foreground);
  }

  static boolean fixed() {
    AppProfiles.Rule r = currentProfile();
    return r == null ? refresh("disable_ltpo") : r.fixed();
  }

  static boolean explicitProfile() {
    AppProfiles.Rule r = currentProfile();
    return r != null && r.explicit();
  }

  static synchronized void previewProfiles(Bundle next) {
    profiles = Collections.unmodifiableMap(AppProfiles.parse(next.getString("app_profiles", "")));
    values = new Bundle(next);
  }

  static int rate() {
    return validRate(values.getInt("rate", 165));
  }

  static int lockRate() {
    return surfaceRate("lock_rate", 0);
  }

  static int cameraRate() {
    return surfaceRate("camera_rate", 0);
  }

  static int shadeRate() {
    return surfaceRate("shade_rate", 0);
  }

  static int launcherRate() {
    return surfaceRate("launcher_rate", 0);
  }

  private static int surfaceRate(String key, int fallback) {
    int value = values.getInt(key, fallback);
    return value == 0 || value == 60 || value == 90 || value == 120
            || value == 144 || value == 165 || value == 185
        ? value
        : fallback;
  }

  static synchronized void previewRate(int rate) {
    Bundle next = new Bundle(values);
    next.putInt("rate", validRate(rate));
    values = next;
  }

  static int validRate(int n) {
    return n == 60 || n == 90 || n == 120 || n == 144 || n == 165 || n == 185 ? n : 165;
  }

  static int number(String key, int def, int min, int max) {
    return Math.max(min, Math.min(max, values.getInt(key, def)));
  }

  static String preset() {
    String p = values.getString("preset", "custom");
    return isPreset(p) ? p : "custom";
  }

  static int animationRate() {
    return validAnimationRate(values.getInt("animation_rate", 90));
  }

  static int unlockRate() {
    return validUnlockRate(values.getInt("unlock_rate", Math.min(rate(), 165)));
  }

  static int validUnlockRate(int rate) {
    return rate == 0 || rate == 60 || rate == 90 || rate == 120 || rate == 144 || rate == 165 ? rate : 165;
  }

  static boolean animationEnabled() {
    return on("refresh") && animationRate() > 0;
  }

  static int validAnimationRate(int rate) {
    return rate == 0 || rate == 60 || rate == 90 || rate == 120 || rate == 144 || rate == 165
        ? rate
        : 90;
  }

  /** Battery/performance profile values; display-adjustment enablement is independent. */
  static boolean isPreset(String name) {
    return "battery".equals(name) || "balanced".equals(name) || "performance".equals(name);
  }

  static Bundle preset(String name) {
    return ProfilePresets.values(name);
  }

  static boolean app(String pkg) {
    return refresh("app_policies")
        && on("bulk_apps")
        && Arrays.asList(values.getString("apps", "").split(";")).contains(pkg);
  }

  static synchronized void listen(Runnable r) {
    listeners.add(r);
  }

  /** Register a listener whose initial invocation (including late registration) uses the loader. */
  static synchronized void listenLoaded(Runnable r) {
    listeners.add(r);
    Handler h = handler;
    if (successfulLoads > 0 && h != null) h.post(r);
  }

  static synchronized void listenShade(Runnable r) {
    shadeListeners.add(r);
  }

  static synchronized void listenLoadStatus(Runnable r) {
    loadStatusListeners.add(r);
  }

  static void init(Context c) {
    initialize(c);
  }

  static void initForSystemServer(Context c) {
    initialize(c);
  }

  static void reload() {
    Handler h = handler;
    if (h == null || !h.post(Config::load))
      throw new IllegalStateException("Configuration loader is unavailable");
  }

  static void requestReapply(Context context) {
    context.getContentResolver().notifyChange(URI, null, 0);
  }

  private static void initialize(Context c) {
    if (c == null) return;
    // Attach hooks may run while ActivityManager holds its own locks. Never do IPC here.
    Context application = c.getApplicationContext();
    synchronized (Config.class) {
      if (context == null) context = application == null ? c : application;
      if (handler == null) {
        HandlerThread t = new HandlerThread("UnifiedDisplayConfig");
        t.start();
        handler = new Handler(t.getLooper());
      }
    }
    if (!handler.post(Config::registerAndLoad))
      throw new IllegalStateException("Configuration loader is unavailable");
  }

  private static void registerAndLoad() {
    try {
      if (!observerRegistered) {
        context.getContentResolver().registerContentObserver(
            URI, true, new ContentObserver(handler) {
              @Override public void onChange(boolean self) { load(); }
              @Override public void onChange(boolean self, Uri uri) {
                if (SHADE_URI.equals(uri)) loadShade(); else load();
              }
            });
        observerRegistered = true;
      }
      load();
    } catch (Throwable error) {
      loadFailed(error);
    }
  }

  private static void load() {
    try {
      synchronized (LOAD_LOCK) {
        Bundle next = context.getContentResolver().call(URI, "read", null, null);
        if (next == null) throw new IllegalStateException("Configuration unavailable");
        synchronized (Config.class) {
          previewProfiles(next);
          successfulLoads++;
          loadFault = "none";
          // A manual read may succeed before observer registration; keep its retry in that case.
          if (observerRegistered && retryPending) {
            handler.removeCallbacks(RETRY_LOAD);
            retryPending = false;
            retryCancels++;
          }
        }
      }
      notifyListeners(listeners);
    } catch (Throwable error) {
      loadFailed(error);
    }
  }

  private static void loadShade() {
    try {
      boolean changed = false;
      synchronized (LOAD_LOCK) {
        Bundle state = context.getContentResolver().call(URI, "shade_read", null, null);
        if (state == null) throw new IllegalStateException("Shade state unavailable");
        boolean open = state.getBoolean("open");
        synchronized (Config.class) {
          if (values.getBoolean("shade_open", false) != open) {
            Bundle next = new Bundle(values);
            next.putBoolean("shade_open", open);
            values = next;
            changed = true;
          }
        }
      }
      if (changed) notifyListeners(shadeListeners);
    } catch (Throwable error) {
      loadFailed(error);
    }
  }

  private static void notifyListeners(List<Runnable> source) {
    List<Runnable> copy;
    synchronized (Config.class) {
      copy = new ArrayList<>(source);
    }
    for (Runnable r : copy)
      try {
        r.run();
      } catch (Throwable error) {
        android.util.Log.e("LTPO-X-COS", "Configuration listener failed", error);
      }
  }

  private static void loadFailed(Throwable error) {
    synchronized (Config.class) {
      failedLoads++;
      loadFault = error.getClass().getSimpleName();
      // A provider unavailable during early boot must not leave system_server on defaults forever.
      if (handler != null && !retryPending) {
        retryPending = handler.postDelayed(RETRY_LOAD,
            Math.min(30000L, 1000L << Math.min(5, failedLoads)));
        if (retryPending) retryPosts++;
      }
    }
    android.util.Log.w("LTPO-X-COS", "Configuration load failed", error);
    notifyListeners(loadStatusListeners);
  }

  static void bootstrap(ClassLoader cl) {
    try {
      Object attachHook =
          com.ltpoxcos.xp.XposedBridge.hookMethod(
          ApplicationAttach.method(),
          new com.ltpoxcos.xp.XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
              if (p.args[0] instanceof Context) init((Context) p.args[0]);
            }
          });
      attachHookBinding = attachHook == null ? "hook-failed" : "bound:1";
      if (attachHook == null)
        com.ltpoxcos.xp.XposedBridge.log("config bootstrap hook binding " + attachHookBinding);
    } catch (Throwable error) {
      attachHookBinding = "adapter-error:" + error.getClass().getSimpleName();
      com.ltpoxcos.xp.XposedBridge.log("config bootstrap hook binding " + attachHookBinding);
    }
    try {
      Object app =
          com.ltpoxcos.xp.XposedHelpers.callStaticMethod(
              Class.forName("android.app.ActivityThread", false, cl), "currentApplication");
      if (app instanceof Context) init((Context) app);
    } catch (Throwable error) {
      com.ltpoxcos.xp.XposedBridge.log(
          "config bootstrap current application unavailable: " + error.getClass().getSimpleName());
    }
  }

  private static final class ApplicationAttach {
    static java.lang.reflect.Method method() throws Exception {
      return android.app.Application.class.getDeclaredMethod("attach", Context.class);
    }
  }
}
