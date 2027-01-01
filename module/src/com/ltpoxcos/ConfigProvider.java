package com.ltpoxcos;

import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

/** Public read-only config; writes are restricted to this APK or platform Settings. */
public final class ConfigProvider extends ContentProvider {
  private static final String[] CUSTOM_PROFILE_BOOLEAN_KEYS = {
    "fast_idle",
    "tables",
    "low_light",
    "ime",
    "disable_ltpo",
    "battery_saver_cap",
    "gate144"
  };
  private static final String[] CUSTOM_PROFILE_INTEGER_KEYS = {
    "rate", "animation_rate", "unlock_rate", "lock_rate", "camera_rate", "shade_rate", "launcher_rate", VideoMode.KEY
  };
  private static final String[] PRESERVED_PROFILE_BOOLEAN_KEYS = {
    "refresh", "app_policies", "aod", "panoramic", "all_day", "block_tap", "block_lift",
    "dark_visible", "hide_wallpaper", "shorten_initial_aod", "partial_aod_light", "fixed_brightness", "initial_dark",
    "initial_bright", "running_brightness"
  };
  private static final String[] PRESERVED_PROFILE_INTEGER_KEYS = {
    "fixed", "dark", "bright", "multiplier", AodBrightnessSettings.MODE
  };
  // Explicit allowlist of saved display/AOD settings and derived profile flags.
  // Never export app lists or transient shade state as saved configuration.
  private static final String[] DIAGNOSTIC_CONFIG_KEYS = {
    "refresh", "low_light", "tables", "fast_idle", "ime", "video", VideoMode.KEY, "menu", "disable_ltpo",
    "bulk_apps", "gate144", "aod", "panoramic", "all_day", "block_tap", "dark_visible",
    "initial_dark", "initial_bright", "running_brightness", "hide_wallpaper", "block_lift",
    "fixed_brightness", "app_policies", "refresh_cap", "battery_saver_cap", "lock_camera_120",
    "shorten_initial_aod", "partial_aod_light", "rate", "lock_rate",
    "camera_rate", "shade_rate", "launcher_rate", "animation_rate", "unlock_rate", "preset",
    "dark", "bright", "multiplier", AodBrightnessSettings.MODE, "fixed", "battery_threshold",
    "battery_rate", "refresh_cap_rate", "custom_profile_saved", "custom_profile_matches",
    "profile_matches_preset", "profile_baseline", "profile_unsaved"
  };
  private android.content.SharedPreferences prefs;
  private static volatile boolean shadeOpen;

