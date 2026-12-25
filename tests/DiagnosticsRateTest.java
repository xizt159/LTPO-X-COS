package com.ltpoxcos;

public final class DiagnosticsRateTest {
  private static void check(String input, String expected) {
    String actual = DiagnosticRate.label(input);
    if (!expected.equals(actual))
      throw new AssertionError(input + ": expected " + expected + ", got " + actual);
  }

  public static void main(String[] args) {
    check("120.00001", "120 Hz");
    check("165.0", "165 Hz");
    check("59.94", "59.94 Hz");
    check("59.945", "59.95 Hz");
    check("59.999", "60 Hz");
    check("0", "Off");
    check("none", "None");
    check("unknown", "Unknown");
    check("NaN", "Unknown");
    check("-10", "Unknown");
    check("unavailable", "unavailable");
    System.out.println("PASS diagnostic rate formatting");
  }
}
