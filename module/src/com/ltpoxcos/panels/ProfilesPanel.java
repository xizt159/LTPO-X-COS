package com.ltpoxcos;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ProfilesPanel {
  private final MainActivity ui;
  private LinearLayout profileCard;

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
  }

  void refresh() {
    if (profileCard == null) return;
    profileCard.removeAllViews();
    populate();
  }

  private void populate() {
    Bundle state = ui.state;
    final String active = state.getString("preset", "custom");
    final boolean unsaved = ui.hasUnsavedProfileChanges();
    TextView explanation =
        ScreenLayout.info(
            ui,
            "Battery, Balanced and Performance preserve AOD and other independent settings."
                + " Custom restores your saved settings.",
            ui.muted,
            ui.accent);
    profileCard.addView(explanation, new LinearLayout.LayoutParams(-1, -2));
    View divider = new View(ui);
    divider.setBackgroundColor(ui.colors.divider);
    LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, ui.dp(1));
    dividerParams.setMargins(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
    profileCard.addView(divider, dividerParams);
    LinearLayout seg = new LinearLayout(ui);
    seg.setOrientation(LinearLayout.HORIZONTAL);
    seg.setPadding(ui.dp(5), ui.dp(8), ui.dp(5), ui.dp(8));
    String[][] options = {
      {"battery", "Battery"}, {"balanced", "Balanced"},
      {"performance", "Performance"}, {"custom", "Custom"}
    };
    for (String[] option : options) {
      boolean selected = active.equals(option[0]);
      boolean dirtyCustom = "custom".equals(option[0]) && selected && unsaved;
      TextView button =
          ui.text(option[1], 12, dirtyCustom ? ui.accent : selected ? ui.colors.onAccent : ui.muted);
      button.setGravity(Gravity.CENTER);
      button.setSelected(selected);
      button.setBackground(
          dirtyCustom
              ? ui.outlinedRipple(UiColors.alpha(ui.accent, 0x33), 18, ui.accent)
              : ui.ripple(selected ? ui.accent : ui.card, 18));
      button.setContentDescription(
          option[1] + " profile" + (selected ? ", selected" : "")
              + (selected && unsaved ? ", unsaved changes" : ""));
      button.setOnClickListener(v -> ui.selectProfile(option[0]));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(40), 1);
      lp.setMargins(ui.dp(3), 0, ui.dp(3), 0);
      seg.addView(button, lp);
    }
    profileCard.addView(seg);
    if (unsaved) {
      showChanges(state);
      LinearLayout saveRow = new LinearLayout(ui);
      saveRow.setGravity(Gravity.CENTER_VERTICAL);
      saveRow.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
      TextView save = ui.text("Save Current", 14, ui.ink);
      save.setGravity(Gravity.CENTER);
      save.setBackground(ui.ripple(ui.card, 14));
      save.setContentDescription("Save current settings as the Custom profile");
      save.setOnClickListener(v -> ui.saveCurrentProfile());
      TextView saveHint =
          ui.text(
              state.getBoolean("custom_profile_saved", false)
                  ? "Overwrites saved Custom"
                  : "Creates saved Custom",
              11,
              ui.muted);
      saveHint.setSingleLine(true);
      saveHint.setEllipsize(TextUtils.TruncateAt.END);
      LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(0, -2, 1);
      hintParams.setMargins(0, 0, ui.dp(10), 0);
      saveRow.addView(saveHint, hintParams);
      saveRow.addView(save, new LinearLayout.LayoutParams(ui.dp(112), ui.dp(38)));
      profileCard.addView(saveRow);
    }
  }

  private void showChanges(Bundle state) {
    Bundle changes = ui.getContentResolver().call(Config.URI, "profile_changes", null, null);
    if (changes == null) throw new IllegalStateException("Could not read profile changes");
    String keys = changes.getString("changes", "");
    String message;
    if (changes.getBoolean("baseline_missing", false)) {
      message = "Save Current to create a Custom profile for future comparisons.";
    } else if (keys.isEmpty()) {
      message = "Change details are unavailable for this profile.";
    } else {
      StringBuilder list = new StringBuilder("Unsaved changes:");
      for (String key : keys.split(";"))
        list.append("\n\u2022 ").append(changeLabel(key)).append(": ").append(changeValue(state, key));
      message = list.toString();
    }
    TextView details = ui.text(message, 12, ui.muted);
    details.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(8));
    profileCard.addView(details);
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
