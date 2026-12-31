package com.ltpoxcos;

import java.util.Arrays;

public class SliderStepsTest {
  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  public static void main(String[] args) {
    check(SliderSteps.aodLabel("multiplier", 25).equals("25%"));
    check(SliderSteps.aodLabel("multiplier", 100).equals("100%"));
    check(SliderSteps.aodLabel("dark", 0).equals("Auto"));
    check(SliderSteps.aodLabel("bright", 0).equals("Auto"));
    check(SliderSteps.aodLabel("fixed", 80).equals("100% (80)"));
    check(SliderSteps.aodLabel("dark", 96).equals("120% (96)"));
    check(SliderSteps.brightnessLabel(80).equals("100% (80)"));
    check(SliderSteps.brightnessLabel(160).equals("200% (160)"));
    check(SliderSteps.brightnessLabel(240).equals("300% (240)"));
    check(SliderSteps.brightnessLabel(255).equals("318.75% (255)"));
    check(SliderSteps.brightnessPercent(80).equals("100%"));
    int[] brightness = SliderSteps.brightnessValues(80);
    check(brightness.length == 30);
    for (int i = 0; i < 30; i++) check(brightness[i] == (i + 1) * 8);
    check(Arrays.binarySearch(SliderSteps.brightnessValues(83), 83) >= 0);
    check(Arrays.equals(brightness, SliderSteps.brightnessValues(255)));
    check(Arrays.equals(brightness, SliderSteps.brightnessValues(1)));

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
