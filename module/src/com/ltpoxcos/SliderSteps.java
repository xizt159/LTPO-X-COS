package com.ltpoxcos;

import java.util.TreeSet;

final class SliderSteps {
  private SliderSteps() {}

  // Native brightness is an 8-bit level, not a measured luminance percentage.
  static String brightnessLabel(int raw) {
    return String.format(java.util.Locale.ROOT, "%.1f%% (%d/255)", raw * 100.0 / 255.0, raw);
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
