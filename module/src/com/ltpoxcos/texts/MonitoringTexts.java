package com.ltpoxcos;

/** User-facing wording; no configuration keys or runtime policy. */
final class MonitoringTexts {
  static final String SYSTEM_SERVER = "System Server";
  static final String SYSTEM_UI = "SystemUI";
  static final String OPLUS_AOD = "OPlus AOD";
  static final String SECTION_REFRESH = "Refresh Rate";
  static final String SECTION_STARTUP = "Startup";
  static final String BOOT_NOTIFICATION = "Boot notification";
  static final String BOOT_NOTIFICATION_DESC = "Show a quiet notification when LTPO-X has loaded its settings after the next reboot. Requires notification permission.";
  static final String BOOT_CHANNEL = "Startup status";
  static final String BOOT_NOTIFICATION_TITLE = "LTPO-X is ready";
  static final String BOOT_NOTIFICATION_MESSAGE = "Settings loaded. Tap to open Monitoring.";
  static final String BOOT_PERMISSION_INFO = "Allow LTPO-X notifications in Android settings to use this feature. Then turn Boot notification on again.";
  static final String BOOT_PERMISSION_SETTINGS = "Notification settings";
  static final String BOOT_PERMISSION_SETTINGS_FAILURE = "Could not open notification settings.";
  static final String READ_OVERLAY = "Checking refresh-rate overlay";
  static final String BOOT_SETTING_FAILURE = "Could not change the boot notification setting.";
  static final String SECTION_DIAGNOSTICS = "Diagnostics";
  static final String RATE_INFO = "Reported limits, not measured panel Hz. Opening LTPO-X may change the scene.";
  static final String REFRESH = "Refresh";
  static final String REFRESH_SUCCESS = "Diagnostic snapshots reloaded.";
  static final String REFRESH_FAILURE = "Could not reload diagnostics.";
  static final String REFRESH_ACCESSIBILITY = "Reload diagnostic snapshots";
  static final String EXPORT = "Export";
  static final String EXPORT_ACCESSIBILITY = "Reload and export full diagnostic snapshots";
  static final String NO_REPORT = "No status reported yet.";
  static final String NO_REPORT_SUFFIX = " (No report)";
  static final String RATE_UNAVAILABLE_TITLE = "Rate Status (Unavailable)";
  static final String RATE_STATUS = "Rate Status";
  static final String LAST_REPORTED = "Last reported: ";
  static final String LAST_REPORTED_LINE = "\n" + LAST_REPORTED;
  static final String RATE_UNAVAILABLE = "Rate status unavailable.";
  static final String LOAD_FAILURE = "Unable to load diagnostics: ";
  static final String UNKNOWN_TIME = "unknown";
  static final String TAB = "Monitoring";
  static final String SHOW_RATE = "Show refresh rate";
  static final String SHOW_RATE_DESC = "Green indicator in the top-left corner.";
  static final String UNKNOWN = "Unknown";
  static final String NO_RATE_REPORT = "No rate status reported yet.";
  static final String DEFAULT_MAX_PREFIX = "Default max: ";
  static final String APP_POLICY_LINE = "\nApp policy: ";
  static final String POLICY_CAP_LINE = "\nPolicy cap: ";
  static final String CAP_SOURCE_LINE = "\nCap source: ";
  static final String RESOLVED_MAX_LINE = "\nResolved max (physical / render): ";
  static final String ANIMATION_LINE = "\nAnimation: ";
  static final String PANEL_RATE_LINE = "\nPanel rate: ";
  static final String UNVERIFIED = "Unverified";
  static final String VERSION_PREFIX = "Version: ";
  static final String POLICY_LINE = ")"
        + "\nPolicy: ";
  static final String READY = "Ready";
  static final String NOT_READY = "Not ready";
  static final String HOOKS_LINE = "\nHooks (vote / scene / focus): ";
  static final String RATE_MAP_LINE = "\nRate map: ";
  static final String CONFIG_LINE = "\nConfiguration: ";
  static final String BOUND = "Bound";
  static final String MISSING = "Missing";
  static final String EXACT_HOOKS_PREFIX = "Exact hooks: ";
  static final String FAILURES_LINE = "\nFailures: ";
  static final String LAST_FAILURE_LINE = "\nLast failure: ";

  static final String PICKER_FAILURE = "File picker unavailable";

  static final String EXPORT_SUCCESS = "Diagnostics exported";

  static final String EXPORT_FAILURE = "Could not export diagnostics";

  static final String OVERLAY_READ_FAILURE = "Could not read the refresh-rate overlay state. Grant root access,"
                                  + " then try again.\n\n";

  static final String OVERLAY_WRITE_FAILURE = "Could not change the setting. Make sure root access is granted, then"
                                  + " try again.\n\n";

  static final String EXPORTED_PREFIX = "Exported: ";
  static final String INSTALLED_BUILD = "Installed APK build:";
  static final String REPORTED_BUILD = "System server reported build:";
  static final String CONFIGURATION = "Saved configuration:";
  static final String CONFIGURATION_UNAVAILABLE = "Configuration unavailable.";
  static final String BUILD_MATCH = "matches installed APK";
  static final String BUILD_UNAVAILABLE = "unavailable";

  // Temporary COS17 tester build only.
  static final String NATIVE_SNAPSHOT_TITLE = "Native display evidence";
  static final String NATIVE_SNAPSHOT_NOTE = "Last explicit capture, not live. Display and VRR snapshots are consecutive, not atomic. Switches indicate configuration, not physical idle.";
  static final String TEST_SECTION = "Test diagnostics";
  static final String TEST_INFO = "Root required. Start capture, then switch to the affected screen within 20 seconds. For idle, leave it still for at least 10 seconds. For animation, repeat the transition until capture starts. Stay on the test screen until collection finishes, then return here to export. Includes native display, VRR and scheduler snapshots, filtered panel-family hints, OEM file fingerprints and a read-only evidence summary. Captures contain technical app/window names; review before sharing. A new capture replaces the previous one.";
  static final String TEST_CAPTURE = "Capture";
  static final String TEST_EXPORT = "Export capture";
  static final String TEST_EMPTY = "No test capture yet.";
  static final String TEST_ROOT = "Checking root access…";
  static final String TEST_WAITING = "20-second countdown started. Switch to the affected screen now.";
  static final String TEST_COLLECTING = "Collecting native diagnostics…";
  static final String TEST_READY = "Capture ready to export.";
  static final String TEST_PARTIAL = "Capture ready; some commands returned incomplete output.";
  static final String TEST_FAILED = "Capture failed. Check root access and try again.";

  private MonitoringTexts() {}
}
