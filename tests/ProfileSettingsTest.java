package com.ltpoxcos;

import android.os.Binder;
import android.os.Bundle;

public final class ProfileSettingsTest {
  private static void check(boolean value, String message) {
    if (!value) throw new AssertionError(message);
  }

  private static Bundle read(ConfigProvider provider) {
    return provider.call("read", null, null);
  }

  private static void writeBoolean(ConfigProvider provider, String key, boolean value) {
    Bundle update = new Bundle();
    update.putBoolean(key, value);
    update.putString("preset", "custom");
    provider.call("write", null, update);
  }

  private static void writeInt(ConfigProvider provider, String key, int value) {
    Bundle update = new Bundle();
    update.putInt(key, value);
    update.putString("preset", "custom");
    provider.call("write", null, update);
  }

  private static boolean unsaved(Bundle state) {
    return state.getBoolean("profile_unsaved");
  }

  private static String changes(ConfigProvider provider) {
    return provider.call("profile_changes", null, null).getString("changes", "");
  }

  private static void verifyBrightnessModes() {
    // All legacy flag combinations preserve the original fixed priority.
    String[] keys = {"fixed_brightness", "running_brightness", "initial_dark", "initial_bright"};
    for (int mask = 0; mask < 16; mask++) {
      Bundle legacy = new Bundle();
      legacy.putBoolean("aod", true);
      for (int i = 0; i < keys.length; i++) legacy.putBoolean(keys[i], (mask & (1 << i)) != 0);
      Config.previewProfiles(legacy);
      boolean fixed = (mask & 1) != 0;
      check(Config.aod(keys[0]) == fixed, "legacy fixed " + mask);
      for (int i = 1; i < keys.length; i++)
        check(Config.aod(keys[i]) == (!fixed && (mask & (1 << i)) != 0),
            "legacy adaptive " + mask + "/" + i);
    }
    ConfigProvider p = new ConfigProvider();
    p.getContext().prefs.edit().putBoolean("aod", true)
        .putBoolean("running_brightness", true).putInt("multiplier", 170)
        .putBoolean("initial_dark", true).putInt("dark", 48).commit();
    check(p.onCreate(), "brightness provider initialization");
    check(read(p).getInt(AodBrightnessSettings.MODE) == AodBrightnessSettings.ADAPTIVE,
        "legacy live adaptive mode");
    check(!unsaved(read(p)), "legacy migration must not dirty matching profile");
    p.call("save_custom_profile", null, null);
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.FIXED));
    Config.previewProfiles(read(p));
    check(Config.aod("fixed_brightness") && !Config.aod("running_brightness")
        && !Config.aod("initial_dark"), "fixed masks adaptive without erasing");
    check(read(p).getBoolean("running_brightness") && read(p).getInt("multiplier") == 170
        && read(p).getBoolean("initial_dark") && read(p).getInt("dark") == 48, "stored adaptive retained");
    check(changes(p).equals(AodBrightnessSettings.MODE), "mode is the only changed preference");
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.SYSTEM));
    Config.previewProfiles(read(p));
    for (String key : keys) check(!Config.aod(key), "native mode disables " + key);
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.ADAPTIVE));
    Config.previewProfiles(read(p));
    check(Config.aod("running_brightness") && Config.aod("initial_dark") && !Config.aod("fixed_brightness"),
        "adaptive returns to prior settings");
    check(!unsaved(read(p)), "round trip returns to saved profile");
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.SYSTEM));
    check(p.call("profile_preview", "custom", null).getInt(AodBrightnessSettings.MODE) == 1, "saved preview mode");
    p.call("load_custom_profile", null, null);
    check(read(p).getInt(AodBrightnessSettings.MODE) == 1 && !unsaved(read(p)), "restore saved mode");
    p.call("write", null, Config.preset("balanced"));
    check(read(p).getInt(AodBrightnessSettings.MODE) == 1 && !unsaved(read(p)), "built-in preserves mode");
    writeBoolean(p, "aod", false);
    Config.previewProfiles(read(p));
    for (String key : keys) check(!Config.aod(key), "master disables " + key);
    writeBoolean(p, "aod", true);
    Bundle bad = new Bundle();
    bad.putInt(AodBrightnessSettings.MODE, 99);
    p.call("write", null, bad);
    check(read(p).getInt(AodBrightnessSettings.MODE) == 0, "invalid mode fails closed");

    // Distinct saved legacy profile and live mode are migrated from their own flag values.
    ConfigProvider old = new ConfigProvider();
    old.getContext().prefs.edit().putBoolean("custom_profile_saved", true)
        .putBoolean("fixed_brightness", false).putBoolean("initial_dark", true)
        .putBoolean("custom_profile_fixed_brightness", true)
        .putBoolean("custom_profile_initial_dark", false)
        .putBoolean("preset_baseline_fixed_brightness", false)
        .putBoolean("preset_baseline_initial_dark", false)
        .putBoolean("preset_baseline_running_brightness", false)
        .putBoolean("preset_baseline_initial_bright", false).commit();
    check(old.onCreate(), "old separate profile init");
    check(read(old).getInt(AodBrightnessSettings.MODE) == 1, "old live adaptive");
    check(old.call("profile_preview", "custom", null).getInt(AodBrightnessSettings.MODE) == 2, "old saved fixed");
    check(old.call("profile_baseline_preview", "balanced", null).getInt(AodBrightnessSettings.MODE) == 0,
        "old preset native");
    System.out.println("PASS legacy brightness combinations, mode gating, profile migration and mode restoration");
    Config.previewProfiles(new Bundle());
  }

  private static void verifyActiveBrightnessComparison() {
    ConfigProvider p = new ConfigProvider();
    check(p.onCreate(), "brightness comparison initialization");
    writeBoolean(p, "aod", true);
    p.call("save_custom_profile", null, null);
    check(!unsaved(read(p)), "native mode initially clean");

    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.ADAPTIVE));
    check(changes(p).equals(AodBrightnessSettings.MODE), "mode alone changes");
    // Match the AOD panel's atomic slider update. Only one visible setting changes.
    Bundle slider = new Bundle();
    slider.putInt("multiplier", 25);
    slider.putBoolean("running_brightness", true);
    slider.putInt(AodBrightnessSettings.MODE, AodBrightnessSettings.ADAPTIVE);
    p.call("write", null, slider);
    check(changes(p).equals(AodBrightnessSettings.MODE + ";multiplier"),
        "one running brightness row, plus mode");
    writeInt(p, "dark", 96);
    check(!changes(p).contains("dark"), "Auto initial brightness ignores remembered level");
    writeBoolean(p, "initial_dark", true);
    check(changes(p).equals(AodBrightnessSettings.MODE + ";multiplier;dark"),
        "Auto to absolute is one initial brightness change");
    Bundle before = p.call("profile_baseline_preview", "custom", null);
    Bundle after = read(p);
    check(AodBrightnessSettings.profileValue(before, "dark") == 0
        && AodBrightnessSettings.profileValue(after, "dark") == 96
        && AodBrightnessSettings.profileChanged(before, after, "dark"), "Auto comparison uses visible value");
    check(AodBrightnessSettings.sliderTitle("multiplier").equals("Running brightness")
        && AodBrightnessSettings.sliderTitle("dark").equals("Initial brightness (dark)"),
        "comparison shares the slider title");
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.FIXED));
    writeInt(p, "fixed", 120);
    check(changes(p).equals(AodBrightnessSettings.MODE + ";fixed"),
        "Fixed mode hides all adaptive differences");
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.SYSTEM));
    check(!unsaved(read(p)) && changes(p).isEmpty(), "native ignores all inactive slider edits");
    check(read(p).getInt("multiplier") == 25 && read(p).getInt("dark") == 96
        && read(p).getInt("fixed") == 120, "inactive edits remain remembered");
    writeBoolean(p, "fixed_brightness", true);
    check(!unsaved(read(p)), "legacy fixed flag never creates an independent change");
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.ADAPTIVE));
    Bundle nativePreview = p.call("profile_preview", "custom", null);
    check(nativePreview.getInt(AodBrightnessSettings.MODE) == 0
        && nativePreview.getInt("multiplier") == 25 && nativePreview.getInt("fixed") == 120,
        "native profile preview preserves dormant controls");
    p.call("load_custom_profile", null, null);
    check(!unsaved(read(p)) && read(p).getInt("multiplier") == 25
        && read(p).getInt("fixed") == 120 && read(p).getBoolean("initial_dark"),
        "applying native profile preserves dormant controls");

    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.ADAPTIVE));
    writeBoolean(p, "initial_dark", false);
    p.call("save_custom_profile", null, null);
    writeInt(p, "dark", 144);
    writeInt(p, "fixed", 160);
    check(!unsaved(read(p)), "Auto and inactive Fixed values do not dirty Adaptive");
    writeInt(p, "multiplier", 100);
    check(changes(p).equals("multiplier"), "multiplier changed to native");
    writeBoolean(p, "running_brightness", false);
    check(changes(p).equals("multiplier"), "legacy toggle is never a separate row");
    writeBoolean(p, "initial_dark", true);
    check(changes(p).equals("multiplier;dark"), "only active sliders are listed");
    Bundle adaptivePreview = p.call("profile_preview", "custom", null);
    check(adaptivePreview.getInt("multiplier") == 25 && !adaptivePreview.getBoolean("initial_dark")
        && adaptivePreview.getInt("dark") == 144 && adaptivePreview.getInt("fixed") == 160,
        "adaptive preview restores active slider and Auto, preserves hidden values");
    p.call("load_custom_profile", null, null);
    check(!unsaved(read(p)) && read(p).getInt("multiplier") == 25
        && !read(p).getBoolean("initial_dark") && read(p).getInt("dark") == 144
        && read(p).getInt("fixed") == 160, "adaptive restore matches preview");
    writeInt(p, "multiplier", 100);
    p.call("save_custom_profile", null, null);
    writeBoolean(p, "running_brightness", false);
    check(!unsaved(read(p)) && changes(p).isEmpty(), "enabled 100% and disabled multiplier are equivalent");

    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.FIXED));
    p.call("save_custom_profile", null, null);
    p.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.ADAPTIVE));
    writeInt(p, "multiplier", 190);
    writeBoolean(p, "running_brightness", true);
    writeInt(p, "fixed", 200);
    Bundle fixedPreview = p.call("profile_preview", "custom", null);
    check(fixedPreview.getInt("fixed") == 160 && fixedPreview.getInt("multiplier") == 190,
        "fixed preview restores only fixed slider");
    p.call("load_custom_profile", null, null);
    check(read(p).getInt("fixed") == 160 && read(p).getInt("multiplier") == 190
        && !unsaved(read(p)), "fixed restore preserves adaptive edits");
    p.call("write", null, Config.preset("balanced"));
    writeInt(p, "multiplier", 210);
    check(!unsaved(read(p)), "built-in baseline ignores inactive mode changes");
    writeInt(p, "fixed", 180);
    check(changes(p).equals("fixed"), "built-in baseline tracks active mode change");
    System.out.println("PASS mode-aware profile comparison, Auto, identity multiplier and active-only restore");
  }

  private static void verifyVideoModes() {
    ConfigProvider legacy = new ConfigProvider();
    legacy.getContext().prefs.edit().putBoolean("video", false).commit();
    check(legacy.onCreate(), "legacy video provider");
    check(read(legacy).getInt(VideoMode.KEY) == VideoMode.SYSTEM, "legacy Off migrates to System");
    check(!unsaved(read(legacy)), "migration preserves clean profile");
    legacy.call("write", null, VideoMode.select(VideoMode.CINEMA));
    check(read(legacy).getInt(VideoMode.KEY) == VideoMode.CINEMA, "Cinema persists");
    check(legacy.onCreate() && read(legacy).getInt(VideoMode.KEY) == VideoMode.CINEMA,
        "migration is idempotent");
    Config.previewProfiles(read(legacy));
    check(Config.videoMode() == VideoMode.CINEMA, "Cinema snapshot");
    writeBoolean(legacy, "refresh", false);
    Config.previewProfiles(read(legacy));
    check(Config.videoMode() == VideoMode.SYSTEM, "master off disables video override");
    ConfigProvider fresh = new ConfigProvider();
    check(fresh.onCreate() && read(fresh).getInt(VideoMode.KEY) == VideoMode.BATTERY,
        "fresh install uses legacy default Battery");
    String[] presets = {"battery", "balanced", "performance"};
    int[] modes = {VideoMode.BATTERY, VideoMode.CINEMA, VideoMode.SYSTEM};
    for (int i = 0; i < presets.length; i++) {
      String preset = presets[i];
      int mode = modes[i];
      Bundle definition = Config.preset(preset);
      check(definition.getInt(VideoMode.KEY) == mode, preset + " video mode definition");
      Bundle preview = fresh.call("profile_preview", preset, null);
      check(preview.getInt(VideoMode.KEY) == mode, preset + " preview");
      check(preview.getBoolean("video") == (mode != VideoMode.SYSTEM), preset + " preview legacy flag");
      fresh.call("write", null, definition);
      check(read(fresh).getInt(VideoMode.KEY) == mode, preset + " applied mode");
      check(read(fresh).getBoolean("video") == (mode != VideoMode.SYSTEM), preset + " legacy flag");
      check(!unsaved(read(fresh)), preset + " baseline is clean");
      check(fresh.onCreate() && read(fresh).getInt(VideoMode.KEY) == mode, preset + " survives provider restart");
    }
    // Updating the APK must not silently overwrite an existing user's selected video mode.
    fresh.call("write", null, VideoMode.select(VideoMode.BATTERY));
    check(fresh.onCreate() && read(fresh).getInt(VideoMode.KEY) == VideoMode.BATTERY,
        "existing explicit preference retained until preset reapplied");
    check(changes(fresh).contains(VideoMode.KEY), "existing preset mismatch is visible");
    fresh.call("write", null, Config.preset("performance"));
    check(read(fresh).getInt(VideoMode.KEY) == VideoMode.SYSTEM && !unsaved(read(fresh)),
        "reapplying performance restores System default");
    writeInt(fresh, VideoMode.KEY, 99);
    check(read(fresh).getInt(VideoMode.KEY) == VideoMode.SYSTEM, "invalid mode yields System");
  }

  public static void main(String[] args) {
    verifyBrightnessModes();
    verifyVideoModes();
    verifyActiveBrightnessComparison();
    ConfigProvider unlockLegacy = new ConfigProvider();
    unlockLegacy.getContext().prefs.edit().putInt("rate", 144).putString("app_profiles", "com.test.one=f165;com.test.two=v90").commit();
    check(unlockLegacy.onCreate(), "unlockLegacy initialization");
    check(read(unlockLegacy).getInt("unlock_rate") == 144, "unlockLegacy unlock target");
    check(read(unlockLegacy).getString("app_profiles", "").equals("com.test.one=v165;com.test.two=v90"), "fixed migration");
    writeInt(unlockLegacy, "unlock_rate", 0);
    unlockLegacy.call("save_custom_profile", null, null);
    unlockLegacy.call("write", null, Config.preset("performance"));
    check(unlockLegacy.call("load_custom_profile", null, null).getInt("unlock_rate") == 0, "Off survives profile switching");
    ConfigProvider provider = new ConfigProvider();
    check(provider.onCreate(), "provider initialization");
    provider.call("write", null, Config.preset("balanced"));
    check(read(provider).getInt("rate") == 120, "Balanced maximum");
    check(read(provider).getInt("animation_rate") == 120, "Balanced animation");
    check("balanced".equals(read(provider).getString("profile_baseline", "")), "Balanced baseline");
    check(!unsaved(read(provider)), "Balanced initially clean");
    check(read(provider).getInt("unlock_rate") == 120, "Balanced unlock");
    String[] names = {"battery", "balanced", "performance"};
    int[] maximum = {90, 120, 165}, surface = {60, 90, 120};
    for (int i = 0; i < names.length; i++) {
      Bundle preview = provider.call("profile_preview", names[i], null);
      for (String key : new String[] {"rate", "launcher_rate", "animation_rate", "unlock_rate"})
        check(preview.getInt(key) == maximum[i], names[i] + " " + key);
      for (String key : new String[] {"lock_rate", "shade_rate"})
        check(preview.getInt(key) == surface[i], names[i] + " " + key);
      check(read(provider).getInt("rate") == 120, "preview must not apply settings");
    }
    Binder.uid = 54321;
    try { provider.call("profile_preview", "battery", null); throw new AssertionError("untrusted preview"); }
    catch (SecurityException expected) {} finally { Binder.uid = 12345; }
    writeInt(provider, "rate", 90);
    check(unsaved(read(provider)), "Balanced edits tracked");
    provider.call("write", null, Config.preset("balanced"));
    check(!unsaved(read(provider)), "Balanced reselect restores baseline");
    provider.call("write", null, Config.preset("battery"));
    check(read(provider).getInt("animation_rate") == 90, "Battery animation");
    provider.call("save_custom_profile", null, null);
    check("custom".equals(read(provider).getString("profile_baseline", "")),
        "saved Custom must be the baseline for reversion");
    // A previous installation may still contain this retired setting in all three stores.
    provider.getContext().prefs.edit().putBoolean("battery_only", true)
        .putBoolean("custom_profile_battery_only", false)
        .putBoolean("preset_baseline_battery_only", false).commit();
    check(!read(provider).containsKey("battery_only"), "retired key must not be exposed");
    check(!unsaved(read(provider)) && changes(provider).isEmpty(), "retired key must not dirty profiles");
    check(!provider.call("profile_preview", "custom", null).containsKey("battery_only"), "retired key absent from preview");
    check(!provider.call("load_custom_profile", null, null).containsKey("battery_only"), "retired key absent from restored profile");
    String[] booleans = {
      "refresh", "app_policies", "aod", "panoramic", "all_day", "block_tap",
      "block_lift", "dark_visible", "hide_wallpaper", "fast_idle", "tables",
      "low_light", "ime", "disable_ltpo", "battery_saver_cap", "gate144"
    };
    for (String key : booleans) {
      boolean original = read(provider).getBoolean(key);
      writeBoolean(provider, key, !original);
      check(unsaved(read(provider)), key + " should be unsaved");
      check(changes(provider).equals(key), key + " should be the only listed change");
      writeBoolean(provider, key, original);
      check(!unsaved(read(provider)), key + " should be clean after reverting");
      check(changes(provider).isEmpty(), key + " should disappear after reverting");
    }
    for (String key : new String[] {
        "rate", "animation_rate", "unlock_rate", "lock_rate", "camera_rate", "shade_rate", "launcher_rate"}) {
      int original = read(provider).getInt(key);
      writeInt(provider, key, original == 60 ? 90 : 60);
      check(unsaved(read(provider)) && changes(provider).equals(key),
          key + " should be listed as a changed rate");
      writeInt(provider, key, original);
      check(!unsaved(read(provider)) && changes(provider).isEmpty(),
          key + " should disappear after reverting");
    }
    int video = read(provider).getInt(VideoMode.KEY);
    writeInt(provider, VideoMode.KEY, VideoMode.CINEMA);
    check(unsaved(read(provider)) && changes(provider).equals(VideoMode.KEY), "Cinema is a single profile change");
    provider.call("save_custom_profile", null, null);
    writeInt(provider, VideoMode.KEY, VideoMode.SYSTEM);
    check(!read(provider).getBoolean("video"), "System mode disables legacy video");
    check(provider.call("load_custom_profile", null, null).getInt(VideoMode.KEY) == VideoMode.CINEMA,
        "Custom profile restores Cinema");
    writeInt(provider, VideoMode.KEY, video);
    provider.call("save_custom_profile", null, null);
    writeInt(provider, "animation_rate", 120);
    provider.call("save_custom_profile", null, null);
    writeInt(provider, "animation_rate", 90);
    check(unsaved(read(provider)),
        "matching another preset must not hide changes to a saved Custom profile");
    provider.call("load_custom_profile", null, null);

    writeBoolean(provider, "refresh", false);
    writeBoolean(provider, "aod", true);
    provider.call("write", null, AodBrightnessSettings.select(AodBrightnessSettings.ADAPTIVE));
    writeBoolean(provider, "initial_dark", true);
    writeInt(provider, "dark", 100);
    writeBoolean(provider, "app_policies", false);
    provider.call("save_custom_profile", null, null);
    writeBoolean(provider, "refresh", true);
    writeBoolean(provider, "aod", false);
    writeInt(provider, "dark", 120);
    provider.call("write", null, Config.preset("performance"));
    Bundle state = read(provider);
    check(state.getBoolean("refresh") && !state.getBoolean("aod") && state.getInt("dark") == 120,
        "preset must preserve independent settings");
    check(state.getBoolean("profile_matches_preset"), "selected preset should be clean");
    writeInt(provider, "dark", 130);
    check(unsaved(read(provider)), "changes after preset selection should be unsaved");
    check("performance".equals(read(provider).getString("profile_baseline", "")),
        "edits based on a preset must not be mistaken for Custom reversion");
    check(changes(provider).equals("dark"), "preserved preset setting should be listed");
    writeInt(provider, "animation_rate", 90);
    check(changes(provider).equals("animation_rate;dark"),
        "preset-owned and preserved changes should both be listed");
    Bundle customPreview = provider.call("profile_preview", "custom", null);
    check(customPreview.getInt("dark") == 100 && !customPreview.getBoolean("refresh"), "Custom preview restores saved independent settings");
    check(read(provider).getInt("dark") == 130, "Custom preview is read only");
    provider.call("load_custom_profile", null, null);
    state = read(provider);
    check("custom".equals(state.getString("profile_baseline", "")),
        "restored Custom must become the reversion baseline");
    check(!state.getBoolean("refresh") && state.getBoolean("aod")
        && state.getInt("dark") == 100 && !state.getBoolean("app_policies"),
        "custom profile must restore all saved in-app settings");

    Binder.uid = 1000;
    Bundle selection = new Bundle();
    selection.putString("packages", "com.test.one");
    selection.putString("policy", "v90");
    provider.call("app_profile", null, selection);
    Binder.uid = 12345;
    check(read(provider).getBoolean("app_policies"), "external selection should enable policies");
    check(!unsaved(read(provider)), "external selection should not mark the profile unsaved");
    check(changes(provider).isEmpty(), "external selection should not be listed as a change");
    writeBoolean(provider, "app_policies", false);
    check(unsaved(read(provider)), "in-app switch should still be tracked");
    writeBoolean(provider, "app_policies", true);
    check(!unsaved(read(provider)), "reverting the in-app switch should be clean");
    provider.call("load_custom_profile", null, null);
    check(!read(provider).getBoolean("app_policies"),
        "external selection must not overwrite the saved Custom profile");
    check(!read(provider).getString("app_profiles", "").isEmpty(),
        "loading a profile must not alter external per-app selections");

    ConfigProvider noCustom = new ConfigProvider();
    noCustom.getContext().prefs.edit().putString("preset", "battery").commit();
    check(noCustom.onCreate(), "preset initialization");
    noCustom.call("write", null, Config.preset("battery"));
    writeBoolean(noCustom, "app_policies", false);
    check(unsaved(read(noCustom)), "global switch should be tracked without a Custom profile");
    noCustom.call("write", null, Config.preset("battery"));
    writeBoolean(noCustom, "aod", true);
    Binder.uid = 1000;
    noCustom.call("app_profile", null, selection);
    Binder.uid = 12345;
    check(unsaved(read(noCustom)), "external selection must not discard other unsaved changes");
    writeBoolean(noCustom, "aod", false);
    check(!unsaved(read(noCustom)), "external enable should not dirty a selected preset");

    Binder.uid = 54321;
    try {
      provider.call("profile_changes", null, null);
      throw new AssertionError("untrusted profile changes read allowed");
    } catch (SecurityException expected) {
    }
    Binder.uid = 12345;

    ConfigProvider missingBaseline = new ConfigProvider();
    missingBaseline.getContext().prefs.edit().putString("preset", "unknown").commit();
    check(missingBaseline.onCreate(), "missing baseline initialization");
    check(unsaved(read(missingBaseline))
            && missingBaseline.call("profile_changes", null, null).getBoolean("baseline_missing"),
        "missing custom baseline should be reported without inventing changes");

    ConfigProvider legacy = new ConfigProvider();
    legacy.getContext().prefs.edit()
        .putBoolean("custom_profile_saved", true)
        .putString("preset", "custom")
        .putBoolean("aod", true)
        .putBoolean("initial_dark", true)
        .putInt("dark", 130)
        .commit();
    check(legacy.onCreate(), "legacy initialization");
    writeBoolean(legacy, "aod", false);
    writeInt(legacy, "dark", 140);
    legacy.call("load_custom_profile", null, null);
    check(read(legacy).getBoolean("aod") && read(legacy).getInt("dark") == 130,
        "legacy Custom profiles should retain existing settings on upgrade");
    System.out.println("PASS in-app Custom profile tracking and external policy isolation");
  }
}
