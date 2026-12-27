package com.ltpoxcos;

import java.util.Arrays;

public class SliderStepsTest {
  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  public static void main(String[] args) {
    check(SliderSteps.brightnessLabel(255).equals("100.0% (255/255)"));
    check(SliderSteps.brightnessLabel(1).equals("0.4% (1/255)"));
    check(SliderSteps.brightnessLabel(80).equals("31.4% (80/255)"));
    int[] brightness = SliderSteps.values(2, 255, 10, 80);
    check(brightness[0] == 2 && brightness[1] == 10);
    check(brightness[brightness.length - 2] == 250 && brightness[brightness.length - 1] == 255);
    check(Arrays.binarySearch(brightness, 80) >= 0);

    int[] multiplier = SliderSteps.values(25, 300, 10, 100);
    check(multiplier[0] == 25 && multiplier[1] == 30);
    check(multiplier[multiplier.length - 1] == 300);
    check(Arrays.binarySearch(multiplier, 100) >= 0);
    check(Arrays.binarySearch(multiplier, 160) >= 0);

    int[] existing = SliderSteps.values(25, 300, 10, 137);
    int index = Arrays.binarySearch(existing, 137);
    check(index > 0 && existing[index - 1] == 130 && existing[index + 1] == 140);
    check(SliderSteps.values(1, 255, 10, -5)[0] == 1);
    check(SliderSteps.values(1, 255, 10, 500)[26] == 255);
    System.out.println("PASS AOD slider steps, endpoints and saved values");
  }
}
