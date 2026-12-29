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

  public static void main(String[] args) {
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
      "block_lift", "dark_visible", "hide_wallpaper", "fixed_brightness",
      "initial_dark", "initial_bright", "running_brightness", "fast_idle", "tables",
      "low_light", "video", "ime", "disable_ltpo", "battery_saver_cap", "gate144"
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
    for (String key : new String[] {"fixed", "dark", "bright", "multiplier"}) {
      int original = read(provider).getInt(key);
      writeInt(provider, key, original + 10);
      check(unsaved(read(provider)), key + " should be unsaved");
      check(changes(provider).equals(key), key + " should be the only listed change");
      writeInt(provider, key, original);
      check(!unsaved(read(provider)), key + " should be clean after reverting");
      check(changes(provider).isEmpty(), key + " should disappear after reverting");
    }
    writeInt(provider, "animation_rate", 120);
    provider.call("save_custom_profile", null, null);
    writeInt(provider, "animation_rate", 90);
    check(unsaved(read(provider)),
        "matching another preset must not hide changes to a saved Custom profile");
    provider.call("load_custom_profile", null, null);

    writeBoolean(provider, "refresh", false);
    writeBoolean(provider, "aod", true);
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
