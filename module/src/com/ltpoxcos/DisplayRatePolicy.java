package com.ltpoxcos;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class DisplayRatePolicy {
  private static final Set<String> SHADE_TITLES =
      new HashSet<>(
          Arrays.asList(
              "notificationshade",
              "notificationpanel",
              "notificationcenter",
              "notificationcentre",
              "quicksettings",
              "quicksettingspanel",
              "controlcenter",
              "controlcentre",
              "voletdesnotifications",
              "panneaudesnotifications",
              "centredenotifications",
              "paramètresrapides",
              "réglagesrapides",
              "centredecontrôle",
              "通知栏",
              "通知面板",
              "通知中心",
              "快捷设置",
              "控制中心",
              "通知欄",
              "快捷設定"));

  private DisplayRatePolicy() {}

  static int ceiling(int requestedRate, int surfaceRate, boolean active) {
    return active && surfaceRate > 0 ? Math.min(requestedRate, surfaceRate) : requestedRate;
  }

  static int apply(
      int requestedRate,
      int lockRate,
      int cameraRate,
      int shadeRate,
      boolean lockActive,
      boolean cameraActive,
      boolean shadeActive) {
    int next = ceiling(requestedRate, lockRate, lockActive);
    next = ceiling(next, cameraRate, cameraActive);
    return ceiling(next, shadeRate, shadeActive);
  }

  static boolean isShadeTitle(String title) {
    if (title == null) return false;
    StringBuilder normalized = new StringBuilder();
    title
        .toLowerCase(Locale.ROOT)
        .codePoints()
        .filter(Character::isLetter)
        .forEach(normalized::appendCodePoint);
    return SHADE_TITLES.contains(normalized.toString());
  }
}
