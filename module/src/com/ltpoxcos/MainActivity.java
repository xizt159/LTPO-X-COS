package com.ltpoxcos;

import android.app.*;
import android.content.*;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.Date;
import java.util.Locale;
import java.util.Scanner;
import java.util.TreeSet;

/** Rounded cards, dock navigation, and root only for explicitly requested actions. */
public final class MainActivity extends Activity {
  private static final ReapplyCooldown REAPPLY_COOLDOWN = new ReapplyCooldown();
  private boolean restarting;
  View reapplyButton;
  private DisplayPanel display;
  private AodPanel aod;
  private DiagnosticsPanel diagnostics;
  private ProfilesPanel profiles;
  private FeatureToggle refreshRateOverlaySwitch;
  private ProgressBar refreshRateOverlayPending;
  private FeatureToggle bootNotificationSwitch;
  private final FeatureToggle.Cooldowns toggleCooldowns = new FeatureToggle.Cooldowns();
  private final OverlaySwitchState overlayState = new OverlaySwitchState();
  private final OverlaySwitchState.Presentation overlayPresentation =
      new OverlaySwitchState.Presentation();
  private boolean activityStarted;
  private final Runnable overlayReveal = () -> {
    FeatureToggle toggle = refreshRateOverlaySwitch;
    if (activityStarted && toggle != null && !isFinishing() && !isDestroyed())
      updateOverlaySwitch(toggle);
  };
  private boolean bootNotificationPermissionPending;
  private Runnable pendingToggleRefresh;
  private static final String SUPPORTED_APPS_FRAGMENT =
      "com.oplus.settings.feature.display.refreshhigh.ScreenRefreshHighAppNewFragment";
  private static final String REFRESH_RATE_FRAGMENT =
      "com.oplus.settings.feature.display.ScreenRefreshRateFragment";
  private static final String SUPPORTED_APPS_COMPONENT =
      "com.android.settings/com.oplus.settings.OplusSubSettings";

  @Override
  protected void onStart() {
    super.onStart();
    activityStarted = true;
  }

  @Override
  protected void onStop() {
    activityStarted = false;
    cancelOverlayReveal();
    finishOverlayFade();
    // A real departure may allow the native Developer options to change the overlay.
    // The notification permission dialog cannot change that setting.
    if (!bootNotificationPermissionPending) overlayState.invalidate();
    super.onStop();
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (colors != null && !colors.samePalette(UiColors.from(this))) {
      recreate();
      return;
    }
    syncRefreshRateOverlayState();
    syncBootNotificationState();
    if (state != null) {
      boolean refreshWasEnabled = on("refresh");
      load();
      updateProfileIndicator();
      if (tab == 3) {
        if (refreshWasEnabled != on("refresh")) renderPreservingScroll();
        else {
          profiles.refresh();
          updateReapplyButton();
        }
      }
    }
    if (tab == 2 && diagnostics != null) diagnostics.refresh();
  }

  private static final int EXPORT_DIAGNOSTICS = 7041;
  private static final int BOOT_NOTIFICATION_PERMISSION = 7042;

  private String pendingDiagnosticsExport;

