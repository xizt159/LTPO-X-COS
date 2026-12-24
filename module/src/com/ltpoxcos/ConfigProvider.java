package com.ltpoxcos;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

/** Public read-only config; writes are restricted to this APK or platform Settings. */
public final class ConfigProvider extends ContentProvider {
  private static final String[] CUSTOM_PROFILE_BOOLEAN_KEYS = {
    "fast_idle",
    "tables",
    "low_light",
    "video",
    "ime",
    "disable_ltpo",
    "battery_saver_cap",
    "gate144"
  };
  private static final String[] CUSTOM_PROFILE_INTEGER_KEYS = {
    "rate", "animation_rate", "lock_rate", "camera_rate", "shade_rate", "launcher_rate"
  };
  private android.content.SharedPreferences prefs;
  private static volatile boolean shadeOpen;

  @Override
  public boolean onCreate() {
    prefs = getContext().createDeviceProtectedStorageContext().getSharedPreferences("display", 0);
    migrateAnimationRate();
    migrateSurfaceRates();
    migrateCustomProfile();
    return true;
  }

  private void migrateAnimationRate() {
    if (prefs.contains("animation_rate")) return;
    int legacyRate = Math.max(60, Math.min(165, prefs.getInt("animation_cap", 90)));
    if (legacyRate != 60
        && legacyRate != 90
        && legacyRate != 120
        && legacyRate != 144
        && legacyRate != 165) legacyRate = 165;
    int rate = prefs.getBoolean("animation", true) ? legacyRate : 0;
    boolean saved =
        prefs
            .edit()
            .putInt("animation_rate", rate)
            .remove("animation")
            .remove("animation_cap")
            .commit();
    if (!saved) throw new IllegalStateException("Cannot migrate animation rate");
  }

  private void migrateSurfaceRates() {
    boolean migrateLock = !prefs.contains("lock_rate");
    boolean migrateCamera = !prefs.contains("camera_rate");
    if (!migrateLock && !migrateCamera) return;
    int legacyRate =
        prefs.getBoolean("lock_camera_120", Config.defaultOn("lock_camera_120")) ? 120 : 0;
    android.content.SharedPreferences.Editor editor = prefs.edit();
    if (migrateLock) editor.putInt("lock_rate", legacyRate);
    if (migrateCamera) editor.putInt("camera_rate", legacyRate);
    if (!editor.commit()) throw new IllegalStateException("Cannot migrate lock/camera rates");
  }

  private void migrateCustomProfile() {
    if (prefs.getBoolean("custom_profile_saved", false)
        || !"custom".equals(prefs.getString("preset", "custom"))) return;
    saveCustomProfile(call("read", null, null), false);
  }

