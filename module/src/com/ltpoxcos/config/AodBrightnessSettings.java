package com.ltpoxcos;

import android.os.Bundle;

/** UI mode is separate from the stored adaptive overrides; legacy profiles retain their behavior. */
final class AodBrightnessSettings {
  static final String MODE = "aod_brightness_mode";
  static final int SYSTEM = 0, ADAPTIVE = 1, FIXED = 2;

  private AodBrightnessSettings() {}

  static int legacyMode(boolean fixed, boolean running, boolean dark, boolean bright) {
    return fixed ? FIXED : running || dark || bright ? ADAPTIVE : SYSTEM;
  }

  static int validMode(int mode) {
    return mode == ADAPTIVE || mode == FIXED ? mode : SYSTEM;
  }

  static int mode(Bundle state) {
    int stored = state.getInt(MODE, -1);
    if (stored != -1) return validMode(stored);
    return legacyMode(state.getBoolean("fixed_brightness"),
        state.getBoolean("running_brightness"), state.getBoolean("initial_dark"),
        state.getBoolean("initial_bright"));
  }

  static String label(int mode) {
    return mode == FIXED ? AodTexts.MODE_FIXED : mode == ADAPTIVE ? AodTexts.MODE_ADAPTIVE : AodTexts.MODE_SYSTEM;
  }

  static boolean enabled(Bundle state, String key) {
    int mode = mode(state);
    return "fixed_brightness".equals(key) ? mode == FIXED
        : mode == ADAPTIVE && state.getBoolean(key);
  }

  // The actual controls, not their legacy storage flags, are the profile settings.
  static final String[] PROFILE_KEYS = {MODE, "fixed", "multiplier", "dark", "bright"};

  static boolean isStoredKey(String key) {
    switch (key) {
      case MODE:
      case "fixed_brightness":
      case "running_brightness":
      case "initial_dark":
      case "initial_bright":
      case "fixed":
      case "multiplier":
      case "dark":
      case "bright": return true;
      default: return false;
    }
  }

  static String sliderTitle(String key) {
    switch (key) {
      case "fixed": return AodTexts.FIXED_BRIGHTNESS;
      case "multiplier": return AodTexts.RUNNING_BRIGHTNESS;
      case "dark": return AodTexts.INITIAL_DARK;
      case "bright": return AodTexts.INITIAL_LIGHT;
      default: throw new IllegalArgumentException("Unknown brightness slider: " + key);
    }
  }

  /** Value shown by the slider, even when its mode is temporarily inactive. */
  static int profileValue(Bundle state, String key) {
    switch (key) {
      case MODE: return mode(state);
      case "fixed": return state.getInt(key, 80);
      case "multiplier": return state.getBoolean("running_brightness") ? state.getInt(key, 100) : 100;
      case "dark": return state.getBoolean("initial_dark") ? state.getInt(key, 80) : 0;
      case "bright": return state.getBoolean("initial_bright") ? state.getInt(key, 160) : 0;
      default: throw new IllegalArgumentException("Unknown brightness control: " + key);
    }
  }

  /** Compare only the destination/current mode's controls; neutral values subsume flags. */
  static boolean profileChanged(Bundle before, Bundle after, String key) {
    int selected = mode(after);
    boolean relevant = MODE.equals(key) || (selected == FIXED && "fixed".equals(key))
        || (selected == ADAPTIVE && ("multiplier".equals(key) || "dark".equals(key) || "bright".equals(key)));
    return relevant && profileValue(before, key) != profileValue(after, key);
  }

  /** Applying a profile must not overwrite remembered settings for an inactive mode or Auto. */
  static boolean restoreKey(Bundle saved, String key) {
    if (MODE.equals(key)) return true;
    if (mode(saved) == FIXED) return "fixed".equals(key);
    if (mode(saved) != ADAPTIVE) return false;
    switch (key) {
      case "running_brightness":
      case "initial_dark":
      case "initial_bright": return true;
      case "multiplier": return saved.getBoolean("running_brightness");
      case "dark": return saved.getBoolean("initial_dark");
      case "bright": return saved.getBoolean("initial_bright");
      default: return false;
    }
  }

  /** No slider change is implied by choosing a mode. */
  static Bundle select(int mode) {
    Bundle update = new Bundle();
    update.putInt(MODE, validMode(mode));
    update.putString("preset", "custom");
    return update;
  }
}
