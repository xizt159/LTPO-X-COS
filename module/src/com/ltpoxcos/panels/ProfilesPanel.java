package com.ltpoxcos;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ProfilesPanel {
  private final MainActivity ui;
  private LinearLayout profileCard;
  private String selected;
  private boolean expanded, showAll;
  private static final String[] IDS = {"battery", "balanced", "performance", "custom"};
  private static final String[] NAMES = {"Battery", "Balanced", "Performance", "Custom"};
  private static final String[] ICONS = {"🔋︎", "⚖︎", "ϟ", "☷"};
  private static final String[] DESCRIPTIONS = {"Prioritize battery life", "Smooth everyday use", "Maximum responsiveness", "Your saved settings"};
  private static final String[] KEYS = {"rate", "launcher_rate", "animation_rate", "unlock_rate", "lock_rate", "shade_rate", "camera_rate", "ime", "fast_idle", "tables", "low_light", "video", "disable_ltpo", "battery_saver_cap", "gate144", "refresh", "app_policies", "aod", "panoramic", "all_day", "block_tap", "block_lift", "battery_only", "dark_visible", "hide_wallpaper", "fixed_brightness", "initial_dark", "initial_bright", "running_brightness", "fixed", "dark", "bright", "multiplier"};

  ProfilesPanel(MainActivity ui) {
    this.ui = ui;
  }

  void buildView() {
    profileCard = ui.addSettingCard(ui.group("Profile"));
    populate();
    if (ui.on("refresh")) {
      LinearLayout troubleshooting = ui.group("Troubleshooting");
      ImageView icon = new ImageView(ui);
      icon.setImageDrawable(new ToolbarIcon(ui.ink));
      icon.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
      LinearLayout row =
          ui.actionWithMark(
              troubleshooting,
              "Reapply LTPO-X settings",
              "Request a reload without changing Battery Saver",
              null,
              icon,
              ui::requestReapply);
      row.setContentDescription(
          "Reapply LTPO-X settings. Request a reload without changing Battery Saver.");
      ui.reapplyButton = row;
    }
  }

  void clear() {
    profileCard = null;
    selected = null;
    expanded = showAll = false;
  }

  void refresh() {
    if (profileCard == null) return;
    profileCard.removeAllViews();
    populate();
  }

  private void populate() {
    Bundle state = ui.state;
    final String active = state.getString("profile_baseline", "custom");
    final boolean unsaved = ui.hasUnsavedProfileChanges();
    if (selected == null) selected = active;
    TextView explanation = ScreenLayout.info(ui,
        "Built-in profiles preserve independent settings. Custom restores your saved settings.", ui.muted, ui.accent);
    profileCard.addView(explanation, new LinearLayout.LayoutParams(-1, -2));
    divider(profileCard);
    for (int row = 0; row < 2; row++) {
      LinearLayout pair = new LinearLayout(ui);
      for (int col = 0; col < 2; col++) {
        final int i = row * 2 + col;
        final String id = IDS[i];
        boolean saved = !id.equals("custom") || state.getBoolean("custom_profile_saved", false);
        LinearLayout tile = new LinearLayout(ui);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        tile.setBackground(ui.outlinedRipple(ui.card, 16, id.equals(selected) ? ui.accent : ui.colors.divider));
        tile.addView(ui.text(ICONS[i], 24, ui.accent));
        tile.addView(ui.text(NAMES[i], 16, ui.ink));
        tile.addView(ui.text(DESCRIPTIONS[i], 12, ui.muted));
        if (saved) tile.addView(ui.text("Up to " + (id.equals("custom") ? preview("profile_preview", id).getInt("rate") : ProfilePresets.values(id).getInt("rate")) + " Hz", 12, ui.ink));
        String status = !saved ? "Not saved" : id.equals(active) ? "✓ Active profile" : id.equals(selected) ? "Selected profile" : "Available profile";
        tile.addView(ui.text(status, 11, id.equals(active) || id.equals(selected) ? ui.accent : ui.muted));
        tile.setContentDescription(NAMES[i] + ", " + status);
        tile.setOnClickListener(v -> { selected = id; expanded = !id.equals(active) || unsaved; showAll = false; refresh(); });
        tile.setEnabled(saved);
        tile.setAlpha(saved ? 1f : .55f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        pair.addView(tile, lp);
      }
      profileCard.addView(pair, new LinearLayout.LayoutParams(-1, -2));
    }
    divider(profileCard);
    Bundle target = preview("profile_preview", selected);
    int count = 0;
    for (String key : KEYS) if (!changeValue(state,key).equals(changeValue(target,key))) count++;
    TextView header = ui.text("ⓘ  Profile Comparison  " + (expanded ? "⌃" : "⌄") + "\n" + count + " settings will change", 14, ui.ink);
    header.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
    header.setOnClickListener(v -> { expanded = !expanded; refresh(); });
    profileCard.addView(header);
    if (expanded) {
      for (String key : KEYS) {
        String before = changeValue(state,key), after = changeValue(target,key);
        if (showAll || !before.equals(after)) detail(key, before, after);
      }
      action(profileCard, showAll ? "Hide unchanged settings" : "Show unchanged settings", true, () -> { showAll = !showAll; refresh(); });
    }
    divider(profileCard);
    LinearLayout actions = new LinearLayout(ui);
    boolean pending = !selected.equals(active);
    action(actions, "Discard", pending, () -> { selected = active; expanded = showAll = false; refresh(); });
    action(actions, "Apply Profile", pending || (unsaved && count > 0), () -> ui.selectProfile(selected));
    profileCard.addView(actions);
    if (unsaved) {
      divider(profileCard);
      TextView warning = ui.text("⚠  Unsaved Changes", 17, ui.accent);
      warning.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(4));
      profileCard.addView(warning);
      Bundle changes = preview("profile_changes", null);
      if (changes.getBoolean("baseline_missing", false)) {
        profileCard.addView(ui.text("Save your current settings to create a Custom profile.", 13, ui.muted));
      } else {
        Bundle baseline = preview("profile_baseline_preview", active);
        for (String key : changes.getString("changes", "").split(";"))
          if (!key.isEmpty()) detail(key, changeValue(baseline,key), changeValue(state,key));
      }
      action(profileCard, "Save as Custom", true, ui::saveCurrentProfile);
      action(profileCard, "Reapply Active Profile", !changes.getBoolean("baseline_missing", false), () -> ui.selectProfile(active));
    }
  }

  private Bundle preview(String method, String name) {
    Bundle b = ui.getContentResolver().call(Config.URI, method, name, null);
    if (b == null) throw new IllegalStateException("Could not read profile comparison");
    return b;
  }

  private void divider(LinearLayout parent) {
    View line = new View(ui);
    line.setBackgroundColor(ui.colors.divider);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.dp(1));
    lp.setMargins(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
    parent.addView(line, lp);
  }

  private void detail(String key, String before, String after) {
    TextView line = ui.text(changeLabel(key) + ":  " + before + (before.equals(after) ? "" : "  →  " + after), 13, before.equals(after) ? ui.muted : ui.ink);
    line.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
    profileCard.addView(line);
  }

  private void action(LinearLayout parent, String label, boolean enabled, Runnable callback) {
    TextView button = ui.text(label, 14, ui.ink);
    button.setGravity(Gravity.CENTER);
    button.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(10));
    button.setBackground(ui.outlinedRipple(ui.card, 14, ui.colors.divider));
    button.setEnabled(enabled);
    button.setAlpha(enabled ? 1f : .45f);
    button.setOnClickListener(v -> callback.run());
    LinearLayout.LayoutParams lp = parent.getOrientation() == LinearLayout.HORIZONTAL
        ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
    parent.addView(button, lp);
  }

  private String changeLabel(String key) {
    switch (key) {
      case "refresh": return "Display adjustments";
      case "app_policies": return "Per-app refresh policies";
      case "fast_idle": return "Shorter idle timeout";
      case "tables": return "1 Hz idle tables";
      case "low_light": return "Idle at low brightness";
      case "video": return "Video ceiling";
      case "ime": return "Keyboard ceiling";
      case "disable_ltpo": return "Disable LTPO during interaction";
      case "battery_saver_cap": return "Battery Saver Cap";
      case "gate144": return "144 to 120 Hz while idle";
      case "rate": return "Default maximum";
      case "animation_rate": return "Animation rate";
      case "unlock_rate": return "Unlock boost";
      case "lock_rate": return "Lock screen rate";
      case "camera_rate": return "Camera rate";
      case "shade_rate": return "Notification shade rate";
      case "launcher_rate": return "Launcher rate";
      case "aod": return "AOD features";
      case "panoramic": return "Full-screen AOD";
      case "all_day": return "All-day display";
      case "block_tap": return "AOD tap behavior";
      case "block_lift": return "Block lift-to-show AOD";
      case "battery_only": return "Battery percentage only on AOD";
      case "dark_visible": return "Prevent hiding in darkness";
      case "hide_wallpaper": return "Hide AOD wallpaper";
      case "fixed_brightness": return "Fixed AOD brightness";
      case "initial_dark": return "Initial brightness (dark)";
      case "initial_bright": return "Initial brightness (light)";
      case "running_brightness": return "Adjust running brightness";
      case "fixed": return "Fixed brightness level";
      case "dark": return "Dark brightness level";
      case "bright": return "Light brightness level";
      case "multiplier": return "Brightness multiplier";
      default: throw new IllegalStateException("Unknown profile setting: " + key);
    }
  }

  private String changeValue(Bundle state, String key) {
    switch (key) {
      case "rate": return state.getInt(key) + " Hz";
      case "animation_rate":
      case "unlock_rate":
        return state.getInt(key) == 0 ? "Off" : state.getInt(key) + " Hz";
      case "lock_rate":
      case "camera_rate":
      case "shade_rate":
      case "launcher_rate":
        return state.getInt(key) == 0 ? "Automatic" : state.getInt(key) + " Hz";
      case "fixed":
      case "dark":
      case "bright": return SliderSteps.brightnessLabel(state.getInt(key));
      case "multiplier": return state.getInt(key) + "%";
      default: return state.getBoolean(key) ? "On" : "Off";
    }
  }
}
