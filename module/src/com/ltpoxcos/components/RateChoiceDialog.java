package com.ltpoxcos;

import android.app.AlertDialog;
import android.os.Bundle;

/** Consistent refresh-rate selector, preserving each setting's supported choices and fallback. */
final class RateChoiceDialog {
  private static final int[] STANDARD_RATES = {60, 90, 120, 144, 165};

  private RateChoiceDialog() {}

  static int[] standardRates() {
    return STANDARD_RATES.clone();
  }

  static void showDefault(MainActivity ui, int current, int[] rates) {
    show(ui, "rate", "Default maximum refresh rate", current, rates, null, 0);
  }

  static void showAutomatic(MainActivity ui, String key, String title, int current, int[] rates) {
    show(ui, key, title, current, rates, "Automatic", 0);
  }

  static void showBoost(MainActivity ui, String key, String title, int current) {
    // The animation/unlock selectors intentionally retain their five fixed choices.
    // An unrecognized nonzero rate previously selected the first nonzero choice.
    show(ui, key, title, current, STANDARD_RATES, "Off", current == 0 ? 0 : 1);
  }

  private static void show(MainActivity ui, String key, String title, int current,
      int[] rates, String zeroLabel, int fallback) {
    int offset = zeroLabel == null ? 0 : 1;
    String[] choices = new String[rates.length + offset];
    int selected = fallback;
    if (offset != 0) choices[0] = zeroLabel;
    for (int i = 0; i < rates.length; i++) {
      choices[i + offset] = rates[i] + " Hz";
      if (rates[i] == current) selected = i + offset;
    }
    new AlertDialog.Builder(ui)
        .setTitle(title)
        .setSingleChoiceItems(choices, selected, (dialog, index) -> {
          Bundle update = new Bundle();
          update.putInt(key, offset != 0 && index == 0 ? 0 : rates[index - offset]);
          update.putString("preset", "custom");
          ui.write(update);
          dialog.dismiss();
          ui.renderPreservingScroll();
        })
        .setNegativeButton("Cancel", null)
        .show();
  }
}
