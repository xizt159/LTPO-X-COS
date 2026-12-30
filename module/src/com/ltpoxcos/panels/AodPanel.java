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
    LinearLayout l = ui.group(AodTexts.SECTION_MASTER);
    ui.toggle(l, "aod", AodTexts.ENABLE, AodTexts.ENABLE_DESC, null);
    if (ui.on("aod")) {
      l = ui.group(AodTexts.SECTION_APPEARANCE);
      ui.toggle(
          l,
          "hide_wallpaper",
          AodTexts.HIDE_WALLPAPER,
          AodTexts.HIDE_WALLPAPER_DESC,
          "aod");
      ui.info(
          l,
          AodTexts.WALLPAPER_INFO);
      l = ui.group(AodTexts.SECTION_BEHAVIOR);
      ui.toggle(
          l,
          "dark_visible",
          AodTexts.DARK_VISIBLE,
          AodTexts.DARK_VISIBLE_DESC,
          "aod");
      ui.toggle(
          l,
          "block_tap",
          AodTexts.TWO_STAGE_TAP,
          AodTexts.TWO_STAGE_TAP_DESC,
          "aod");
      ui.toggle(
          l,
          "block_lift",
          AodTexts.BLOCK_LIFT,
          AodTexts.BLOCK_LIFT_DESC,
          "aod");
      ui.toggle(l, "shorten_initial_aod", AodTexts.SHORTEN_INITIAL,
          AodTexts.SHORTEN_INITIAL_DESC,
          "aod", CommonTexts.EXPERIMENTAL);
      l = ui.group(AodTexts.SECTION_BRIGHTNESS);
      int mode = AodBrightnessSettings.mode(ui.state);
      ui.action(l, AodTexts.BRIGHTNESS_MODE + ": " + AodBrightnessSettings.label(mode),
          AodTexts.BRIGHTNESS_MODE_DESC, true,
          () -> ChoiceDialog.show(ui, AodTexts.BRIGHTNESS_MODE,
              new String[] {AodTexts.MODE_SYSTEM, AodTexts.MODE_ADAPTIVE, AodTexts.MODE_FIXED}, mode, selected -> {
                if (selected != mode) ui.write(AodBrightnessSettings.select(selected));
              }));
      if (mode == AodBrightnessSettings.FIXED) {
        ui.info(l, AodTexts.FIXED_INFO);
        slider(l, "fixed", null, false);
      } else if (mode == AodBrightnessSettings.ADAPTIVE) {
        ui.info(l, AodTexts.ADAPTIVE_INFO);
        slider(l, "multiplier", "running_brightness", true);
        slider(l, "dark", "initial_dark", false);
        slider(l, "bright", "initial_bright", false);
      }
      if (mode == AodBrightnessSettings.ADAPTIVE || mode == AodBrightnessSettings.FIXED) {
        ui.toggle(l, "partial_aod_light", AodTexts.PARTIAL_LIGHT,
            AodTexts.PARTIAL_LIGHT_DESC,
            "aod", CommonTexts.EXPERIMENTAL);
      }
      l = ui.group(AodTexts.SECTION_COMPATIBILITY);
      ui.info(l, AodTexts.COMPATIBILITY_INFO);
      ui.toggle(l, "panoramic", AodTexts.FULL_SCREEN_SUPPORT,
          AodTexts.FULL_SCREEN_SUPPORT_DESC,
          "aod", CommonTexts.EXPERIMENTAL);
      ui.toggle(l, "all_day", AodTexts.ALL_DAY_SUPPORT,
          AodTexts.ALL_DAY_SUPPORT_DESC,
          "aod", CommonTexts.EXPERIMENTAL);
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
    TextView defaultValue = ui.text(flag == null ? AodTexts.SLIDER_REFERENCE
        : AodTexts.SLIDER_DEFAULT + (auto ? CommonTexts.AUTO : "100%"), 12, ui.muted);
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
