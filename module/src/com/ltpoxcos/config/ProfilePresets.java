package com.ltpoxcos;

import android.os.Bundle;

/** Built-in profile definitions. Independent settings are deliberately omitted. */
final class ProfilePresets {
  private ProfilePresets() {}
  static Bundle values(String name) {
    boolean battery = "battery".equals(name);
    boolean balanced = "balanced".equals(name);
    Bundle b = new Bundle();
    b.putString("preset", battery ? "battery" : balanced ? "balanced" : "performance");
    b.putInt("rate", battery ? 90 : balanced ? 120 : 165);
    b.putBoolean("disable_ltpo", false);
    b.putInt("lock_rate", battery ? 60 : balanced ? 90 : 120);
    b.putInt("launcher_rate", battery ? 90 : balanced ? 120 : 165);
    b.putInt("animation_rate", battery ? 90 : balanced ? 120 : 165);
    b.putInt("unlock_rate", battery ? 90 : balanced ? 120 : 165);
    b.putInt("camera_rate", battery ? 90 : 0);
    b.putInt("shade_rate", battery ? 60 : balanced ? 90 : 120);
    b.putBoolean("battery_saver_cap", true);
    b.putBoolean("low_light", true);
    b.putBoolean("tables", true);
    b.putBoolean("fast_idle", true);
    b.putBoolean("ime", true);
    b.putInt(VideoMode.KEY, battery ? VideoMode.BATTERY : balanced ? VideoMode.CINEMA : VideoMode.SYSTEM);
    b.putBoolean("gate144", !battery);
    return b;
  }

}