  void exportDiagnostics(String snapshot) {
    pendingDiagnosticsExport = snapshot;
    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("text/plain");
    intent.putExtra(Intent.EXTRA_TITLE, "LTPO-X-diagnostics-" +
        new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date()) + ".txt");
    try { startActivityForResult(intent, EXPORT_DIAGNOSTICS); }
    catch (RuntimeException e) { Toast.makeText(this, MonitoringTexts.PICKER_FAILURE, Toast.LENGTH_SHORT).show(); }
  }

  @Override protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request != EXPORT_DIAGNOSTICS) return;
    if (result != RESULT_OK || data == null || data.getData() == null) { pendingDiagnosticsExport = null; return; }
    android.net.Uri uri = data.getData();
    final String snapshot = pendingDiagnosticsExport;
    pendingDiagnosticsExport = null;
    new Thread(() -> {
      boolean success = false;
      try {
        if (snapshot == null) throw new IOException("No diagnostic snapshot");
        String report = "LTPO-X\n" + Build.MODEL + "\n" + Build.DISPLAY
            + "\n" + systemVersion() + "\n" + MonitoringTexts.EXPORTED_PREFIX
            + DiagnosticExportFormat.timestamp(System.currentTimeMillis()) + "\n" + snapshot;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
          if (out == null) throw new IOException("Cannot open destination");
          out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        success = true;
      } catch (Exception ignored) {}
      final boolean saved = success;
      runOnUiThread(() -> Toast.makeText(this, saved ? MonitoringTexts.EXPORT_SUCCESS : MonitoringTexts.EXPORT_FAILURE, Toast.LENGTH_SHORT).show());
    }, "LTPO-DiagnosticsExport").start();
  }

  String diagnosticBuildInfo() {
    try {
      return (String) Class.forName("com.ltpoxcos.GeneratedBuildInfo", false,
          MainActivity.class.getClassLoader()).getField("VALUE").get(null);
    } catch (ReflectiveOperationException error) {
      try {
        android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
        return "version=" + info.versionName + ",versionCode=" + info.getLongVersionCode()
            + ",buildMetadata=unavailable";
      } catch (Exception unavailable) {
        return "buildMetadata=unavailable";
      }
    }
  }

  private String version() {
    try {
      return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (Exception e) {
      return "1.0.1";
    }
  }

  private String systemVersion() {
    return SystemVersion.label(
        systemProperty("ro.oxygenos.version", "ro.oxygen.version"),
        systemProperty("ro.build.version.oplusrom"),
        Build.DISPLAY + " " + systemProperty("ro.build.version.ota"),
        Build.VERSION.RELEASE,
        Build.MANUFACTURER);
  }

  private String systemProperty(String... keys) {
    for (String key : keys)
      try {
        String value =
            (String)
                Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class, String.class)
                    .invoke(null, key, "");
        if (value != null && !value.isEmpty()) return value;
      } catch (ReflectiveOperationException | SecurityException | LinkageError ignored) {
      }
    return "";
  }

  private void help() {
    new AlertDialog.Builder(this)
        .setTitle("How to activate")
        .setMessage(
            "Enable LTPO-X (COS) in LSPosed for Android, Settings, SystemUI and AOD, then reboot."
                + " The Settings scope is required for LTPO-X refresh-rate choices to appear in"
                + " system settings. Display adjustments selects High (165 Hz) and restores your"
                + " previous setting when disabled. A 165 Hz panel reading does not guarantee that"
                + " every app renders 165 frames per second: firmware app limits, adaptive idle,"
                + " thermal limits and app frame pacing can lower it. Set the default maximum for"
                + " ordinary apps, then use per-app, surface, launcher, or animation rates for"
                + " exceptions. On some firmware,"
                + " testing Standard mode instead of High can avoid OEM per-app caps. Disable"
                + " overlapping display modules. AOD availability changes may require reopening its"
                + " settings or restarting its scopes.")
        .setPositiveButton("Close", null)
        .setNeutralButton("GitHub Releases", (dialog, which) -> openReleases())
        .show();
  }

  private void openReleases() {
    try {
      startActivity(
          new Intent(
              Intent.ACTION_VIEW,
              android.net.Uri.parse("https://github.com/xizt159/LTPO-X-COS/releases")));
    } catch (ActivityNotFoundException error) {
      Toast.makeText(this, "No app is available to open GitHub Releases.", Toast.LENGTH_LONG).show();
    }
  }

  void openSupportedApps() {
    openSettingsFragmentAsRoot(SUPPORTED_APPS_FRAGMENT, "Supported apps");
  }

  void openRefreshRateSettings() {
    openSettingsFragmentAsRoot(REFRESH_RATE_FRAGMENT, "Refresh rate");
  }

  private void openSettingsFragmentAsRoot(String fragment, String title) {
    new Thread(
            () -> {
              String failure;
              try {
                startSettingsFragmentAsRoot(fragment, title);
                return;
              } catch (IOException e) {
                failure = e.getMessage();
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                failure = "The root launch was interrupted.";
              }
              String message = failure;
              runOnUiThread(() -> openDisplaySettingsFallback(title, message));
            },
            "OpenSettingsFragment")
        .start();
  }

  private void startSettingsFragmentAsRoot(String fragment, String title)
      throws IOException, InterruptedException {
    String command =
        "am start --user 0 -a android.intent.action.MAIN -n "
            + SUPPORTED_APPS_COMPONENT
            + " --es ':settings:show_fragment' '"
            + fragment
            + "'"
            + " --es ':settings:show_fragment_title' '"
            + title
            + "'"
            + " --ez ':settings:show_fragment_as_subsetting' true";
    java.lang.Process process =
        new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
    try {
      if (!process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {
        process.destroyForcibly();
        throw new IOException("Timed out waiting for the Settings screen to open.");
      }
    } catch (InterruptedException e) {
      process.destroyForcibly();
      throw e;
    }
    String output;
    try (Scanner scanner = new Scanner(process.getInputStream()).useDelimiter("\\A")) {
      output = scanner.hasNext() ? scanner.next().trim() : "";
    }
    if (process.exitValue() != 0 || output.contains("Exception") || output.contains("Error")) {
      throw new IOException(
          output.isEmpty() ? "Root launch exited with status " + process.exitValue() : output);
    }
  }

  private void openDisplaySettingsFallback(String title, String failure) {
    try {
      startActivity(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS));
      new AlertDialog.Builder(this)
          .setTitle(title)
          .setMessage(
              "Could not open "
                  + title
                  + " directly; opened Display settings instead.\n\n"
                  + failure)
          .setPositiveButton(CommonTexts.OK, null)
          .show();
    } catch (ActivityNotFoundException e) {
      new AlertDialog.Builder(this)
          .setTitle(title)
          .setMessage("Could not open Display settings.\n\n" + e.getMessage())
          .setPositiveButton(CommonTexts.OK, null)
          .show();
    }
  }

  private void restartScopes() {
    if (restarting) return;
    new AlertDialog.Builder(this)
        .setTitle("Restart scopes")
        .setMessage(
            "Root is required to restart running Settings, SystemUI and OPlus AOD processes."
                + " Settings may close and unsaved changes there may be lost."
                + " The interface may briefly disappear. Launcher is not restarted; its LTPO-X"
                + " policies run in system_server. Android/system_server requires a full reboot."
                + " Reboot after installing or updating the APK.")
        .setPositiveButton(
            "Restart",
            (dialog, w) -> {
              restarting = true;
              new Thread(
                      () -> {
                        boolean granted = false, ok = false, failed = false;
                        try {
                          granted = ScopeRestart.root();
                          if (granted) ok = ScopeRestart.restart();
                        } catch (IOException error) {
                          android.util.Log.e("LTPO-X-COS", "Unable to restart scopes", error);
                          failed = true;
                        } catch (InterruptedException error) {
                          Thread.currentThread().interrupt();
                          android.util.Log.e("LTPO-X-COS", "Scope restart interrupted", error);
                          failed = true;
                        }
                        final boolean root = granted, done = ok, error = failed;
                        runOnUiThread(
                            () -> {
                              restarting = false;
                              if (isFinishing()) return;
                              new AlertDialog.Builder(this)
                                  .setTitle(done ? "Restart requested" : "Scope restart")
                                  .setMessage(
                                      done
                                          ? "Restart requests sent to running Settings, SystemUI"
                                              + " and OPlus AOD processes. A full reboot is still"
                                              + " required for Android/system_server."
                                          : error
                                              ? "Could not complete the restart request. Check the"
                                                  + " app log or reboot the phone."
                                              : !root
                                                  ? "Root was not granted or could not be verified."
                                                      + " Restart the processes manually or reboot."
                                                  : "Restart request failed or timed out. Restart"
                                                      + " the processes manually or reboot.")
                                  .setPositiveButton(CommonTexts.OK, null)
                                  .show();
                            });
                      },
                      "RestartScopes")
                  .start();
            })
        .setNegativeButton(CommonTexts.CANCEL, null)
        .show();
  }

  private int tab = 0, bg;
  int card, accent;
  UiColors colors;
  int ink, muted;
  Bundle state;
  private LinearLayout root, body, lastSettingGroup, lastSettingCard;
  private View profileDot, profileTab;
  private ScrollView contentScroll;
  int[] hz = RateChoiceDialog.standardRates();

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    if (b != null) pendingDiagnosticsExport = b.getString("pendingDiagnosticsExport");
    display = new DisplayPanel(this);
    aod = new AodPanel(this);
    diagnostics = new DiagnosticsPanel(this, b);
    profiles = new ProfilesPanel(this);
    if (b != null) {
      tab = b.getInt("tab");
    } else if (BootNotification.OPEN_MONITORING.equals(getIntent().getAction())) {
      tab = 2;
    }
    detectRefreshRates();
    render();
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    if (BootNotification.OPEN_MONITORING.equals(intent.getAction()) && tab != 2) {
      tab = 2;
      render();
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putString("pendingDiagnosticsExport", pendingDiagnosticsExport);
    b.putInt("tab", tab);
    diagnostics.saveState(b);
  }

  int dp(float n) {
    return ScreenLayout.dp(this, n);
  }

  private void load() {
    state = getContentResolver().call(Config.URI, "read", null, null);
    if (state == null) state = new Bundle();
  }

  boolean on(String k) {
    return state.getBoolean(k, Config.defaultOn(k));
  }

  private void save(String key, boolean val) {
    Bundle b = new Bundle();
    b.putBoolean(key, val);
    if (!"refresh".equals(key)) b.putString("preset", "custom");
    write(b);
  }

  private void applyPreset(String preset) {
    if ("custom".equals(preset)) {
      if (!state.getBoolean("custom_profile_saved", false)) {
        Toast.makeText(this, ProfileTexts.SAVE_FIRST, Toast.LENGTH_LONG).show();
        return;
      }
      state =
          getContentResolver()
              .call(Config.URI, "load_custom_profile", null, null);
      if (state == null) throw new IllegalStateException("Could not load custom profile");
    } else {
      write(Config.preset(preset));
    }
    renderPreservingScroll();
  }

  boolean hasUnsavedProfileChanges() {
    return state.getBoolean("profile_unsaved", true);
  }

  void selectProfile(String preset) {
    if ("custom".equals(preset) && !state.getBoolean("custom_profile_saved", false)) {
      applyPreset(preset);
      return;
    }
    if (!hasUnsavedProfileChanges()) {
      applyPreset(preset);
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle(ProfileTexts.UNSAVED)
        .setMessage(ProfileTexts.CONFIRM_REPLACE)
        .setPositiveButton(ProfileTexts.APPLY_PROFILE, (dialog, which) -> applyPreset(preset))
        .setNegativeButton(CommonTexts.CANCEL, null)
        .show();
  }

  void revertActiveProfile() {
    applyPreset(state.getString("profile_baseline", "custom"));
  }

  void saveCurrentProfile() {
    state = getContentResolver().call(Config.URI, "save_custom_profile", null, null);
    if (state == null) throw new IllegalStateException("Could not save custom profile");
    Toast.makeText(this, ProfileTexts.SAVED, Toast.LENGTH_SHORT).show();
    renderPreservingScroll();
  }

  void requestReapply() {
    if (!on("refresh")) return;
    if (!REAPPLY_COOLDOWN.begin(SystemClock.elapsedRealtime())) return;
    updateReapplyButton();
    boolean requested = false;
    try {
      Config.requestReapply(this);
      requested = true;
      Toast.makeText(this, ProfileTexts.REAPPLY_SUCCESS, Toast.LENGTH_LONG)
          .show();
    } catch (RuntimeException error) {
      android.util.Log.e("LTPO-X-COS", "Unable to request settings reapply", error);
      Toast.makeText(this, ProfileTexts.REAPPLY_FAILURE, Toast.LENGTH_LONG).show();
    } finally {
      REAPPLY_COOLDOWN.finish(SystemClock.elapsedRealtime(), requested);
      updateReapplyButton();
    }
  }

  private void updateReapplyButton() {
    View button = reapplyButton;
    if (button == null) return;
    button.removeCallbacks(reapplyReady);
    long now = SystemClock.elapsedRealtime();
    boolean enabled = state != null && on("refresh") && REAPPLY_COOLDOWN.available(now);
    button.setEnabled(enabled);
    button.setAlpha(enabled ? 1f : 0.45f);
    long remaining = REAPPLY_COOLDOWN.remaining(now);
    if (remaining > 0) button.postDelayed(reapplyReady, remaining);
  }

  private final Runnable reapplyReady = this::updateReapplyButton;

  void write(Bundle b) {
    getContentResolver().call(Config.URI, "write", null, b);
    load();
    updateProfileIndicator();
  }

  private GradientDrawable shape(int color, int radius) {
    return ScreenLayout.shape(this, color, radius);
  }

  RippleDrawable ripple(int color, int radius) {
    return ScreenLayout.ripple(this, color, radius);
  }

  RippleDrawable outlinedRipple(int color, int radius, int strokeColor) {
    return ScreenLayout.outlinedRipple(this, color, radius, strokeColor);
  }

  TextView text(String value, int size, int color) {
    return ScreenLayout.text(this, value, size, color);
  }

  private LinearLayout vertical() {
    return ScreenLayout.vertical(this);
  }

  private void render() {
    cancelPendingToggleRefresh();
    clearOverlayPresentation();
    bootNotificationSwitch = null;
    profiles.clear();
    profileDot = null;
    profileTab = null;
    load();
    boolean dark = (getResources().getConfiguration().uiMode & 0x30) == 0x20;
    colors = UiColors.from(this);
    bg = colors.background;
    card = colors.card;
    ink = colors.text;
    muted = colors.muted;
    accent = colors.accent;
    ScreenLayout.styleSystemBars(this, bg, dark);
    root = ScreenLayout.root(this, bg, 3);
    root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    setContentView(root);
    LinearLayout header = new LinearLayout(this);
    header.setGravity(Gravity.CENTER_VERTICAL);
    root.addView(header);
    LinearLayout heading = vertical();
    header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
    TextView title = text("LTPO-X (COS)", 28, ink);
    title.setTypeface(null, Typeface.BOLD);
    title.setSingleLine(true);
    title.setEllipsize(TextUtils.TruncateAt.END);
    title.setAutoSizeTextTypeUniformWithConfiguration(
        16, 28, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    title.setIncludeFontPadding(false);
    title.setPadding(0, 0, 0, 0);
    title.setGravity(Gravity.CENTER_VERTICAL);
    heading.addView(title, new LinearLayout.LayoutParams(-1, dp(36)));
    TextView subtitle = text(systemVersion() + "  ·  " + version(), 13, muted);
    subtitle.setSingleLine(true);
    subtitle.setEllipsize(TextUtils.TruncateAt.END);
    heading.addView(subtitle);
    ImageView restartIcon = new ImageView(this);
    restartIcon.setImageDrawable(new ToolbarIcon(ink));
    HeaderActionButton.add(this, header, "Restart", restartIcon,
        "Restart scopes: Settings, SystemUI and OPlus AOD, root required",
        "Restart scopes: Settings, SystemUI and OPlus AOD (root required)", this::restartScopes);
    TextView helpIcon = text("?", 20, ink);
    helpIcon.setGravity(Gravity.CENTER);
    helpIcon.setIncludeFontPadding(false);
    helpIcon.setPadding(0, 0, 0, 0);
    HeaderActionButton.add(this, header, "Help", helpIcon,
        "Activation help", "Activation help", this::help);
    View spacer = new View(this);
    root.addView(spacer, new LinearLayout.LayoutParams(1, dp(12)));
    FrameLayout viewport = new FrameLayout(this);
    LinearLayout.LayoutParams viewportParams = new LinearLayout.LayoutParams(-1, 0, 1);
    int inset = ScreenLayout.horizontalInset(this);
    viewportParams.setMargins(-inset, 0, -inset, 0);
    root.addView(viewport, viewportParams);
    RoundedScrollView scroll = new RoundedScrollView(this);
    viewport.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
    contentScroll = scroll;
    scroll.setFillViewport(true);
    body = ScreenLayout.scrollContent(this);
    body.setPadding(inset, 0, inset, dp(96));
    scroll.addView(body);
    renderContent();
    DockBackdrop dockContainer = new DockBackdrop(this, bg);
    LinearLayout tabs = new LinearLayout(this);
    tabs.setPadding(dp(8), dp(4), dp(8), dp(4));
    GradientDrawable dock = shape(UiColors.dockBackground(bg), 28);
    dock.setStroke(
        dp(1),
        dark ? 0x55ffffff : 0x33000000);
    tabs.setBackground(dock);
    tabs.setElevation(dp(6));
    dockContainer.addView(tabs, new FrameLayout.LayoutParams(-1, -2));
    FrameLayout.LayoutParams dockParams =
        new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    viewport.addView(dockContainer, dockParams);
    LinearLayout scrollBody = body;
    tabs.addOnLayoutChangeListener(
        (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
          int bottomPadding = dockContainer.scrollBottomPadding(bottom - top);
          if (scrollBody.getPaddingBottom() != bottomPadding)
            scrollBody.setPadding(inset, 0, inset, bottomPadding);
        });
    for (int i = 0; i < 4; i++) {
      final int selected = i;
      LinearLayout item = vertical();
      item.setGravity(Gravity.CENTER);
      item.setPadding(dp(4), dp(4), dp(4), dp(4));
      item.setBackground(ripple(Color.TRANSPARENT, 18));
      item.setSelected(tab == i);
      item.setContentDescription(
          (i == 0 ? DisplayTexts.TAB_ACCESSIBILITY : i == 1 ? AodTexts.TAB_ACCESSIBILITY
              : i == 2 ? MonitoringTexts.TAB : ProfileTexts.SECTION_PROFILE)
              + (tab == i ? CommonTexts.SELECTED_SUFFIX : ""));
      ImageView icon = new ImageView(this);
      icon.setImageDrawable(new NavigationIcon(i, tab == i ? colors.onAccent : muted));
      icon.setPadding(dp(16), dp(4), dp(16), dp(4));
      icon.setBackground(shape(tab == i ? accent : Color.TRANSPARENT, 16));
      FrameLayout iconFrame = new FrameLayout(this);
      iconFrame.addView(icon, new FrameLayout.LayoutParams(-1, -1));
      item.addView(iconFrame, new LinearLayout.LayoutParams(dp(56), dp(32)));
      if (i == 3) {
        profileTab = item;
        profileDot = new View(this);
        profileDot.setBackground(shape(tab == i ? colors.onAccent : accent, 4));
        FrameLayout.LayoutParams dotParams =
            new FrameLayout.LayoutParams(dp(7), dp(7), Gravity.TOP | Gravity.END);
        dotParams.setMargins(0, dp(4), dp(8), 0);
        iconFrame.addView(profileDot, dotParams);
      }
      TextView label =
          text(i == 0 ? DisplayTexts.TAB : i == 1 ? AodTexts.TAB : i == 2 ? MonitoringTexts.TAB : ProfileTexts.SECTION_PROFILE, 12,
              tab == i ? ink : muted);
      label.setGravity(Gravity.CENTER);
      label.setSingleLine(true);
      label.setAutoSizeTextTypeUniformWithConfiguration(
          9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
      item.addView(label);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
      lp.setMargins(dp(3), 0, dp(3), 0);
      tabs.addView(item, lp);
      item.setOnClickListener(
          v -> {
            if (tab == selected) return;
            tab = selected;
            render();
          });
    }
    updateProfileIndicator();
  }

  private void updateProfileIndicator() {
    if (profileDot == null || profileTab == null || state == null) return;
    boolean unsaved = hasUnsavedProfileChanges();
    profileDot.setVisibility(unsaved ? View.VISIBLE : View.INVISIBLE);
    profileTab.setContentDescription(
        ProfileTexts.SECTION_PROFILE + (tab == 3 ? CommonTexts.SELECTED_SUFFIX : "") + (unsaved ? ProfileTexts.UNSAVED_SUFFIX : ""));
  }

  private void renderContent() {
    LinearLayout currentBody = body;
    LinearLayout nextBody = vertical();
    body = nextBody;
    if (reapplyButton != null) reapplyButton.removeCallbacks(reapplyReady);
    reapplyButton = null;
    clearOverlayPresentation();
    bootNotificationSwitch = null;
    profiles.clear();
    lastSettingGroup = null;
    lastSettingCard = null;
    if (tab == 0) display.buildView();
    else if (tab == 1) aod.buildView();
    else if (tab == 2) diagnostics.buildView();
    else profiles.buildView();
    currentBody.removeAllViews();
    while (nextBody.getChildCount() > 0) {
      View child = nextBody.getChildAt(0);
      nextBody.removeViewAt(0);
      currentBody.addView(child);
    }
    body = currentBody;
    updateReapplyButton();
  }

  void renderPreservingScroll() {
    cancelPendingToggleRefresh();
    ScrollView oldScroll = contentScroll;
    if (oldScroll == null || body == null) {
      render();
      return;
    }
    int scrollY = oldScroll.getScrollY();
    load();
    updateProfileIndicator();
    renderContent();
    oldScroll.post(() -> oldScroll.scrollTo(0, scrollY));
  }

  private void cancelPendingToggleRefresh() {
    Runnable pending = pendingToggleRefresh;
    pendingToggleRefresh = null;
    if (pending != null && root != null) root.removeCallbacks(pending);
  }

  private void scheduleToggleRefresh() {
    cancelPendingToggleRefresh();
    if (root == null) {
      renderPreservingScroll();
      return;
    }
    pendingToggleRefresh =
        () -> {
          pendingToggleRefresh = null;
          renderPreservingScroll();
        };
    root.postDelayed(pendingToggleRefresh, 250L);
  }

  LinearLayout group(String title) {
    LinearLayout l = ScreenLayout.card(this, card);
    l.addView(ScreenLayout.cardHeading(this, title, muted));
    body.addView(l, ScreenLayout.cardParams(this, false));
    lastSettingGroup = l;
    lastSettingCard = null;
    return l;
  }

  LinearLayout addSettingCard(LinearLayout group) {
    if (group.getChildCount() > 1) ScreenLayout.addDivider(group, colors.divider);
    LinearLayout settingCard = vertical();
    group.addView(settingCard, new LinearLayout.LayoutParams(-1, -2));
    lastSettingGroup = group;
    lastSettingCard = settingCard;
    return settingCard;
  }

  void info(LinearLayout group, String message) {
    LinearLayout settingCard =
        lastSettingGroup == group && lastSettingCard != null
            ? lastSettingCard
            : addSettingCard(group);
    TextView disclosure = ScreenLayout.info(this, message, muted, accent);
    settingCard.addView(disclosure, new LinearLayout.LayoutParams(-1, -2));
  }

  void toggle(LinearLayout group, String key, String title, String summary, String master) {
    toggle(group, key, title, summary, master, null);
  }

  void toggle(LinearLayout group, String key, String title, String summary, String master,
      String requirement) {
    FeatureToggle sw = new FeatureToggle(this, toggleCooldowns, key);
    sw.setContentDescription(title);
    sw.showChecked(on(key));
    boolean available = master == null || on(master);
    sw.setAvailable(available);
    sw.onUserChange(
        value -> {
          save(key, value);
          if ("refresh".equals(key) || "aod".equals(key)) scheduleToggleRefresh();
        });
    LinearLayout row = FeatureRow.addToggle(this, group, title, summary, requirement, sw);
    if (!available) row.setAlpha(0.45f);
  }

  void action(
      LinearLayout group, String title, String subtitle, boolean selection, Runnable click) {
    action(group, title, subtitle, selection, null, click);
  }

  void action(
      LinearLayout group,
      String title,
      String subtitle,
      boolean selection,
      String requirement,
      Runnable click) {
    FeatureRow.addAction(this, group, title, subtitle, requirement, selection, click);
  }

  LinearLayout actionWithMark(
      LinearLayout group, String title, String subtitle, String requirement, View mark,
      Runnable click) {
    return FeatureRow.addAction(this, group, title, subtitle, requirement, mark, click);
  }

  void displayRate(LinearLayout group, String key, String title, String summary) {
    displayRate(group, key, title, summary, null);
  }

  void displayRate(
      LinearLayout group, String key, String title, String summary, String requirement) {
    int current = state.getInt(key, 0);
    String currentLabel = current == 0 ? CommonTexts.AUTOMATIC : current + " Hz";
    action(
        group,
        title + ": " + currentLabel,
        summary,
        true,
        requirement,
        () -> selectDisplayRate(key, title));
  }

  void animationRate(LinearLayout group) {
    int current = state.getInt("animation_rate", 90);
    String currentLabel = current == 0 ? CommonTexts.OFF : current + " Hz";
    action(
        group,
        DisplayTexts.ANIMATION + ": " + currentLabel,
        DisplayTexts.ANIMATION_DESC,
        true,
        () -> RateChoiceDialog.showBoost(this, "animation_rate", DisplayTexts.ANIMATION, current));
  }

  void unlockRate(LinearLayout group) {
    int current = state.getInt("unlock_rate", 165);
    String currentLabel = current == 0 ? CommonTexts.OFF : current + " Hz";
    action(
        group,
        DisplayTexts.UNLOCK + ": " + currentLabel,
        DisplayTexts.UNLOCK_DESC,
        true,
        () -> RateChoiceDialog.showBoost(this, "unlock_rate", DisplayTexts.UNLOCK, current));
  }

  private void selectDisplayRate(String key, String title) {
    RateChoiceDialog.showAutomatic(this, key, title, state.getInt(key, 0), hz);
  }

  void openNotificationShadeAccessibility() {
    try {
      startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
    } catch (ActivityNotFoundException error) {
      Toast.makeText(this, DisplayTexts.ACCESSIBILITY_UNAVAILABLE, Toast.LENGTH_LONG).show();
    }
  }

  private void detectRefreshRates() {
    TreeSet<Integer> available = new TreeSet<>();
    for (int rate : RateChoiceDialog.standardRates()) available.add(rate);
    for (android.view.Display.Mode mode :
        getWindowManager().getDefaultDisplay().getSupportedModes()) {
      float refresh = mode.getRefreshRate();
      if (Math.abs(refresh - 185f) < 0.5f) available.add(185);
    }
    hz = new int[available.size()];
    int index = 0;
    for (int rate : available) {
      hz[index] = rate;
      index++;
    }
  }

  void bootNotificationToggle(LinearLayout group) {
    FeatureToggle toggle = new FeatureToggle(this, toggleCooldowns, "boot_notification");
    bootNotificationSwitch = toggle;
    toggle.setContentDescription(MonitoringTexts.BOOT_NOTIFICATION);
    toggle.showChecked(!bootNotificationPermissionPending && BootNotification.reconcileEnabled(this));
    toggle.setAvailable(!bootNotificationPermissionPending);
    toggle.onUserChange(enabled -> {
      if (enabled && !BootNotification.notificationsAllowed(this)) {
        // Do not save an enabled preference until notifications are actually permitted.
        syncBootNotificationState();
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
          bootNotificationPermissionPending = true;
          toggle.setAvailable(false);
          requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS},
              BOOT_NOTIFICATION_PERMISSION);
        } else {
          showBootNotificationPermissionInfo();
        }
        return;
      }
      if (!BootNotification.setEnabled(this, enabled))
        Toast.makeText(this, MonitoringTexts.BOOT_SETTING_FAILURE, Toast.LENGTH_SHORT).show();
      syncBootNotificationState();
    });
    FeatureRow.addToggle(this, group, MonitoringTexts.BOOT_NOTIFICATION,
        MonitoringTexts.BOOT_NOTIFICATION_DESC, CommonTexts.NOTIFICATIONS, toggle);
  }

  private void syncBootNotificationState() {
    if (bootNotificationPermissionPending) return;
    boolean enabled = BootNotification.reconcileEnabled(this);
    FeatureToggle toggle = bootNotificationSwitch;
    if (toggle == null) return;
    toggle.showChecked(enabled);
    toggle.setAvailable(true);
  }

  private void showBootNotificationPermissionInfo() {
    if (isFinishing() || isDestroyed()) return;
    new AlertDialog.Builder(this)
        .setTitle(MonitoringTexts.BOOT_NOTIFICATION)
        .setMessage(MonitoringTexts.BOOT_PERMISSION_INFO)
        .setNegativeButton(CommonTexts.CANCEL, null)
        .setPositiveButton(MonitoringTexts.BOOT_PERMISSION_SETTINGS, (dialog, which) -> {
          try {
            startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
          } catch (RuntimeException unavailable) {
            Toast.makeText(this, MonitoringTexts.BOOT_PERMISSION_SETTINGS_FAILURE, Toast.LENGTH_SHORT).show();
          }
        })
        .show();
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
    super.onRequestPermissionsResult(request, permissions, grants);
    if (request != BOOT_NOTIFICATION_PERMISSION) return;
    bootNotificationPermissionPending = false;
    if (grants.length > 0 && grants[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        && BootNotification.notificationsAllowed(this)) {
      if (!BootNotification.setEnabled(this, true))
        Toast.makeText(this, MonitoringTexts.BOOT_SETTING_FAILURE, Toast.LENGTH_SHORT).show();
    } else {
      BootNotification.setEnabled(this, false);
      showBootNotificationPermissionInfo();
    }
    syncBootNotificationState();
  }

  void refreshRateOverlayToggle(LinearLayout group) {
    FeatureToggle overlay = new FeatureToggle(this, toggleCooldowns, "refresh_rate_overlay");
    refreshRateOverlaySwitch = overlay;
    ProgressBar pending = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
    refreshRateOverlayPending = pending;
    pending.setContentDescription(MonitoringTexts.READ_OVERLAY);
    pending.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
    overlay.setContentDescription(MonitoringTexts.SHOW_RATE);
    updateOverlaySwitch(overlay);
    overlay.onUserChange(
        enabled -> {
          if (overlayState.interactive())
            setRefreshRateOverlay(overlay, enabled);
        });
    FeatureRow.addToggle(this, group, MonitoringTexts.SHOW_RATE,
        MonitoringTexts.SHOW_RATE_DESC, CommonTexts.ROOT, overlay, pending);
  }

  private void cancelOverlayReveal() {
    if (refreshRateOverlayPending != null)
      refreshRateOverlayPending.removeCallbacks(overlayReveal);
  }

  private void finishOverlayFade() {
    if (refreshRateOverlaySwitch != null && refreshRateOverlayPending != null)
      refreshRateOverlaySwitch.finishReveal(refreshRateOverlayPending);
  }

  private void clearOverlayPresentation() {
    cancelOverlayReveal();
    finishOverlayFade();
    overlayPresentation.reset();
    refreshRateOverlaySwitch = null;
    refreshRateOverlayPending = null;
  }

  @Override
  protected void onDestroy() {
    clearOverlayPresentation();
    super.onDestroy();
  }

  private void updateOverlaySwitch(FeatureToggle toggle) {
    cancelOverlayReveal();
    long remaining = overlayPresentation.remaining(overlayState.visible(), SystemClock.uptimeMillis());
    boolean visible = remaining == 0;
    boolean interactive = visible && overlayState.interactive();
    // Resolve checked state and enabled styling before making the real control visible.
    // Avoid reapplying identical state (and its drawable animations) on ordinary resumes.
    toggle.showChecked(overlayState.checked());
    toggle.setAvailable(interactive);
    if (!visible || toggle.getVisibility() != View.VISIBLE || !toggle.isAttachedToWindow())
      toggle.jumpDrawablesToCurrentState();
    if (refreshRateOverlayPending != null) {
      toggle.showResolved(visible, refreshRateOverlayPending, activityStarted);
      if (remaining > 0 && activityStarted)
        refreshRateOverlayPending.postDelayed(overlayReveal, remaining);
    }
  }

  void syncRefreshRateOverlayState() {
    FeatureToggle toggle = refreshRateOverlaySwitch;
    if (toggle == null || isFinishing() || isDestroyed()) return;
    updateOverlaySwitch(toggle);
    if (!overlayState.needsRead()) return;
    long ticket = overlayState.beginRead();
    updateOverlaySwitch(toggle);
    new Thread(
            () -> {
              Boolean actual = null;
              String failure = null;
              try {
                actual = RefreshRateOverlay.isEnabled();
              } catch (Exception e) {
                failure = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
              }
              final Boolean enabled = actual;
              final String error = failure;
              runOnUiThread(
                  () -> {
                    boolean currentResult = overlayState.finishRead(ticket, enabled);
                    FeatureToggle current = refreshRateOverlaySwitch;
                    if (isFinishing() || isDestroyed() || current == null) return;
                    if (!currentResult) {
                      if (activityStarted) syncRefreshRateOverlayState();
                      return;
                    }
                    updateOverlaySwitch(current);
                    if (error != null && activityStarted) {
                      new AlertDialog.Builder(this)
                          .setTitle(MonitoringTexts.SHOW_RATE)
                          .setMessage(MonitoringTexts.OVERLAY_READ_FAILURE + error)
                          .setPositiveButton(CommonTexts.OK, null)
                          .show();
                    }
                  });
            },
            "ReadRefreshRateOverlay")
        .start();
  }

  private void setRefreshRateOverlay(FeatureToggle toggle, boolean enabled) {
    if (!overlayState.interactive()) return;
    long ticket = overlayState.beginWrite(enabled);
    toggle.setAvailable(false);
    new Thread(
            () -> {
              String failure = null;
              try {
                RefreshRateOverlay.setEnabled(enabled);
              } catch (Exception e) {
                failure = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
              }
              final String error = failure;
              runOnUiThread(
                  () -> {
                    boolean currentResult = overlayState.finishWrite(ticket, error == null);
                    FeatureToggle current = refreshRateOverlaySwitch;
                    if (isFinishing() || isDestroyed() || current == null) return;
                    if (!currentResult) {
                      if (activityStarted) syncRefreshRateOverlayState();
                      return;
                    }
                    updateOverlaySwitch(current);
                    if (error != null && activityStarted) {
                      new AlertDialog.Builder(this)
                          .setTitle(MonitoringTexts.SHOW_RATE)
                          .setMessage(MonitoringTexts.OVERLAY_WRITE_FAILURE + error)
                          .setPositiveButton(CommonTexts.OK, null)
                          .show();
                    }
                  });
            },
            "RefreshRateOverlay")
        .start();
  }

  private static final class NavigationIcon extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int tab;

    NavigationIcon(int tab, int color) {
      this.tab = tab;
      paint.setColor(color);
      paint.setStrokeWidth(1.8f);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    public void draw(Canvas canvas) {
      Rect bounds = getBounds();
      int save = canvas.save();
      canvas.translate(bounds.left, bounds.top);
      canvas.scale(bounds.width() / 24f, bounds.height() / 24f);
      if (tab == 1) {
        Path moon = new Path();
        moon.moveTo(15, 3);
        moon.cubicTo(8, 3, 4, 8, 5, 14);
        moon.cubicTo(6, 20, 13, 22, 18, 18);
        moon.cubicTo(12, 19, 8, 13, 10, 8);
        moon.cubicTo(11, 5, 13, 4, 15, 3);
        canvas.drawPath(moon, paint);
      } else if (tab == 0) {
        canvas.drawRoundRect(3, 4, 21, 20, 3, 3, paint);
        canvas.drawLine(9, 17, 15, 17, paint);
      } else if (tab == 3) {
        canvas.drawLine(4, 6, 20, 6, paint);
        canvas.drawLine(4, 12, 20, 12, paint);
        canvas.drawLine(4, 18, 20, 18, paint);
        canvas.drawCircle(9, 6, 2, paint);
        canvas.drawCircle(15, 12, 2, paint);
        canvas.drawCircle(9, 18, 2, paint);
      } else {
        canvas.drawRoundRect(3, 3, 21, 21, 3, 3, paint);
        Path pulse = new Path();
        pulse.moveTo(5, 12);
        pulse.lineTo(8, 12);
        pulse.lineTo(10, 8);
        pulse.lineTo(13, 16);
        pulse.lineTo(15, 12);
        pulse.lineTo(19, 12);
        canvas.drawPath(pulse, paint);
      }
      canvas.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) {
      paint.setAlpha(alpha);
      invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
      paint.setColorFilter(filter);
      invalidateSelf();
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }
  }
}
