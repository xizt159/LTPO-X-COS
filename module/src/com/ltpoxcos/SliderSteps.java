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

  static int[] brightnessValues(int saved) {
    return values(8, 240, 8, saved);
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
