package com.ltpoxcos;

/** User-facing wording; no configuration keys or runtime policy. */
final class ProfileTexts {
  static final String BATTERY = "Battery";
  static final String BALANCED = "Balanced";
  static final String PERFORMANCE = "Performance";
  static final String CUSTOM = "Custom";
  static final String BATTERY_DESC = "Prioritize battery life";
  static final String BALANCED_DESC = "Smooth everyday use";
  static final String PERFORMANCE_DESC = "Maximum responsiveness";
  static final String CUSTOM_DESC = "Your saved settings";
  static final String SECTION_PROFILE = "Profile";
  static final String SECTION_TROUBLESHOOTING = "Troubleshooting";
  static final String REAPPLY = "Reapply LTPO-X settings";
  static final String REAPPLY_DESC = "Request a reload without changing Battery Saver";
  static final String REAPPLY_ACCESSIBILITY = REAPPLY + ". " + REAPPLY_DESC + ".";
  static final String PROFILE_INFO = "Built-in profiles preserve independent settings. Custom restores saved settings; inactive brightness values stay remembered.";
  static final String RATE_PREFIX = "Up to ";
  static final String NOT_SAVED = "Not saved";
  static final String ACTIVE_SUFFIX = ", active";
  static final String NOT_SAVED_SUFFIX = ", not saved";
  static final String SAVE_HINT = "Save your current settings to create a Custom profile.";
  static final String DISCARD = "Discard";
  static final String REVERT = "Revert";
  static final String APPLY_PROFILE = "Apply Profile";
  static final String APPLY = "Apply";
  static final String SAVE_CUSTOM = "Save as Custom";

  static final String SAVE_FIRST = "Save a Custom profile first.";

  static final String UNSAVED = "Unsaved changes";
  static final String UNSAVED_PREFIX = UNSAVED + " (";

  static final String CONFIRM_REPLACE = "Applying another profile will replace your unsaved edits."
            + " Your saved Custom profile will remain unchanged.";

  static final String SAVED = "Custom profile saved.";

  static final String REAPPLY_SUCCESS = "Reapply requested; the resulting rate is not verified.";

  static final String REAPPLY_FAILURE = "Could not request settings reapply.";

  static final String UNSAVED_SUFFIX = ", unsaved changes";

  private ProfileTexts() {}
}
