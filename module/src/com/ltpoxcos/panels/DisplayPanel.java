package com.ltpoxcos;

import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Arrays;

final class DisplayPanel {
  private final MainActivity ui;

  DisplayPanel(MainActivity ui) {
    this.ui = ui;
  }

  void buildView() {
    LinearLayout l = ui.group("Display & Brightness");
    ui.toggle(l, "refresh", "Enable display adjustments", "Independent of AOD features", null);
    boolean enabled = ui.on("refresh");
    if (enabled) ui.profileSegment(l);
    if (enabled) {
      l = ui.group("Troubleshooting");
      LinearLayout row = new LinearLayout(ui);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
      row.setBackground(ui.ripple(Color.TRANSPARENT, 12));
      LinearLayout labels = ui.vertical();
      labels.addView(ui.text("Reapply LTPO-X settings", 16, ui.ink));
      labels.addView(ui.text("Request a reload without changing Battery Saver", 12, ui.muted));
      row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
      TextView icon = ui.text("↻", 24, ui.ink);
      icon.setGravity(Gravity.CENTER);
      row.addView(icon, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
      row.setContentDescription(
          "Reapply LTPO-X settings. Request a reload without changing Battery Saver.");
      row.setOnClickListener(v -> ui.requestReapply());
      ui.reapplyButton = row;
      ui.addSettingCard(l).addView(row);
    }
    l = ui.group("Refresh rate");
    ui.action(
        l,
        "Open display settings",
        "Open system refresh-rate controls",
        false,
        ui::openRefreshRateSettings);
    if (enabled) {
      ui.action(
          l,
          "Default maximum: " + ui.state.getInt("rate", 165) + " Hz",
          "Requested rate, not measured panel refresh",
          true,
          () -> {
            int selected = Arrays.binarySearch(ui.hz, ui.state.getInt("rate", 165));
            new AlertDialog.Builder(ui)
                .setTitle("Default maximum refresh rate")
                .setSingleChoiceItems(
                    ui.rates,
                    Math.max(0, selected),
                            (d, n) -> {
                              Bundle b = new Bundle();
                              b.putInt("rate", ui.hz[n]);
                              b.putString("preset", "custom");
                              ui.write(b);
                              d.dismiss();
                              ui.renderPreservingScroll();
                            })
                .setNegativeButton("Cancel", null)
                .show();
          });
      ui.info(
          l,
          "App, surface, launcher, and animation rates can override this default."
              + " System limits may reduce refresh. See Diagnostics for rate status."
              + " Idle minimum: 1 Hz at 60/90/120 Hz; enable “144 → 120 while idle”"
              + " for 1 Hz at 144 Hz. At 165 Hz, the idle floor depends on firmware"
              + " (about 33–55 Hz).");
      ui.toggle(
          l,
          "disable_ltpo",
          "Disable LTPO during interaction",
          "Hold the selected rate; video, keyboard and thermal ceilings still apply",
          "refresh");
      ui.toggle(
          l,
          "app_policies",
          "Enable per-app refresh policies",
          "Choose fixed or variable per app in the native Supported apps page",
          "refresh");
      ui.info(
          l,
          "Fixed per-app policies use the vendor rate request where available while that app is foreground."
              + " This may use more battery during active use; variable policies do not use the vendor pin.");
      ui.action(
          l,
          "Supported apps",
          "Per-app refresh controls in system settings",
          false,
          ui::openSupportedApps);
      l = ui.group("Surface & animation rates");
      ui.info(
          l,
          "Automatic follows the app/default rate. Surface and launcher selections apply only in"
              + " their active scene; Battery Saver and thermal limits still apply.");
      ui.displayRate(
          l,
          "lock_rate",
          "Lock screen rate",
          "Applies while locked and during wake, unlock, and screen-off animations. AOD remains phone-controlled.");
      ui.displayRate(
          l,
          "launcher_rate",
          "Launcher rate",
          "Applies only while a detected home launcher is foreground; can exceed the default maximum.");
      ui.animationRate(l);
      ui.displayRate(
          l,
          "camera_rate",
          "Camera rate",
          "Caps camera controls when detected; the preview remains camera-controlled and may use a different rate.");
      ui.displayRate(
          l,
          "shade_rate",
          "Notification shade rate",
          "Optional service detects when the notification shade is open.",
          "ACCESS");
      ui.action(
          l,
          "Notification shade accessibility",
          "Detects shade state; never reads notifications.",
          false,
          ui::openNotificationShadeAccessibility);
      l = ui.group("Battery Saver");
      ui.toggle(
          l,
          "battery_saver_cap",
          "Battery Saver Cap",
          "Limits the maximum to 60 Hz while Android Battery Saver is active; LTPO idle remains"
              + " adaptive.",
          "refresh");
      l = ui.group("LTPO and interaction");
      ui.toggle(
          l,
          "low_light",
          "Allow idle at low brightness",
          "Retain DC eligibility and the guarded native idle path",
          "refresh");
      ui.toggle(
          l,
          "tables",
          "1 Hz idle tables",
          "Adapt known 60/90/120/165 Hz tables; hardware confirmation is required",
          "refresh");
      ui.toggle(
          l,
          "fast_idle",
          "Shorter idle timeout",
          "600 ms instead of 2500 ms for the known default profile; no forced sequence",
          "refresh");
      ui.toggle(
          l,
          "ime",
          "Keyboard: 60 Hz ceiling",
          "Starts after 300 ms. Typing stays capped; page scrolling restores the normal rate"
              + " when keyboard bounds are available.",
          "refresh");
      ui.toggle(
          l,
          "video",
          "Video: 30–60 Hz while watching",
          "After content settles and input stops; scrolling immediately restores the interaction"
              + " ceiling",
          "refresh");
    }
    l = ui.group("Developer options");
    ui.refreshRateOverlayToggle(l);
    if (enabled) {
      ui.toggle(
          l,
          "gate144",
          "144 → 120 while idle",
          "Use the real 120 Hz timing for 1 Hz idle, then return to 144 Hz on interaction",
          "refresh");
      ui.info(
          l,
          "Switch only after static content and no input. No 120 Hz panel commands are copied into"
              + " the 144 Hz timing. Device testing is required.");
    }
    ui.syncRefreshRateOverlayState();
  }

}
