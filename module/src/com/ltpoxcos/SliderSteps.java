package com.ltpoxcos;

import java.util.TreeSet;

final class SliderSteps {
  private SliderSteps() {}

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
