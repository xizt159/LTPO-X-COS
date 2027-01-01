package com.ltpoxcos;

/** User-facing wording; no configuration keys or runtime policy. */
final class DisplayTexts {
  static final String ENABLE = "Enable display adjustments";
  static final String PER_APP = "Enable per-app refresh policies";
  static final String FAST_IDLE = "Shorter idle timeout";
  static final String IDLE_TABLES = "1 Hz idle tables";
  static final String LOW_LIGHT = "Allow idle at low brightness";
  static final String VIDEO = "Video refresh rate";
  static final String KEYBOARD = "Keyboard: 60 Hz ceiling";
  static final String DISABLE_LTPO = "Disable LTPO during interaction";
  static final String BATTERY_CAP = "Battery Saver Cap";
  static final String IDLE_144 = "144 → 120 while idle";
  static final String DEFAULT_MAX = "Default maximum";
  static final String ANIMATION = "Animation rate";
  static final String UNLOCK = "Unlock boost";
  static final String LOCK = "Lock screen rate";
  static final String CAMERA = "Camera rate";
  static final String SHADE = "Notification shade rate";
  static final String LAUNCHER = "Launcher rate";
  static final String SECTION_MASTER = "Display Adjustments";
  static final String ENABLE_DESC = "Independent of AOD features";
  static final String SECTION_REFRESH = "Refresh Rate";
  static final String OPEN_SETTINGS = "Open display settings";
  static final String OPEN_SETTINGS_DESC = "Open system refresh-rate controls";
  static final String DEFAULT_MAX_DESC = "Requested rate, not measured panel refresh";
  static final String REFRESH_INFO = "App, surface, launcher, and animation rates can override this default."
              + " System limits may reduce refresh. See Monitoring for rate status."
              + " Idle minimum: 1 Hz at 60/90/120 Hz; enable “" + IDLE_144 + "”"
              + " for 1 Hz at 144 Hz. At 165 Hz, the idle floor depends on firmware"
              + " (about 33–55 Hz).";
  static final String PER_APP_DESC = "Choose an adaptive ceiling per app in the native Supported apps page";
  static final String PER_APP_INFO = "Per-app rates are adaptive ceilings. System preserves native application policy.";
  static final String SUPPORTED_APPS = "Supported apps";
  static final String SUPPORTED_APPS_DESC = "Per-app refresh controls in system settings";
  static final String SECTION_SURFACES = "Surface & Animation Rates";
  static final String SURFACES_INFO = "Automatic follows the app/default rate. Surface and launcher selections apply only in"
              + " their active scene; Battery Saver and thermal limits still apply.";
  static final String LOCK_DESC = "Applies while locked and during wake and screen-off animations. Unlock boost may override it after authentication. AOD remains phone-controlled.";
  static final String LAUNCHER_DESC = "Applies only while a detected home launcher is foreground; can exceed the default maximum.";
  static final String CAMERA_DESC = "Caps camera controls when detected; the preview remains camera-controlled and may use a different rate.";
  static final String SHADE_DESC = "Uses native shade detection when available; accessibility is an optional fallback.";
  static final String SHADE_FALLBACK = "Notification shade fallback";
  static final String SHADE_FALLBACK_DESC = "Only needed if native detection is unavailable; never reads notifications.";
  static final String SECTION_LTPO = "LTPO & Interactions";
  static final String LOW_LIGHT_DESC = "Retain DC eligibility and the guarded native idle path";
  static final String IDLE_TABLES_DESC = "Adapt known 60/90/120/165 Hz tables; hardware confirmation is required";
  static final String IDLE_144_DESC = "Use the real 120 Hz timing for 1 Hz idle, then return to 144 Hz on interaction";
  static final String IDLE_144_INFO = "Switch only after static content and no input. No 120 Hz panel commands are copied into"
              + " the 144 Hz timing. Device testing is required.";
  static final String FAST_IDLE_DESC = "400 ms instead of 2500 ms for the known default profile; no forced sequence";
  static final String DISABLE_LTPO_DESC = "Hold the selected rate; video, keyboard and thermal ceilings still apply";
  static final String KEYBOARD_DESC = "Starts after 300 ms. Typing stays capped; page scrolling restores the normal rate"
              + " when keyboard bounds are available.";
  static final String VIDEO_DESC = "Choose how refresh rate adapts during video playback";
  static final String VIDEO_INFO = "Available modes:\n\n• System default: No additional video refresh-rate ceiling.\n"
              + "• Battery: Up to 60 Hz during verified idle playback.\n"
              + "• Cinema (experimental): Uses a cadence-compatible ceiling when supported and verified. "
              + "Otherwise follows normal policy.\n\nTouch restores normal interaction.";
  static final String SECTION_BATTERY = "Battery Saver";
  static final String BATTERY_CAP_DESC = "Limits the maximum to 60 Hz while Android Battery Saver is active; LTPO idle remains"
              + " adaptive.";
  static final String TAB_ACCESSIBILITY = "Display and Brightness";
  static final String TAB = "Display";
  static final String ANIMATION_DESC = "Refresh-rate ceiling for supported animations";
  static final String ANIMATION_INFO = "Available options:\n\n• Off: Leaves supported launcher and transition animations to native policy.\n"
            + "• Selected rate: Sets their ceiling.\n\nSurface, app, Battery Saver and thermal limits still apply.";
  static final String UNLOCK_DESC = "Temporary refresh-rate and performance boost after unlock";
  static final String UNLOCK_INFO = "Available options:\n\n• Off: Disables both module boosts.\n"
            + "• Selected rate: Sets the temporary refresh-rate boost and enables the performance boost.\n\n"
            + "Battery Saver and thermal limits still apply.";

  static final String DEFAULT_RATE_DIALOG = "Default maximum refresh rate";

  static final String ACCESSIBILITY_UNAVAILABLE = "Accessibility settings are unavailable.";

  private DisplayTexts() {}
}
