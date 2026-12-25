package com.ltpoxcos;

import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ProfilesPanel {
  private final MainActivity ui;
  private LinearLayout profileCard;
  private boolean expanded = true;

  ProfilesPanel(MainActivity ui, Bundle state) {
    this.ui = ui;
    if (state != null) expanded = state.getBoolean("profileExpanded", true);
  }

  void saveState(Bundle state) {
    state.putBoolean("profileExpanded", expanded);
  }

  void buildView() {
    profileCard = ui.addSettingCard(ui.group("Profiles"));
    populate();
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
    final boolean customMatches = state.getBoolean("custom_profile_matches", false);
    final boolean unsaved = ui.hasUnsavedProfileChanges();
    LinearLayout header = new LinearLayout(ui);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
    header.setBackground(ui.ripple(Color.TRANSPARENT, 12));
    LinearLayout labels = ui.vertical();
    LinearLayout profileTitle = new LinearLayout(ui);
    profileTitle.setGravity(Gravity.CENTER_VERTICAL);
    profileTitle.addView(ui.text("Profile", 16, ui.ink));
    if (unsaved) {
      TextView indicator = ui.badge("UNSAVED");
      indicator.setTextSize(10);
      LinearLayout.LayoutParams indicatorParams = new LinearLayout.LayoutParams(-2, -2);
      indicatorParams.setMargins(ui.dp(8), 0, 0, 0);
      profileTitle.addView(indicator, indicatorParams);
    }
    labels.addView(profileTitle);
    String profileLabel =
        "battery".equals(active)
            ? "Battery"
            : "performance".equals(active) ? "Performance" : "Custom";
    if (unsaved) profileLabel += " · unsaved changes";
    labels.addView(ui.text(profileLabel, 12, ui.muted));
    header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView expand = new ImageView(ui);
    expand.setImageDrawable(new MainActivity.ExpandMoreIcon(ui.ink));
    expand.setRotation(expanded ? 180 : 0);
    header.addView(expand, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
    header.setContentDescription(
        "Profile, " + profileLabel + (expanded ? ", collapse" : ", expand"));
    header.setOnClickListener(
        v -> {
          expanded = !expanded;
          refresh();
        });
    profileCard.addView(header);
    if (!expanded) return;
    LinearLayout seg = new LinearLayout(ui);
    seg.setOrientation(LinearLayout.HORIZONTAL);
    seg.setPadding(ui.dp(5), ui.dp(8), ui.dp(5), ui.dp(8));
    String[][] options = {
      {"battery", "Battery"}, {"performance", "Performance"}, {"custom", "Custom"}
    };
    for (String[] option : options) {
      boolean dirtyCustom = "custom".equals(option[0]) && "custom".equals(active) && unsaved;
      boolean selected = active.equals(option[0]) && (!"custom".equals(option[0]) || customMatches);
      TextView button =
          ui.text(option[1], 14, selected ? ui.colors.onAccent : dirtyCustom ? ui.accent : ui.muted);
      button.setGravity(Gravity.CENTER);
      button.setBackground(
          dirtyCustom
              ? ui.outlinedRipple(UiColors.alpha(ui.accent, 0x33), 18, ui.accent)
              : ui.ripple(selected ? ui.accent : ui.card, 18));
      button.setContentDescription(
          option[1] + " profile" + (dirtyCustom ? ", unsaved changes" : ""));
      button.setOnClickListener(v -> ui.selectProfile(option[0]));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(40), 1);
      lp.setMargins(ui.dp(3), 0, ui.dp(3), 0);
      seg.addView(button, lp);
    }
    profileCard.addView(seg);
    LinearLayout saveRow = new LinearLayout(ui);
    saveRow.setGravity(Gravity.CENTER_VERTICAL);
    saveRow.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
    TextView save = ui.text("Save Current", 14, ui.ink);
    save.setGravity(Gravity.CENTER);
    save.setBackground(ui.ripple(ui.card, 14));
    save.setEnabled(unsaved);
    save.setAlpha(unsaved ? 1f : 0.45f);
    save.setContentDescription(
        unsaved ? "Save current settings as the Custom profile" : "Current profile is up to date");
    if (unsaved) save.setOnClickListener(v -> ui.saveCurrentProfile());
    saveRow.addView(save, new LinearLayout.LayoutParams(ui.dp(112), ui.dp(38)));
    TextView saveHint =
        ui.text(
            unsaved
                ? state.getBoolean("custom_profile_saved", false)
                    ? "Overwrites saved Custom"
                    : "Creates saved Custom"
                : "No unsaved changes",
            11,
            ui.muted);
    saveHint.setSingleLine(true);
    saveHint.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(0, -2, 1);
    hintParams.setMargins(ui.dp(10), 0, 0, 0);
    saveRow.addView(saveHint, hintParams);
    profileCard.addView(saveRow);
    TextView explanation =
        ui.text(
            "Battery and Performance preserve AOD and other independent settings."
                + " Custom restores your saved settings.",
            12,
            ui.muted);
    explanation.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(8));
    profileCard.addView(explanation);
    if (unsaved) showChanges(state);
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
      StringBuilder list = new StringBuilder("Changed since the last selected or saved profile:");
      for (String key : keys.split(";"))
        list.append("\n").append(changeLabel(key)).append(": ").append(changeValue(state, key));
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
      case "initial_dark": return "Customize initial brightness in darkness";
      case "initial_bright": return "Customize initial brightness in light";
      case "running_brightness": return "Adjust running brightness";
      case "fixed": return "Fixed brightness level";
      case "dark": return "Initial brightness in darkness";
      case "bright": return "Initial brightness in light";
      case "multiplier": return "Brightness multiplier";
      default: throw new IllegalStateException("Unknown profile setting: " + key);
    }
  }

  private String changeValue(Bundle state, String key) {
    switch (key) {
      case "rate": return state.getInt(key) + " Hz";
      case "animation_rate":
        return state.getInt(key) == 0 ? "Off" : state.getInt(key) + " Hz";
      case "lock_rate":
      case "camera_rate":
      case "shade_rate":
      case "launcher_rate":
        return state.getInt(key) == 0 ? "Automatic" : state.getInt(key) + " Hz";
      case "fixed":
      case "dark":
      case "bright": return Integer.toString(state.getInt(key));
      case "multiplier": return state.getInt(key) + "%";
      default: return state.getBoolean(key) ? "On" : "Off";
    }
  }
}
