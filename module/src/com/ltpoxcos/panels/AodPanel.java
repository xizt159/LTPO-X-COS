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
      l = ui.group("AOD Features");
      ui.toggle(l, "panoramic", "Full-screen AOD", "Enable supported panoramic AOD paths", "aod");
      ui.toggle(
          l,
          "all_day",
          "All-day display",
          "Expose the all-day panoramic option in system settings",
          "aod");
      ui.toggle(
          l,
          "block_tap",
          "Two taps to reveal AOD, then one tap to lock",
          "Once AOD is visible, the next tap wakes the lock screen without dismissing it",
          "aod");
      ui.toggle(
          l,
          "block_lift",
          "Block lift-to-show AOD",
          "Prevent motion from revealing AOD; tap gestures still work",
          "aod");
      ui.toggle(
          l,
          "battery_only",
          "Battery percentage only on AOD",
          "Show only the percentage instead of the status bar; lock screen stays unchanged",
          "aod");
      ui.toggle(
          l,
          "dark_visible",
          "Prevent hiding in darkness",
          "Keep AOD visible through the low-light hiding path",
          "aod");
      l = ui.group("Wallpaper");
      ui.toggle(
          l,
          "hide_wallpaper",
          "Hide AOD wallpaper",
          "Black backdrop in all AOD modes; switch off to restore native behavior",
          "aod");
      ui.info(
          l,
          "Full-screen keeps its design with a black backdrop like Partial, in every display mode."
              + " The lock screen wallpaper returns on wake.");
      l = ui.group("Brightness");
      ui.info(l, "100% = native brightness value of 80.");
      ui.toggle(
          l,
          "fixed_brightness",
          "Fixed AOD brightness",
          "Overrides initial brightness and multiplier; switch off to restore your previous"
              + " settings",
          "aod");
      slider(l, "fixed", "Fixed brightness level", 80, 8, 240, "");
      ui.toggle(
          l,
          "initial_dark",
          "Initial brightness (dark)",
          "Override the native starting level in darkness",
          "aod");
      slider(l, "dark", "Dark brightness level", 80, 8, 240, "");
      ui.toggle(
          l,
          "initial_bright",
          "Initial brightness (light)",
          "Override the native starting level in light",
          "aod");
      slider(l, "bright", "Light brightness level", 160, 8, 240, "");
      ui.toggle(
          l,
          "running_brightness",
          "Adjust running brightness",
          "Scale normalized Android 17 values once, without multiplying forwarded calls twice",
          "aod");
      slider(l, "multiplier", "Brightness multiplier", 100, 25, 300, "%");
    }
  }

  private static String formatValue(int raw, String suffix) {
    return suffix.isEmpty() ? SliderSteps.brightnessLabel(raw) : raw + suffix;
  }

  private void slider(
      LinearLayout group, String key, String title, int def, int min, int max, String suffix) {
    LinearLayout settingCard = ui.addSettingCard(group);
    int stored = ui.state.getInt(key, def);
    int saved = Math.max(min, Math.min(max, stored));
    int[] steps = suffix.isEmpty() ? SliderSteps.brightnessValues(saved) : SliderSteps.values(min, max, 10, saved);
    TextView value = ui.text(title + ": " + formatValue(stored, suffix), 14, ui.ink);
    value.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), 0);
    settingCard.addView(value);
    TextView defaultValue = ui.text("Default: " + (suffix.isEmpty() ? SliderSteps.brightnessPercent(def) : formatValue(def, suffix)), 12, ui.muted);
    defaultValue.setPadding(ui.dp(12), 0, ui.dp(12), 0);
    settingCard.addView(defaultValue);
    SeekBar bar = new SeekBar(ui);
    bar.setPadding(ui.dp(12), bar.getPaddingTop(), ui.dp(12), bar.getPaddingBottom());
    bar.setMax(steps.length - 1);
    bar.setProgress(Arrays.binarySearch(steps, saved));
    bar.setContentDescription(title);
    bar.setEnabled(ui.on("aod"));
    settingCard.addView(bar, new LinearLayout.LayoutParams(-1, ui.dp(45)));
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          private boolean tracking;
          private boolean changed;
          private int savedValue = stored;

          public void onStartTrackingTouch(SeekBar b) {
            tracking = true;
            changed = false;
          }

          public void onProgressChanged(SeekBar b, int n, boolean user) {
            value.setText(title + ": " + formatValue(steps[n], suffix));
            if (user) {
              changed = true;
              if (!tracking) saveValue(steps[n]);
            }
          }

          public void onStopTrackingTouch(SeekBar b) {
            tracking = false;
            if (changed) saveValue(steps[b.getProgress()]);
          }

          private void saveValue(int selected) {
            if (selected == savedValue) return;
            Bundle next = new Bundle();
            next.putInt(key, selected);
            next.putString("preset", "custom");
            ui.write(next);
            savedValue = selected;
          }
        });
  }
}
