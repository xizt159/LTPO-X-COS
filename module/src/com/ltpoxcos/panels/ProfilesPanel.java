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
  private boolean expanded;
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
    expanded = false;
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
        LinearLayout heading = new LinearLayout(ui);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(ui.text(ICONS[i], 16, ui.accent));
        TextView name = ui.text(NAMES[i], 16, ui.ink);
        name.setPadding(ui.dp(8), 0, 0, 0);
        heading.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (id.equals(active)) heading.addView(ui.text("✓", 16, ui.accent));
        tile.addView(heading);
        tile.addView(ui.text(DESCRIPTIONS[i], 12, ui.muted));
        if (saved) tile.addView(ui.text("Up to " + (id.equals("custom") ? preview("profile_preview", id).getInt("rate") : ProfilePresets.values(id).getInt("rate")) + " Hz", 12, ui.ink));
        else tile.addView(ui.text("Not saved", 12, ui.muted));
        tile.setContentDescription(NAMES[i] + (id.equals(active) ? ", active" : "") + (id.equals(selected) ? ", selected" : "") + (!saved ? ", not saved" : ""));
        tile.setOnClickListener(v -> { selected = id; expanded = false; refresh(); });
        tile.setEnabled(saved);
        tile.setAlpha(saved ? 1f : .55f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        pair.addView(tile, lp);
      }
      profileCard.addView(pair, new LinearLayout.LayoutParams(-1, -2));
    }
    divider(profileCard);
    boolean pending = !selected.equals(active);
    Bundle changes = unsaved ? preview("profile_changes", null) : new Bundle();
    boolean missing = changes.getBoolean("baseline_missing", false);
    Bundle before = pending ? state : unsaved && !missing
        ? preview("profile_baseline_preview", active) : state;
    Bundle after = pending ? preview("profile_preview", selected) : state;
    int count = 0;
    for (String key : KEYS)
      if (!changeValue(before, key).equals(changeValue(after, key))) count++;
    if (count > 0) {
      changeHeader(count, expanded, () -> { expanded = !expanded; refresh(); });
      if (expanded) for (String key : KEYS) {
        String oldValue = changeValue(before, key), newValue = changeValue(after, key);
        if (!oldValue.equals(newValue)) detail(key, oldValue, newValue);
      }
      divider(profileCard);
    } else if (!pending && missing) {
      profileCard.addView(ui.text("Save your current settings to create a Custom profile.", 13, ui.muted));
    }
    LinearLayout actions = new LinearLayout(ui);
    action(actions, pending ? "Discard" : "Revert", pending || (unsaved && !missing), false, () -> {
      if (pending) { selected = active; expanded = false; refresh(); }
      else ui.revertActiveProfile();
    });
    action(actions, pending ? "Apply Profile" : active.equals("custom") ? "Apply" : "Save as Custom",
        pending || unsaved, true, () -> {
          if (pending) ui.selectProfile(selected);
          else ui.saveCurrentProfile();
        });
    profileCard.addView(actions);
  }

  private void changeHeader(int count, boolean open, Runnable toggle) {
    TextView header = ScreenLayout.cardHeading(ui, "", ui.accent);
    DiagnosticsPanel.collapseHeading(ui, header, "⚠  Unsaved changes (" + count + ")", open, ui.muted);
    header.setBackground(ScreenLayout.ripple(ui, android.graphics.Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP));
    header.setOnClickListener(v -> toggle.run());
    profileCard.addView(header, new LinearLayout.LayoutParams(-1, -2));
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

  private void action(LinearLayout parent, String label, boolean enabled, boolean primary, Runnable callback) {
    boolean filled = enabled && primary;
    TextView button = ui.text(label, 14, filled ? ui.colors.onAccent : ui.ink);
    button.setGravity(Gravity.CENTER);
    button.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(10));
    button.setBackground(filled ? ui.ripple(ui.accent, 16)
        : ui.outlinedRipple(ui.card, 14, ui.colors.divider));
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