  private boolean canWriteDiagnostics(String source) {
    int uid = Binder.getCallingUid();
    if (uid == 1000) return true;
    String pkg =
        "systemui".equals(source) ? "com.android.systemui"
            : "aod".equals(source) ? "com.oplus.aod" : null;
    if (pkg == null) return false;
    try {
      ApplicationInfo app = getContext().getPackageManager().getApplicationInfo(pkg, 0);
      // OEM components may have a dedicated UID. Only their installed system package may
      // write its own report, never a regular app or another diagnostics source.
      return app.uid == uid
          && (app.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
    } catch (Exception ignored) {
      return false;
    }
  }

  @Override
  public boolean onCreate() {
    prefs = getContext().createDeviceProtectedStorageContext().getSharedPreferences("display", 0);
    migrateAnimationRate();
    migrateSurfaceRates();
    migrateUnlockAndAppRates();
    migrateVideoMode();
    migrateCustomProfile();
    migratePreservedProfileSettings();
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

  private void migrateUnlockAndAppRates() {
    SharedPreferences.Editor e = prefs.edit();
    if (!prefs.contains("unlock_rate")) {
      String preset = prefs.getString("preset", "custom");
      e.putInt("unlock_rate", Config.isPreset(preset) ? Config.preset(preset).getInt("unlock_rate")
          : Math.min(Config.validRate(prefs.getInt("rate", 165)), 165));
      if ("balanced".equals(preset) && prefs.getInt("animation_rate", 90) == 165)
        e.putInt("animation_rate", 120);
    }
    if (prefs.getBoolean("custom_profile_saved", false) && !prefs.contains("custom_profile_unlock_rate"))
      e.putInt("custom_profile_unlock_rate", Math.min(Config.validRate(prefs.getInt("custom_profile_rate", 165)), 165));
    String old = prefs.getString("app_profiles", "");
    String migrated = AppProfiles.adaptiveOnly(old);
    if (!old.equals(migrated)) e.putString("app_profiles", migrated);
    if (!e.commit()) throw new IllegalStateException("Cannot migrate unlock/app rates");
  }

  private void migrateVideoMode() {
    SharedPreferences.Editor e = prefs.edit();
    for (String prefix : new String[] {"", "custom_profile_"}) {
      if (!prefix.isEmpty() && !prefs.getBoolean("custom_profile_saved", false)) continue;
      if (!prefs.contains(prefix + VideoMode.KEY))
        e.putInt(prefix + VideoMode.KEY, prefs.getBoolean(prefix + "video", true)
            ? VideoMode.BATTERY : VideoMode.SYSTEM);
    }
    if (!e.commit()) throw new IllegalStateException("Cannot migrate video mode");
  }

  private void writeVideoMode(SharedPreferences.Editor editor, int value) {
    int mode = VideoMode.valid(value);
    editor.putInt(VideoMode.KEY, mode);
    // Keep the legacy boolean synchronized for older APKs; the mode is authoritative.
    editor.putBoolean("video", mode != VideoMode.SYSTEM);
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
    editor.putBoolean("custom_profile_video", VideoMode.mode(current) != VideoMode.SYSTEM);
    savePreservedProfileSettings(editor, "custom_profile_", current);
    editor.putBoolean("custom_profile_match_app_policies", current.getBoolean("app_policies"));
    editor.putBoolean("custom_profile_saved", true);
    if (selectCustom) {
      editor.putString("preset", "custom");
      editor.putString("profile_baseline", "custom");
    }
    if (!editor.commit()) throw new IllegalStateException("Cannot save custom profile");
  }

  private void savePreservedProfileSettings(
      android.content.SharedPreferences.Editor editor, String prefix, Bundle current) {
    for (String key : PRESERVED_PROFILE_BOOLEAN_KEYS)
      editor.putBoolean(prefix + key, current.getBoolean(key));
    for (String key : PRESERVED_PROFILE_INTEGER_KEYS)
      editor.putInt(prefix + key, current.getInt(key));
  }

  private void migratePreservedProfileSettings() {
    Bundle current = call("read", null, null);
    android.content.SharedPreferences.Editor editor = prefs.edit();
    boolean saved = prefs.getBoolean("custom_profile_saved", false);
    boolean changed = false;
    if (!prefs.contains("profile_baseline")) {
      editor.putString("profile_baseline", prefs.getString("preset", "custom"));
      changed = true;
    }
    for (String key : PRESERVED_PROFILE_BOOLEAN_KEYS) {
      if (!prefs.contains("preset_baseline_" + key)) {
        editor.putBoolean("preset_baseline_" + key, current.getBoolean(key));
        changed = true;
      }
      if (saved && !prefs.contains("custom_profile_" + key)) {
        editor.putBoolean("custom_profile_" + key, current.getBoolean(key));
        changed = true;
      }
    }
    for (String key : PRESERVED_PROFILE_INTEGER_KEYS) {
      if (!prefs.contains("preset_baseline_" + key)) {
        editor.putInt("preset_baseline_" + key, preservedMigrationValue(key, "preset_baseline_", current));
        changed = true;
      }
      if (saved && !prefs.contains("custom_profile_" + key)) {
        editor.putInt("custom_profile_" + key, preservedMigrationValue(key, "custom_profile_", current));
        changed = true;
      }
    }
    if (changed && !editor.commit()) throw new IllegalStateException("Cannot migrate profile settings");
  }

  private int preservedMigrationValue(String key, String prefix, Bundle current) {
    if (!AodBrightnessSettings.MODE.equals(key)) return current.getInt(key);
    // Existing saved profiles may differ from the live flags. Migrate each independently.
    return AodBrightnessSettings.legacyMode(
        prefs.getBoolean(prefix + "fixed_brightness", current.getBoolean("fixed_brightness")),
        prefs.getBoolean(prefix + "running_brightness", current.getBoolean("running_brightness")),
        prefs.getBoolean(prefix + "initial_dark", current.getBoolean("initial_dark")),
        prefs.getBoolean(prefix + "initial_bright", current.getBoolean("initial_bright")));
  }

  /** Raw stored brightness snapshot used for comparing the user-visible controls. */
  private Bundle savedBrightness(Bundle current, String prefix) {
    Bundle saved = new Bundle();
    for (String key : PRESERVED_PROFILE_BOOLEAN_KEYS)
      if (AodBrightnessSettings.isStoredKey(key))
        saved.putBoolean(key, prefs.getBoolean(prefix + key, current.getBoolean(key)));
    for (String key : PRESERVED_PROFILE_INTEGER_KEYS)
      if (AodBrightnessSettings.isStoredKey(key))
        saved.putInt(key, prefs.getInt(prefix + key, current.getInt(key)));
    return saved;
  }

  private boolean preservedProfileMatches(Bundle current, String prefix) {
    for (String key : PRESERVED_PROFILE_BOOLEAN_KEYS) {
      if (!AodBrightnessSettings.isStoredKey(key) && !profileBooleanMatches(current, key, prefix))
        return false;
    }
    for (String key : PRESERVED_PROFILE_INTEGER_KEYS) {
      if (!AodBrightnessSettings.isStoredKey(key) && !profileIntegerMatches(current, key, prefix, false))
        return false;
    }
    if (!prefs.contains(prefix + AodBrightnessSettings.MODE)) return false;
    int mode = AodBrightnessSettings.mode(current);
    if (mode != AodBrightnessSettings.validMode(prefs.getInt(prefix + AodBrightnessSettings.MODE, 0)))
      return false;
    if (mode == AodBrightnessSettings.SYSTEM) return true;
    Bundle saved = savedBrightness(current, prefix);
    for (String key : AodBrightnessSettings.PROFILE_KEYS)
      if (AodBrightnessSettings.profileChanged(saved, current, key)) return false;
    return true;
  }

  private boolean profileBooleanMatches(Bundle current, String key, String prefix) {
    String savedKey = prefix + key;
    if ("custom_profile_".equals(prefix) && "app_policies".equals(key)
        && prefs.contains("custom_profile_match_app_policies"))
      savedKey = "custom_profile_match_app_policies";
    return prefs.contains(savedKey)
        && current.getBoolean(key) == prefs.getBoolean(savedKey, false);
  }

  private boolean profileIntegerMatches(
      Bundle current, String key, String prefix, boolean presetOwned) {
    String savedKey = prefix + key;
    if (!prefs.contains(savedKey)) return false;
    int saved = prefs.getInt(savedKey, 0);
    if (presetOwned) {
      if ("rate".equals(key)) saved = Config.validRate(saved);
      else if ("animation_rate".equals(key)) saved = Config.validAnimationRate(saved);
      else if ("unlock_rate".equals(key)) saved = Config.validUnlockRate(saved);
      else if (VideoMode.KEY.equals(key)) saved = VideoMode.valid(saved);
      else saved = validSurfaceRate(saved);
    }
    return current.getInt(key) == saved;
  }

  private boolean customProfileMatches(Bundle current) {
    if (!prefs.getBoolean("custom_profile_saved", false)) return false;
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS)
      if (!profileBooleanMatches(current, key, "custom_profile_")) return false;
    for (String key : CUSTOM_PROFILE_INTEGER_KEYS)
      if (!profileIntegerMatches(current, key, "custom_profile_", true)) return false;
    return preservedProfileMatches(current, "custom_profile_");
  }

  private boolean matchesPreset(Bundle current, String name) {
    Bundle expected = Config.preset(name);
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS)
      if (current.getBoolean(key) != expected.getBoolean(key)) return false;
    for (String key : CUSTOM_PROFILE_INTEGER_KEYS)
      if (current.getInt(key) != expected.getInt(key)) return false;
    return preservedProfileMatches(current, "preset_baseline_");
  }

