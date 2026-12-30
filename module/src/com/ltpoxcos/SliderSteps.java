package com.ltpoxcos;

import java.util.TreeSet;

final class SliderSteps {
  private SliderSteps() {}

  // Relative brightness: native level 80 is 100%, not measured luminance.
  static String brightnessLabel(int raw) {
    return brightnessPercent(raw) + " (" + raw + ")";
  }

  static String brightnessPercent(int raw) {
    return java.math.BigDecimal.valueOf(raw * 1.25).stripTrailingZeros().toPlainString() + "%";
  }

  static String aodLabel(String key, int raw) {
    if ("multiplier".equals(key)) return raw + "%";
    if (raw == 0 && ("dark".equals(key) || "bright".equals(key))) return CommonTexts.AUTO;
    return brightnessLabel(raw);
  }

  static int[] brightnessValues(int saved) {
    return values(8, 240, 8, saved);
  }

  /** Keep an existing valid off-grid absolute value, including legacy endpoints. */
  static int[] aodValues(int saved, boolean auto) {
    TreeSet<Integer> set = new TreeSet<>();
    for (int value : brightnessValues(saved)) set.add(value);
    if (saved > 0 && saved <= 255) set.add(saved);
    if (auto) set.add(0);
    int[] result = new int[set.size()];
    int i = 0;
    for (int value : set) result[i++] = value;
    return result;
  }

  static int[] values(int min, int max, int step, int saved) {
    TreeSet<Integer> values = new TreeSet<>();
    values.add(min);
    values.add(max);
    values.add(Math.max(min, Math.min(max, saved)));
    for (int value = ((min + step - 1) / step) * step; value < max; value += step)
      values.add(value);
    int[] result = new int[values.size()];
    int index = 0;
    for (int value : values) result[index++] = value;
    return result;
  }
}
