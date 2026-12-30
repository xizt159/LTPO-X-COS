package com.ltpoxcos;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Arrays;

final class AodPanel {
  private final MainActivity ui;

  AodPanel(MainActivity ui) {
    this.ui = ui;
  }

  void buildView() {
    LinearLayout l = ui.group("Always-On Display");
    ui.toggle(l, "aod", "Enable AOD features", "Independent of display and refresh adjustments", null);
    if (ui.on("aod")) {
      l = ui.group("Appearance");
      ui.toggle(
          l,
          "hide_wallpaper",
          AodFeatureLabels.HIDE_WALLPAPER,
          "Use a black AOD backdrop instead of the full-screen wallpaper",
          "aod");
      ui.info(
          l,
          "Wallpaper-derived clock colors may remain. The lock screen wallpaper returns on wake.");
      l = ui.group("Behavior");
      ui.toggle(
          l,
          "dark_visible",
          "Prevent hiding in darkness",
          "Keep AOD visible through the low-light hiding path",
          "aod");
      ui.toggle(
          l,
          "block_tap",
          "Two-stage tap wake",
          "Double-tap to reveal AOD, then tap once to open the lock screen. Turn off the system Double-tap to wake setting.",
          "aod");
      ui.toggle(
          l,
          "block_lift",
          "Block lift-to-show AOD",
          "Prevent motion from revealing AOD; tap gestures still work",
          "aod");
      ui.toggle(l, "shorten_initial_aod", AodFeatureLabels.SHORTEN_INITIAL,
          "Try a shorter transition after power-button lock in partial, power-saving AOD on supported firmware.",
          "aod", "EXPERIMENTAL");
      l = ui.group("Brightness");
      int mode = AodBrightnessSettings.mode(ui.state);
      ui.action(l, "Brightness mode: " + AodBrightnessSettings.label(mode),
          "Choose native, adaptive or constant AOD brightness", true,
          () -> ChoiceDialog.show(ui, "Brightness mode",
              new String[] {"System default", "Adaptive", "Fixed"}, mode, selected -> {
                if (selected != mode) ui.write(AodBrightnessSettings.select(selected));
              }));
      if (mode == AodBrightnessSettings.FIXED) {
        ui.info(l, "Fixed brightness overrides both initial and adaptive brightness. 100% = level 80. Partial AOD may not visibly respond on some firmware.");
        slider(l, "fixed", null, false);
      } else if (mode == AodBrightnessSettings.ADAPTIVE) {
        ui.info(l, "Running brightness scales the native level. Initial brightness overrides the starting level only. Partial AOD may not visibly respond on some firmware.");
        slider(l, "multiplier", "running_brightness", true);
        slider(l, "dark", "initial_dark", false);
        slider(l, "bright", "initial_bright", false);
      }
      if (mode == AodBrightnessSettings.ADAPTIVE || mode == AodBrightnessSettings.FIXED) {
        ui.toggle(l, "partial_aod_light", AodFeatureLabels.PARTIAL_LIGHT,
            "Use native dark/light levels in partial AOD on supported firmware. Not a continuous adjustment.",
            "aod", "EXPERIMENTAL");
      }
      l = ui.group("Compatibility");
      ui.info(l, "These overrides may have no visible effect if the firmware already supports the feature.");
      ui.toggle(l, "panoramic", AodFeatureLabels.FULL_SCREEN_SUPPORT,
          "Request panoramic AOD capability; choose the actual style in system settings",
          "aod", "EXPERIMENTAL");
      ui.toggle(l, "all_day", AodFeatureLabels.ALL_DAY_SUPPORT,
          "Expose the native all-day option where supported; does not select it",
          "aod", "EXPERIMENTAL");
    }
  }

  private void slider(LinearLayout group, String key, String flag, boolean multiplier) {
    LinearLayout settingCard = ui.addSettingCard(group);
    boolean auto = flag != null && !multiplier;
    String title = AodBrightnessSettings.sliderTitle(key);
    int current = AodBrightnessSettings.profileValue(ui.state, key);
    int neutral = auto ? 0 : 100;
    int[] steps = multiplier
        ? SliderSteps.values(25, 300, 10, current)
        : SliderSteps.aodValues(current, auto);
    int position = Arrays.binarySearch(steps, current);
    if (position < 0) position = Math.max(0, Math.min(steps.length - 1, -position - 1));
    current = steps[position];
    TextView value = ui.text(title + ": " + SliderSteps.aodLabel(key, current), 14,
        flag != null && current == neutral ? ui.muted : ui.ink);
    value.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), 0);
    settingCard.addView(value);
    TextView defaultValue = ui.text(flag == null ? "Reference: 100% = level 80"
        : "Default: " + (auto ? "Auto" : "100%"), 12, ui.muted);
    defaultValue.setPadding(ui.dp(12), 0, ui.dp(12), 0);
    settingCard.addView(defaultValue);
    SeekBar bar = new SeekBar(ui);
    bar.setPadding(ui.dp(12), bar.getPaddingTop(), ui.dp(12), bar.getPaddingBottom());
    bar.setMax(steps.length - 1);
    bar.setProgress(position);
    bar.setContentDescription(title + ": " + SliderSteps.aodLabel(key, current));
    bar.setEnabled(ui.on("aod"));
    settingCard.addView(bar, new LinearLayout.LayoutParams(-1, ui.dp(45)));
    final int initial = current;
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          private boolean tracking;
          private boolean changed;
          private int savedValue = initial;

          public void onStartTrackingTouch(SeekBar b) {
            tracking = true;
            changed = false;
          }

          public void onProgressChanged(SeekBar b, int n, boolean user) {
            int selected = steps[n];
            String label = title + ": " + SliderSteps.aodLabel(key, selected);
            value.setText(label);
            value.setTextColor(flag != null && selected == neutral ? ui.muted : ui.ink);
            b.setContentDescription(label);
            if (user) {
              changed = true;
              if (!tracking) saveValue(selected);
            }
          }

          public void onStopTrackingTouch(SeekBar b) {
            tracking = false;
            if (changed) saveValue(steps[b.getProgress()]);
          }

          private void saveValue(int selected) {
            if (selected == savedValue) return;
            Bundle next = new Bundle();
            // Auto is a UI sentinel, never a hardware brightness value.
            if (!auto || selected != 0) next.putInt(key, selected);
            if (flag != null) next.putBoolean(flag, selected != neutral);
            next.putInt(AodBrightnessSettings.MODE, AodBrightnessSettings.mode(ui.state));
            next.putString("preset", "custom");
            ui.write(next);
            savedValue = selected;
          }
        });
  }
}
