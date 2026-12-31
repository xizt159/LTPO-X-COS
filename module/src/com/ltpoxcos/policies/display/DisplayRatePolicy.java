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
              "benachrichtigungsleiste",
              "benachrichtigungsfeld",
              "benachrichtigungszentrale",
              "schnelleinstellungen",
              "kontrollzentrum",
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

  static int apply(
      int requestedRate,
      int lockRate,
      int cameraRate,
      int shadeRate,
      int launcherRate,
      boolean lockActive,
      boolean cameraActive,
      boolean shadeActive,
      boolean launcherActive) {
    int selected = 0;
    selected = activeRate(selected, lockRate, lockActive);
    selected = activeRate(selected, cameraRate, cameraActive);
    selected = activeRate(selected, shadeRate, shadeActive);
    selected = activeRate(selected, launcherRate, launcherActive);
    return selected == 0 ? requestedRate : selected;
  }

  private static int activeRate(int current, int rate, boolean active) {
    if (!active || rate <= 0) return current;
    return current == 0 ? rate : Math.min(current, rate);
  }

  static boolean cameraActive(
      int rate, boolean sensorActive, boolean fullscreen, boolean interactive, boolean keyguard) {
    return rate > 0 && sensorActive && fullscreen && interactive && !keyguard;
  }

  static boolean isShadeTitle(String title) {
    if (title == null) return false;
    StringBuilder normalized = new StringBuilder();
    title
        .toLowerCase(Locale.ROOT)
        .codePoints()
        .filter(Character::isLetter)
        .forEach(normalized::appendCodePoint);
    String value = normalized.toString();
    return SHADE_TITLES.contains(value)
        || value.contains("notificationshade")
        || value.contains("notificationpanel")
        || value.contains("quicksetting")
        || value.contains("controlcenter");
  }

}
