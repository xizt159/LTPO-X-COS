package com.ltpoxcos;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ProfilesPanel {
  private final MainActivity ui;
  private LinearLayout profileCard;
  private String selected;
  private boolean expanded;
  private static final String[] IDS = {"battery", "balanced", "performance", "custom"};
  private static final String[] NAMES = {ProfileTexts.BATTERY, ProfileTexts.BALANCED, ProfileTexts.PERFORMANCE, ProfileTexts.CUSTOM};
  private static final String[] ICONS = {"🔋︎", "⚖︎", "ϟ", "☷"};
  private static final String[] DESCRIPTIONS = {ProfileTexts.BATTERY_DESC, ProfileTexts.BALANCED_DESC, ProfileTexts.PERFORMANCE_DESC, ProfileTexts.CUSTOM_DESC};
  private static final String[] KEYS = {"rate", "launcher_rate", "animation_rate", "unlock_rate", "lock_rate", "shade_rate", "camera_rate", "ime", "fast_idle", "tables", "low_light", VideoMode.KEY, "disable_ltpo", "battery_saver_cap", "gate144", "refresh", "app_policies", "aod", "panoramic", "all_day", "block_tap", "block_lift", "dark_visible", "hide_wallpaper", "shorten_initial_aod", "partial_aod_light", AodBrightnessSettings.MODE, "fixed", "multiplier", "dark", "bright"};

  ProfilesPanel(MainActivity ui) {
    this.ui = ui;
  }

  void buildView() {
    profileCard = ui.addSettingCard(ui.group(ProfileTexts.SECTION_PROFILE));
    populate();
    if (ui.on("refresh")) {
      LinearLayout troubleshooting = ui.group(ProfileTexts.SECTION_TROUBLESHOOTING);
      ImageView icon = new ImageView(ui);
      icon.setImageDrawable(new ToolbarIcon(ui.ink));
      icon.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
      LinearLayout row =
          ui.actionWithMark(
              troubleshooting,
              ProfileTexts.REAPPLY,
              ProfileTexts.REAPPLY_DESC,
              null,
              icon,
              ui::requestReapply);
      row.setContentDescription(
          ProfileTexts.REAPPLY_ACCESSIBILITY);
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
        ProfileTexts.PROFILE_INFO, ui.muted, ui.accent);
    profileCard.addView(explanation, new LinearLayout.LayoutParams(-1, -2));
    ScreenLayout.addDivider(profileCard, ui.colors.divider);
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
        if (saved) tile.addView(ui.text(ProfileTexts.RATE_PREFIX + (id.equals("custom") ? preview("profile_preview", id).getInt("rate") : ProfilePresets.values(id).getInt("rate")) + " Hz", 12, ui.ink));
        else tile.addView(ui.text(ProfileTexts.NOT_SAVED, 12, ui.muted));
        tile.setContentDescription(NAMES[i] + (id.equals(active) ? ProfileTexts.ACTIVE_SUFFIX : "") + (id.equals(selected) ? CommonTexts.SELECTED_SUFFIX : "") + (!saved ? ProfileTexts.NOT_SAVED_SUFFIX : ""));
        tile.setOnClickListener(v -> { selected = id; expanded = false; refresh(); });
        tile.setEnabled(saved);
        tile.setAlpha(saved ? 1f : .55f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
        lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        pair.addView(tile, lp);
      }
      profileCard.addView(pair, new LinearLayout.LayoutParams(-1, -2));
    }
    ScreenLayout.addDivider(profileCard, ui.colors.divider);
    boolean pending = !selected.equals(active);
    Bundle changes = unsaved ? preview("profile_changes", null) : new Bundle();
    boolean missing = changes.getBoolean("baseline_missing", false);
    Bundle before = pending ? state : unsaved && !missing
        ? preview("profile_baseline_preview", active) : state;
    Bundle after = pending ? preview("profile_preview", selected) : state;
    int count = 0;
    for (String key : KEYS)
      if (changed(before, after, key)) count++;
    if (count > 0) {
      changeHeader(count, expanded, () -> { expanded = !expanded; refresh(); });
      if (expanded) for (String key : KEYS) {
        String oldValue = changeValue(before, key), newValue = changeValue(after, key);
        if (changed(before, after, key)) detail(key, oldValue, newValue);
      }
      ScreenLayout.addDivider(profileCard, ui.colors.divider);
    } else if (!pending && missing) {
      profileCard.addView(ui.text(ProfileTexts.SAVE_HINT, 13, ui.muted));
    }
    LinearLayout actions = new LinearLayout(ui);
    CardActionButton.add(ui, actions, pending ? ProfileTexts.DISCARD : ProfileTexts.REVERT, pending || (unsaved && !missing), false, v -> {
      if (pending) { selected = active; expanded = false; refresh(); }
      else ui.revertActiveProfile();
    });
    CardActionButton.add(ui, actions, pending ? ProfileTexts.APPLY_PROFILE : active.equals("custom") ? ProfileTexts.APPLY : ProfileTexts.SAVE_CUSTOM,
        pending || unsaved, true, v -> {
          if (pending) ui.selectProfile(selected);
          else ui.saveCurrentProfile();
        });
    profileCard.addView(actions);
  }

  private void changeHeader(int count, boolean open, Runnable toggle) {
    TextView header = ScreenLayout.cardHeading(ui, "", ui.accent);
    CollapsibleHeading.updateWarning(ui, header, ProfileTexts.UNSAVED_PREFIX + count + ")", open, ui.muted);
    header.setBackground(ScreenLayout.ripple(ui, android.graphics.Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP));
    header.setOnClickListener(v -> toggle.run());
    profileCard.addView(header, new LinearLayout.LayoutParams(-1, -2));
  }

  private Bundle preview(String method, String name) {
    Bundle b = ui.getContentResolver().call(Config.URI, method, name, null);
    if (b == null) throw new IllegalStateException("Could not read profile comparison");
    return b;
  }

  private void detail(String key, String before, String after) {
    TextView line = ui.text(changeLabel(key) + ":  " + before + (before.equals(after) ? "" : "  →  " + after), 13, before.equals(after) ? ui.muted : ui.ink);
    line.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4));
    profileCard.addView(line);
  }

  private boolean changed(Bundle before, Bundle after, String key) {
    if (AodBrightnessSettings.isStoredKey(key))
      return AodBrightnessSettings.profileChanged(before, after, key);
    return !changeValue(before, key).equals(changeValue(after, key));
  }

  private String changeLabel(String key) {
    switch (key) {
      case "refresh": return DisplayTexts.ENABLE;
      case "app_policies": return DisplayTexts.PER_APP;
      case "fast_idle": return DisplayTexts.FAST_IDLE;
      case "tables": return DisplayTexts.IDLE_TABLES;
      case "low_light": return DisplayTexts.LOW_LIGHT;
      case VideoMode.KEY: return DisplayTexts.VIDEO;
      case "ime": return DisplayTexts.KEYBOARD;
      case "disable_ltpo": return DisplayTexts.DISABLE_LTPO;
      case "battery_saver_cap": return DisplayTexts.BATTERY_CAP;
      case "gate144": return DisplayTexts.IDLE_144;
      case "rate": return DisplayTexts.DEFAULT_MAX;
      case "animation_rate": return DisplayTexts.ANIMATION;
      case "unlock_rate": return DisplayTexts.UNLOCK;
      case "lock_rate": return DisplayTexts.LOCK;
      case "camera_rate": return DisplayTexts.CAMERA;
      case "shade_rate": return DisplayTexts.SHADE;
      case "launcher_rate": return DisplayTexts.LAUNCHER;
      case "aod": return AodTexts.ENABLE;
      case "panoramic": return AodTexts.FULL_SCREEN_SUPPORT;
      case "all_day": return AodTexts.ALL_DAY_SUPPORT;
      case "block_tap": return AodTexts.TWO_STAGE_TAP;
      case "block_lift": return AodTexts.BLOCK_LIFT;
      case "dark_visible": return AodTexts.DARK_VISIBLE;
      case "hide_wallpaper": return AodTexts.HIDE_WALLPAPER;
      case "partial_aod_light": return AodTexts.PARTIAL_LIGHT;
      case "shorten_initial_aod": return AodTexts.SHORTEN_INITIAL;
      case AodBrightnessSettings.MODE: return AodTexts.BRIGHTNESS_MODE;
      case "fixed":
      case "dark":
      case "bright":
      case "multiplier": return AodBrightnessSettings.sliderTitle(key);
      default: throw new IllegalStateException("Unknown profile setting: " + key);
    }
  }

  private String changeValue(Bundle state, String key) {
    switch (key) {
      case VideoMode.KEY: return VideoMode.label(VideoMode.mode(state));
      case "rate": return state.getInt(key) + " Hz";
      case "animation_rate":
      case "unlock_rate":
        return state.getInt(key) == 0 ? CommonTexts.OFF : state.getInt(key) + " Hz";
      case "lock_rate":
      case "camera_rate":
      case "shade_rate":
      case "launcher_rate":
        return state.getInt(key) == 0 ? CommonTexts.AUTOMATIC : state.getInt(key) + " Hz";
      case AodBrightnessSettings.MODE: return AodBrightnessSettings.label(AodBrightnessSettings.mode(state));
      case "fixed":
      case "dark":
      case "bright":
      case "multiplier": return SliderSteps.aodLabel(key, AodBrightnessSettings.profileValue(state, key));
      default: return state.getBoolean(key) ? CommonTexts.ON : CommonTexts.OFF;
    }
  }
}