  private boolean matchesPreset(Bundle current) {
    return matchesPreset(current, "battery") || matchesPreset(current, "balanced") || matchesPreset(current, "performance");
  }

  /** Read-only preview of the values that applying a profile would change. */
  private Bundle profilePreview(String name, boolean baseline) {
    Bundle current = call("read", null, null);
    Bundle target = new Bundle(current);
    boolean preset = Config.isPreset(name);
    if (!preset && (!"custom".equals(name) || !prefs.getBoolean("custom_profile_saved", false)))
      return target;
    Bundle expected = preset ? Config.preset(name) : null;
    String prefix = preset ? "preset_baseline_" : "custom_profile_";
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS)
      target.putBoolean(key, preset ? expected.getBoolean(key) : prefs.getBoolean(prefix + key, "battery_saver_cap".equals(key) ? prefs.getBoolean("battery_profile", false) : Config.defaultOn(key)));
    for (String key : CUSTOM_PROFILE_INTEGER_KEYS) {
      int value = preset ? expected.getInt(key) : prefs.getInt(prefix + key,
          "rate".equals(key) || "unlock_rate".equals(key) ? 165 : "animation_rate".equals(key) ? 90 : 0);
      if (!preset && "shade_rate".equals(key) && !prefs.contains(prefix + key)) continue;
      target.putInt(key, "rate".equals(key) ? Config.validRate(value) : "unlock_rate".equals(key)
          ? Config.validUnlockRate(value) : "animation_rate".equals(key) ? Config.validAnimationRate(value)
          : VideoMode.KEY.equals(key) ? VideoMode.valid(value) : validSurfaceRate(value));
    }
    if (!preset || baseline) {
      Bundle brightness = savedBrightness(current, prefix);
      for (String key : PRESERVED_PROFILE_BOOLEAN_KEYS) {
        if (!baseline && AodBrightnessSettings.isStoredKey(key)
            && !AodBrightnessSettings.restoreKey(brightness, key)) continue;
        String saved = prefix + key;
        if (baseline && !preset && "app_policies".equals(key) && prefs.contains("custom_profile_match_app_policies"))
          saved = "custom_profile_match_app_policies";
        if (prefs.contains(saved)) target.putBoolean(key, prefs.getBoolean(saved, false));
      }
      for (String key : PRESERVED_PROFILE_INTEGER_KEYS) {
        if (!baseline && AodBrightnessSettings.isStoredKey(key)
            && !AodBrightnessSettings.restoreKey(brightness, key)) continue;
        if (prefs.contains(prefix + key)) target.putInt(key, prefs.getInt(prefix + key, 0));
      }
    }
    target.putBoolean("video", VideoMode.mode(target) != VideoMode.SYSTEM);
    return target;
  }

  private Bundle profileChanges() {
    Bundle result = new Bundle();
    Bundle current = call("read", null, null);
    String baseline = prefs.getString("profile_baseline", prefs.getString("preset", "custom"));
    boolean preset = Config.isPreset(baseline);
    if (!preset && !prefs.getBoolean("custom_profile_saved", false)) {
      result.putBoolean("baseline_missing", true);
      return result;
    }
    Bundle expected = preset ? Config.preset(baseline) : null;
    String prefix = preset ? "preset_baseline_" : "custom_profile_";
    StringBuilder changes = new StringBuilder();
    for (String key : CUSTOM_PROFILE_BOOLEAN_KEYS)
      if (preset ? current.getBoolean(key) != expected.getBoolean(key)
          : !profileBooleanMatches(current, key, prefix)) appendProfileChange(changes, key);
    for (String key : CUSTOM_PROFILE_INTEGER_KEYS)
      if (preset ? current.getInt(key) != expected.getInt(key)
          : !profileIntegerMatches(current, key, prefix, true)) appendProfileChange(changes, key);
    for (String key : PRESERVED_PROFILE_BOOLEAN_KEYS)
      if (!AodBrightnessSettings.isStoredKey(key) && !profileBooleanMatches(current, key, prefix))
        appendProfileChange(changes, key);
    for (String key : PRESERVED_PROFILE_INTEGER_KEYS)
      if (!AodBrightnessSettings.isStoredKey(key) && !profileIntegerMatches(current, key, prefix, false))
        appendProfileChange(changes, key);
    Bundle saved = savedBrightness(current, prefix);
    for (String key : AodBrightnessSettings.PROFILE_KEYS)
      if (AodBrightnessSettings.profileChanged(saved, current, key))
        appendProfileChange(changes, key);
    result.putString("changes", changes.toString());
    return result;
  }

  private static void appendProfileChange(StringBuilder changes, String key) {
    if (changes.length() > 0) changes.append(';');
    changes.append(key);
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
    writeVideoMode(editor, prefs.getInt("custom_profile_" + VideoMode.KEY, VideoMode.BATTERY));
    editor.putInt("rate", Config.validRate(prefs.getInt("custom_profile_rate", 165)));
    editor.putInt("unlock_rate", Config.validUnlockRate(prefs.getInt("custom_profile_unlock_rate", 165)));
    editor.putInt(
        "animation_rate",
        Config.validAnimationRate(prefs.getInt("custom_profile_animation_rate", 90)));
    for (String key : new String[] {"lock_rate", "camera_rate", "shade_rate", "launcher_rate"}) {
      String savedKey = "custom_profile_" + key;
      if ("shade_rate".equals(key) && !prefs.contains(savedKey)) continue;
      editor.putInt(key, validSurfaceRate(prefs.getInt(savedKey, 0)));
    }
    // The chosen mode restores its own controls; other modes remain remembered locally.
    Bundle brightness = savedBrightness(call("read", null, null), "custom_profile_");
    for (String key : PRESERVED_PROFILE_BOOLEAN_KEYS) {
      if (AodBrightnessSettings.isStoredKey(key) && !AodBrightnessSettings.restoreKey(brightness, key))
        continue;
      String savedKey = "custom_profile_" + key;
      if (prefs.contains(savedKey)) editor.putBoolean(key, prefs.getBoolean(savedKey, false));
    }
    for (String key : PRESERVED_PROFILE_INTEGER_KEYS) {
      if (AodBrightnessSettings.isStoredKey(key) && !AodBrightnessSettings.restoreKey(brightness, key))
        continue;
      String savedKey = "custom_profile_" + key;
      if (prefs.contains(savedKey)) editor.putInt(key, prefs.getInt(savedKey, 0));
    }
    if (prefs.contains("custom_profile_app_policies"))
      editor.putBoolean(
          "custom_profile_match_app_policies", prefs.getBoolean("custom_profile_app_policies", false));
    editor.putString("preset", "custom");
    editor.putString("profile_baseline", "custom");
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
      b.putInt(VideoMode.KEY, VideoMode.valid(prefs.getInt(VideoMode.KEY, VideoMode.BATTERY)));
      b.putBoolean("video", b.getInt(VideoMode.KEY) != VideoMode.SYSTEM);
      b.putInt("rate", Config.validRate(prefs.getInt("rate", 165)));
      b.putInt("lock_rate", validSurfaceRate(prefs.getInt("lock_rate", 0)));
      b.putInt("camera_rate", validSurfaceRate(prefs.getInt("camera_rate", 0)));
      b.putInt("shade_rate", validSurfaceRate(prefs.getInt("shade_rate", 0)));
      b.putInt("launcher_rate", validSurfaceRate(prefs.getInt("launcher_rate", 0)));
      b.putInt("animation_rate", Config.validAnimationRate(prefs.getInt("animation_rate", 90)));
      b.putInt("unlock_rate", Config.validUnlockRate(prefs.getInt("unlock_rate", 165)));
      b.putString("preset", prefs.getString("preset", "custom"));
      b.putInt("dark", prefs.getInt("dark", 80));
      b.putInt("bright", prefs.getInt("bright", 160));
      b.putInt("multiplier", prefs.getInt("multiplier", 100));
      b.putInt(AodBrightnessSettings.MODE, AodBrightnessSettings.validMode(
          prefs.getInt(AodBrightnessSettings.MODE, AodBrightnessSettings.mode(b))));
      b.putInt("fixed", Math.max(2, Math.min(255, prefs.getInt("fixed", 80))));
      b.putInt(
          "battery_threshold", Math.max(5, Math.min(50, prefs.getInt("battery_threshold", 20))));
      b.putInt("battery_rate", Config.validRate(prefs.getInt("battery_rate", 120)));
      b.putInt("refresh_cap_rate", Config.validRate(prefs.getInt("refresh_cap_rate", 120)));
      b.putBoolean("custom_profile_saved", prefs.getBoolean("custom_profile_saved", false));
      b.putBoolean("custom_profile_matches", customProfileMatches(b));
      b.putBoolean("profile_matches_preset", matchesPreset(b));
      String baseline = prefs.getString("profile_baseline", prefs.getString("preset", "custom"));
      b.putString("profile_baseline", baseline);
      b.putBoolean(
          "profile_unsaved",
          Config.isPreset(baseline)
              ? !matchesPreset(b, baseline)
              : !customProfileMatches(b));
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
      // Reuse the normal validated configuration snapshot. A configuration read failure
      // must not discard the independently stored component reports.
      try {
        Bundle config = call("read", null, null);
        String[] values = new String[DIAGNOSTIC_CONFIG_KEYS.length];
        for (int i = 0; i < DIAGNOSTIC_CONFIG_KEYS.length; i++) {
          Object value = config.get(DIAGNOSTIC_CONFIG_KEYS[i]);
          if (value == null) throw new IllegalStateException("Missing diagnostic configuration key");
          values[i] = String.valueOf(value);
        }
        b.putStringArray("configuration_keys", DIAGNOSTIC_CONFIG_KEYS.clone());
        b.putStringArray("configuration_values", values);
      } catch (RuntimeException error) {
        android.util.Log.w("LTPO-X", "Cannot read diagnostic configuration", error);
      }
      return b;
    }
    if ("profile_preview".equals(method) || "profile_baseline_preview".equals(method)) {
      if (Binder.getCallingUid() != android.os.Process.myUid())
        throw new SecurityException("Profile previews are restricted to this app");
      return profilePreview(arg, "profile_baseline_preview".equals(method));
    }
    if ("profile_changes".equals(method)) {
      if (Binder.getCallingUid() != android.os.Process.myUid())
        throw new SecurityException("Profile changes are restricted to this app");
      return profileChanges();
    }
    if ("diagnostics_write".equals(method)) {
      if (!"system_server".equals(arg) && !"systemui".equals(arg) && !"aod".equals(arg))
        throw new IllegalArgumentException("Unsupported diagnostics source");
      if (!canWriteDiagnostics(arg))
        throw new SecurityException("Diagnostics can only be reported by their system component");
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
      if ("system_server".equals(arg)) BootNotification.onSystemReport(getContext(), status);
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
    if ("aod_tap_override".equals(method)) {
      // Only the installed SystemUI/system UID can manage this fixed, owner-user journal.
      if (!canWriteDiagnostics("systemui"))
        throw new SecurityException("AOD tap override is restricted to SystemUI");
      final String key = "aod_tap_override_original";
      if ("claim".equals(arg)) {
        String original = extras == null ? null : extras.getString("original", null);
        if (!"0".equals(original) && !"1".equals(original))
          throw new IllegalArgumentException("Invalid native tap setting");
        boolean claimed = !prefs.contains(key);
        if (claimed && !prefs.edit().putString(key, original).commit())
          throw new IllegalStateException("Cannot save native tap setting");
        Bundle state = new Bundle();
        state.putBoolean("claimed", claimed);
        return state;
      }
      if ("disown".equals(arg)) {
        // Keep the activation journal, but relinquish restoration after an external change.
        if (prefs.contains(key) && !prefs.edit().putString(key, "0").commit())
          throw new IllegalStateException("Cannot update native tap setting journal");
        return Bundle.EMPTY;
      }
      if ("clear".equals(arg)) {
        if (prefs.contains(key) && !prefs.edit().remove(key).commit())
          throw new IllegalStateException("Cannot clear native tap setting journal");
        return Bundle.EMPTY;
      }
      if ("read".equals(arg)) {
        Bundle state = new Bundle();
        state.putString("original", prefs.getString(key, null));
        return state;
      }
      throw new IllegalArgumentException("Unsupported AOD tap override operation");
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
      e.putString("app_profiles", AppProfiles.adaptiveOnly(encoded));
      if (!prefs.getBoolean("app_policies", Config.defaultOn("app_policies"))) {
        // External policy selection must not modify the saved Custom profile or mark it dirty.
        if (prefs.getBoolean("custom_profile_saved", false)
            && !prefs.getBoolean(
                "custom_profile_match_app_policies",
                prefs.getBoolean("custom_profile_app_policies", false)))
          e.putBoolean("custom_profile_match_app_policies", true);
        if (!prefs.getBoolean("preset_baseline_app_policies", false))
          e.putBoolean("preset_baseline_app_policies", true);
      }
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
    if (owner && Config.isPreset(extras.getString("preset", ""))) {
      savePreservedProfileSettings(e, "preset_baseline_", call("read", null, null));
      e.putString("profile_baseline", extras.getString("preset", ""));
    }
    if (owner) {
      if (extras.containsKey(VideoMode.KEY)) writeVideoMode(e, extras.getInt(VideoMode.KEY));
      else if (extras.containsKey("video")) writeVideoMode(e, extras.getBoolean("video") ? VideoMode.BATTERY : VideoMode.SYSTEM);
      if (extras.containsKey(AodBrightnessSettings.MODE))
        e.putInt(AodBrightnessSettings.MODE,
            AodBrightnessSettings.validMode(extras.getInt(AodBrightnessSettings.MODE)));
      for (String k : new String[] {"dark", "bright", "multiplier", "fixed"})
        if (extras.containsKey(k))
          e.putInt(
              k,
              Math.max(
                  k.equals("multiplier") ? 25 : k.equals("fixed") ? 2 : 1,
                  Math.min(k.equals("multiplier") ? 300 : 255, extras.getInt(k))));
      if (extras.containsKey("unlock_rate"))
        e.putInt("unlock_rate", Config.validUnlockRate(extras.getInt("unlock_rate")));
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
