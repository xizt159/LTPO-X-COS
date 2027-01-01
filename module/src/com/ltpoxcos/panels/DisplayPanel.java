package com.ltpoxcos;

import android.widget.LinearLayout;

final class DisplayPanel {
  private final MainActivity ui;

  DisplayPanel(MainActivity ui) {
    this.ui = ui;
  }

  void buildView() {
    LinearLayout l = ui.group(DisplayTexts.SECTION_MASTER);
    ui.toggle(l, "refresh", DisplayTexts.ENABLE, DisplayTexts.ENABLE_DESC, null);
    boolean enabled = ui.on("refresh");
    l = ui.group(DisplayTexts.SECTION_REFRESH);
    ui.action(
        l,
        DisplayTexts.OPEN_SETTINGS,
        DisplayTexts.OPEN_SETTINGS_DESC,
        false,
        CommonTexts.ROOT,
        ui::openRefreshRateSettings);
    if (enabled) {
      ui.action(
          l,
          DisplayTexts.DEFAULT_MAX + ": " + ui.state.getInt("rate", 165) + " Hz",
          DisplayTexts.DEFAULT_MAX_DESC,
          true,
          () -> RateChoiceDialog.showDefault(ui, ui.state.getInt("rate", 165), ui.hz));
      ui.info(
          l,
          DisplayTexts.REFRESH_INFO);
      ui.toggle(
          l,
          "app_policies",
          DisplayTexts.PER_APP,
          DisplayTexts.PER_APP_DESC,
          "refresh");
      ui.info(
          l,
          DisplayTexts.PER_APP_INFO);
      ui.action(
          l,
          DisplayTexts.SUPPORTED_APPS,
          DisplayTexts.SUPPORTED_APPS_DESC,
          false,
          CommonTexts.ROOT,
          ui::openSupportedApps);
      l = ui.group(DisplayTexts.SECTION_SURFACES);
      ui.info(
          l,
          DisplayTexts.SURFACES_INFO);
      ui.displayRate(
          l,
          "lock_rate",
          DisplayTexts.LOCK,
          DisplayTexts.LOCK_DESC);
      ui.unlockRate(l);
      ui.info(l, DisplayTexts.UNLOCK_INFO);
      ui.displayRate(
          l,
          "launcher_rate",
          DisplayTexts.LAUNCHER,
          DisplayTexts.LAUNCHER_DESC);
      ui.animationRate(l);
      ui.info(l, DisplayTexts.ANIMATION_INFO);
      ui.displayRate(
          l,
          "camera_rate",
          DisplayTexts.CAMERA,
          DisplayTexts.CAMERA_DESC);
      ui.displayRate(
          l,
          "shade_rate",
          DisplayTexts.SHADE,
          DisplayTexts.SHADE_DESC);
      ui.action(
          l,
          DisplayTexts.SHADE_FALLBACK,
          DisplayTexts.SHADE_FALLBACK_DESC,
          false,
          CommonTexts.ACCESSIBILITY,
          ui::openNotificationShadeAccessibility);
      l = ui.group(DisplayTexts.SECTION_LTPO);
      ui.toggle(
          l,
          "low_light",
          DisplayTexts.LOW_LIGHT,
          DisplayTexts.LOW_LIGHT_DESC,
          "refresh");
      ui.toggle(
          l,
          "tables",
          DisplayTexts.IDLE_TABLES,
          DisplayTexts.IDLE_TABLES_DESC,
          "refresh");
      ui.toggle(
          l,
          "gate144",
          DisplayTexts.IDLE_144,
          DisplayTexts.IDLE_144_DESC,
          "refresh",
          CommonTexts.EXPERIMENTAL);
      ui.info(
          l,
          DisplayTexts.IDLE_144_INFO);
      ui.toggle(
          l,
          "fast_idle",
          DisplayTexts.FAST_IDLE,
          DisplayTexts.FAST_IDLE_DESC,
          "refresh");
      ui.toggle(
          l,
          "disable_ltpo",
          DisplayTexts.DISABLE_LTPO,
          DisplayTexts.DISABLE_LTPO_DESC,
          "refresh");
      ui.toggle(
          l,
          "ime",
          DisplayTexts.KEYBOARD,
          DisplayTexts.KEYBOARD_DESC,
          "refresh");
      int videoMode = VideoMode.mode(ui.state);
      ui.action(l, DisplayTexts.VIDEO + ": " + VideoMode.label(videoMode),
          DisplayTexts.VIDEO_DESC, true,
          () -> ChoiceDialog.show(ui, DisplayTexts.VIDEO,
              new String[] {VideoMode.label(0), VideoMode.label(1), VideoMode.label(2)},
              videoMode, selected -> {
                if (selected != videoMode) ui.write(VideoMode.select(selected));
              }));
      ui.info(l, DisplayTexts.VIDEO_INFO);
      l = ui.group(DisplayTexts.SECTION_BATTERY);
      ui.toggle(
          l,
          "battery_saver_cap",
          DisplayTexts.BATTERY_CAP,
          DisplayTexts.BATTERY_CAP_DESC,
          "refresh");
    }
  }

}
