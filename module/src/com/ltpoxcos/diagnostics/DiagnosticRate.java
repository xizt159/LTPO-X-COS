package com.ltpoxcos;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class DiagnosticRate {
  private DiagnosticRate() {}

  static String label(String value) {
    if ("none".equals(value)) return "None";
    if ("unknown".equals(value)) return "Unknown";
    if ("0".equals(value)) return "Off";
    try {
      float rate = Float.parseFloat(value);
      if (!Float.isFinite(rate) || rate < 0) return "Unknown";
      return new BigDecimal(Float.toString(rate))
              .setScale(2, RoundingMode.HALF_UP)
              .stripTrailingZeros()
              .toPlainString()
          + " Hz";
    } catch (NumberFormatException ignored) {
      return value;
    }
  }
}