  private void saveCustomProfile(Bundle current, boolean selectCustom) {
    android.content.SharedPreferences.Editor editor = prefs.edit();
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS)
      editor.putBoolean("custom_profile_" + key, current.getBoolean(key));
    for (String key : CUSTOM_PROFILE_INTEGER_KEYS)
      editor.putInt("custom_profile_" + key, current.getInt(key));
    editor.putBoolean("custom_profile_saved", true);
    if (selectCustom) editor.putString("preset", "custom");
    if (!editor.commit()) throw new IllegalStateException("Cannot save custom profile");
  }

  private boolean customProfileMatches(Bundle current) {
    if (!prefs.getBoolean("custom_profile_saved", false)) return false;
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS) {
      String savedKey = "custom_profile_" + key;
      if (!prefs.contains(savedKey)
          || current.getBoolean(key) != prefs.getBoolean(savedKey, false)) return false;
    }
    for (String key : CUSTOM_PROFILE_INTEGER_KEYS) {
      String savedKey = "custom_profile_" + key;
      if (!prefs.contains(savedKey)) return false;
      int saved = prefs.getInt(savedKey, 0);
      if ("rate".equals(key)) saved = Config.validRate(saved);
      else if ("animation_rate".equals(key)) saved = Config.validAnimationRate(saved);
      else saved = validSurfaceRate(saved);
      if (current.getInt(key) != saved) return false;
    }
    return true;
  }

  private boolean matchesPreset(Bundle current, String name) {
    Bundle expected = Config.preset(name);
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS)
      if (current.getBoolean(key) != expected.getBoolean(key)) return false;
    for (String key : CUSTOM_PROFILE_INTEGER_KEYS)
      if (current.getInt(key) != expected.getInt(key)) return false;
    return true;
  }

  private boolean matchesPreset(Bundle current) {
    return matchesPreset(current, "battery") || matchesPreset(current, "performance");
  }

  private void loadCustomProfile() {
    if (!prefs.getBoolean("custom_profile_saved", false))
      throw new IllegalStateException("No custom profile has been saved");
    android.content.SharedPreferences.Editor editor = prefs.edit();
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS)
      editor.putBoolean(
          key,
          prefs.getBoolean(
              "custom_profile_" + key,
              key.equals("battery_saver_cap")
                  ? prefs.getBoolean("battery_profile", false)
                  : Config.defaultOn(key)));
    editor.putInt("rate", Config.validRate(prefs.getInt("custom_profile_rate", 165)));
    editor.putInt(
        "animation_rate",
        Config.validAnimationRate(prefs.getInt("custom_profile_animation_rate", 90)));
    for (String key : new String[] {"lock_rate", "camera_rate", "shade_rate", "launcher_rate"}) {
      String savedKey = "custom_profile_" + key;
      if ("shade_rate".equals(key) && !prefs.contains(savedKey)) continue;
      editor.putInt(key, validSurfaceRate(prefs.getInt(savedKey, 0)));
    }
    editor.putString("preset", "custom");
    if (!editor.commit()) throw new IllegalStateException("Cannot restore custom profile");
  }

  @Override
  public synchronized Bundle call(String method, String arg, Bundle extras) {
    if ("read".equals(method)) {
      Bundle b = new Bundle();
      for (String k : Config.KEYS)
        b.putBoolean(
            k,
            k.equals("shade_open")
                ? shadeOpen
                : k.equals("battery_saver_cap")
                    ? prefs.getBoolean(k, prefs.getBoolean("battery_profile", false))
                    : prefs.getBoolean(k, Config.defaultOn(k)));
      b.putInt("rate", Config.validRate(prefs.getInt("rate", 165)));
      b.putInt("lock_rate", validSurfaceRate(prefs.getInt("lock_rate", 0)));
      b.putInt("camera_rate", validSurfaceRate(prefs.getInt("camera_rate", 0)));
      b.putInt("shade_rate", validSurfaceRate(prefs.getInt("shade_rate", 0)));
      b.putInt("launcher_rate", validSurfaceRate(prefs.getInt("launcher_rate", 0)));
      b.putInt("animation_rate", Config.validAnimationRate(prefs.getInt("animation_rate", 90)));
      b.putString("preset", prefs.getString("preset", "custom"));
      b.putInt("dark", prefs.getInt("dark", 80));
      b.putInt("bright", prefs.getInt("bright", 160));
      b.putInt("multiplier", prefs.getInt("multiplier", 160));
      b.putInt("fixed", Math.max(2, Math.min(255, prefs.getInt("fixed", 80))));
      b.putInt(
          "battery_threshold", Math.max(5, Math.min(50, prefs.getInt("battery_threshold", 20))));
      b.putInt("battery_rate", Config.validRate(prefs.getInt("battery_rate", 120)));
      b.putInt("refresh_cap_rate", Config.validRate(prefs.getInt("refresh_cap_rate", 120)));
      b.putBoolean("custom_profile_saved", prefs.getBoolean("custom_profile_saved", false));
      b.putBoolean("custom_profile_matches", customProfileMatches(b));
      b.putBoolean("profile_matches_preset", matchesPreset(b));
      b.putString("app_profiles", prefs.getString("app_profiles", ""));
      b.putString("apps", prefs.getString("apps", ""));
      return b;
    }
    if ("diagnostics_read".equals(method)) {
      if (Binder.getCallingUid() != android.os.Process.myUid())
        throw new SecurityException("Diagnostics are restricted to this app");
      Bundle b = new Bundle();
      for (String source : new String[] {"system_server", "systemui", "aod"}) {
        String key = "diagnostics_" + source;
        b.putString(source + "_status", prefs.getString(key + "_status", ""));
        b.putString(source + "_at", prefs.getString(key + "_at", ""));
      }
      return b;
    }
    if ("diagnostics_write".equals(method)) {
      if (Binder.getCallingUid() != 1000)
        throw new SecurityException("Diagnostics can only be reported by system components");
      if (!"system_server".equals(arg) && !"systemui".equals(arg) && !"aod".equals(arg))
        throw new IllegalArgumentException("Unsupported diagnostics source");
      if (extras == null) throw new IllegalArgumentException("Diagnostic status is required");
      String status = extras.getString("status", null);
      if (status == null || status.isEmpty() || status.length() > 4096)
        throw new IllegalArgumentException("Diagnostic status length is invalid");
      String key = "diagnostics_" + arg;
      boolean saved =
          prefs
              .edit()
              .putString(key + "_status", status)
              .putString(key + "_at", Long.toString(System.currentTimeMillis()))
              .commit();
      if (!saved) throw new IllegalStateException("Cannot save diagnostic status");
      return Bundle.EMPTY;
    }
    if ("shade_read".equals(method)) {
      Bundle state = new Bundle();
      state.putBoolean("open", shadeOpen);
      return state;
    }
    if ("shade_state".equals(method)) {
      if (Binder.getCallingUid() != android.os.Process.myUid())
        throw new SecurityException("Notification-shade state is restricted to this app");
      if (extras == null) throw new IllegalArgumentException("Shade state is required");
      shadeOpen = extras.getBoolean("open", false);
      // The provider may have restarted while another process retained the previous state.
      getContext().getContentResolver().notifyChange(Config.SHADE_URI, null);
      return Bundle.EMPTY;
    }
    if ("refresh_mode_state".equals(method)) {
      if (Binder.getCallingUid() != 1000)
        throw new SecurityException("Refresh-mode state is restricted to system_server");
      if ("read".equals(arg)) return readRefreshModeState();
      if ("save".equals(arg)) {
        if (extras == null) throw new IllegalArgumentException("Refresh-mode state is required");
        if (!prefs.getBoolean("refresh_mode_active", false)) {
          android.content.SharedPreferences.Editor e =
              prefs
                  .edit()
                  .putBoolean("refresh_mode_active", true)
                  .putBoolean("refresh_mode_peak_present", extras.getBoolean("peak_present"))
                  .putString("refresh_mode_peak", extras.getString("peak", ""))
                  .putBoolean("refresh_mode_user_present", extras.getBoolean("user_present"))
                  .putString("refresh_mode_user", extras.getString("user", ""));
          if (!e.commit())
            throw new IllegalStateException("Cannot save previous refresh-mode settings");
        }
        return readRefreshModeState();
      }
      if ("clear".equals(arg)) {
        boolean cleared =
            prefs
                .edit()
                .remove("refresh_mode_active")
                .remove("refresh_mode_peak_present")
                .remove("refresh_mode_peak")
                .remove("refresh_mode_user_present")
                .remove("refresh_mode_user")
                .commit();
        if (!cleared)
          throw new IllegalStateException("Cannot clear previous refresh-mode settings");
        return Bundle.EMPTY;
      }
      throw new IllegalArgumentException("Unsupported refresh-mode operation");
    }
    if ((!"write".equals(method)
            && !"app_profile".equals(method)
            && !"reset_profiles".equals(method)
            && !"save_custom_profile".equals(method)
            && !"load_custom_profile".equals(method))
        || (extras == null
            && !"save_custom_profile".equals(method)
            && !"load_custom_profile".equals(method)))
      throw new IllegalArgumentException("Unsupported call");
    int uid = Binder.getCallingUid();
    boolean owner = uid == android.os.Process.myUid();
    boolean settings = false;
    try {
      PackageManager pm = getContext().getPackageManager();
      settings =
          pm.getPackageUid("com.android.settings", 0) == uid
              && pm.checkSignatures("android", "com.android.settings")
                  == PackageManager.SIGNATURE_MATCH;
    } catch (Exception ignored) {
    }
    if (!owner && !settings)
      throw new SecurityException(
          "Configuration is writable only by its owner / platform Settings");
    if ("save_custom_profile".equals(method) || "load_custom_profile".equals(method)) {
      if (!owner) throw new SecurityException("Custom profiles are restricted to this app");
      if ("save_custom_profile".equals(method))
        saveCustomProfile(call("read", null, null), true);
      else loadCustomProfile();
      getContext().getContentResolver().notifyChange(Config.URI, null);
      return call("read", null, null);
    }
    android.content.SharedPreferences.Editor e = prefs.edit();
    if ("app_profile".equals(method)) {
      String encoded =
          AppProfiles.update(
              prefs.getString("app_profiles", ""),
              extras.getString("packages", ""),
              extras.getString("policy", ""));
      e.putString("app_profiles", encoded);
      e.putBoolean("app_policies", true);
      if (!e.commit()) throw new IllegalStateException("Cannot save profiles");
      getContext().getContentResolver().notifyChange(Config.URI, null);
      return call("read", null, null);
    }
    if ("reset_profiles".equals(method)) {
      e.putString("app_profiles", "");
      e.putString("apps", "");
      if (!e.commit()) throw new IllegalStateException("Cannot reset profiles");
      getContext().getContentResolver().notifyChange(Config.URI, null);
      return call("read", null, null);
    }

    if (owner)
      for (String k : Config.KEYS)
        if (!"shade_open".equals(k) && extras.containsKey(k))
          e.putBoolean(k, extras.getBoolean(k));
    if (extras.containsKey("rate")) e.putInt("rate", Config.validRate(extras.getInt("rate")));
    if (extras.containsKey("preset"))
      e.putString("preset", extras.getString("preset", "custom"));
    if (owner) {
      for (String k : new String[] {"dark", "bright", "multiplier", "fixed"})
        if (extras.containsKey(k))
          e.putInt(
              k,
              Math.max(
                  k.equals("multiplier") ? 25 : k.equals("fixed") ? 2 : 1,
                  Math.min(k.equals("multiplier") ? 300 : 255, extras.getInt(k))));
      if (extras.containsKey("animation_rate"))
        e.putInt(
            "animation_rate", Config.validAnimationRate(extras.getInt("animation_rate")));
      if (extras.containsKey("battery_threshold"))
        e.putInt(
            "battery_threshold", Math.max(5, Math.min(50, extras.getInt("battery_threshold"))));
      if (extras.containsKey("battery_rate"))
        e.putInt("battery_rate", Config.validRate(extras.getInt("battery_rate")));
      if (extras.containsKey("refresh_cap_rate"))
        e.putInt("refresh_cap_rate", Config.validRate(extras.getInt("refresh_cap_rate")));
      for (String key : new String[] {"lock_rate", "camera_rate", "shade_rate", "launcher_rate"})
        if (extras.containsKey(key)) e.putInt(key, validSurfaceRate(extras.getInt(key)));
      if (extras.containsKey("apps")) {
        String s = extras.getString("apps", "");
        if (s.length() > 200000) throw new IllegalArgumentException("Too many packages");
        e.putString("apps", s);
      }
    }
    if (!e.commit()) throw new IllegalStateException("Cannot save configuration");
    getContext().getContentResolver().notifyChange(Config.URI, null);
    return Bundle.EMPTY;
  }

  private static int validSurfaceRate(int rate) {
    return rate == 0 || rate == 60 || rate == 90 || rate == 120
            || rate == 144 || rate == 165 || rate == 185
        ? rate
        : 0;
  }

  private Bundle readRefreshModeState() {
    Bundle state = new Bundle();
    state.putBoolean("active", prefs.getBoolean("refresh_mode_active", false));
    state.putBoolean("peak_present", prefs.getBoolean("refresh_mode_peak_present", false));
    state.putString("peak", prefs.getString("refresh_mode_peak", ""));
    state.putBoolean("user_present", prefs.getBoolean("refresh_mode_user_present", false));
    state.putString("user", prefs.getString("refresh_mode_user", ""));
    return state;
  }

  @Override
  public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    return null;
  }

  @Override
  public String getType(Uri u) {
    return "vnd.android.cursor.item/vnd.ltpoxcos.config";
  }

  @Override
  public Uri insert(Uri u, ContentValues v) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int update(Uri u, ContentValues v, String s, String[] a) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int delete(Uri u, String s, String[] a) {
    throw new UnsupportedOperationException();
  }
}
