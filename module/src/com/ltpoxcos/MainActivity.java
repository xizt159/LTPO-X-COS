package com.ltpoxcos;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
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
import java.util.*;

/** Rounded cards, two distinct sections, and root only for explicitly requested actions. */
public final class MainActivity extends Activity {
  private static final ReapplyCooldown REAPPLY_COOLDOWN = new ReapplyCooldown();
  private boolean restarting;
  private boolean profileExpanded;
  View reapplyButton;
  private DiagnosticsPanel diagnostics;
  private Switch refreshRateOverlaySwitch;
  private boolean refreshRateOverlayUpdating;
  private boolean refreshRateOverlaySyncing;
  private boolean refreshRateOverlayStateLoading;
  private boolean refreshRateOverlayStateRead;
  private boolean refreshRateOverlayStateKnown;
  private boolean refreshRateOverlayEnabled;
  private boolean refreshRateOverlayRequested;
  private Runnable pendingToggleRefresh;
  private static final String SUPPORTED_APPS_FRAGMENT =
      "com.oplus.settings.feature.display.refreshhigh.ScreenRefreshHighAppNewFragment";
  private static final String REFRESH_RATE_FRAGMENT =
      "com.oplus.settings.feature.display.ScreenRefreshRateFragment";
  private static final String SUPPORTED_APPS_COMPONENT =
      "com.android.settings/com.oplus.settings.OplusSubSettings";

  @Override
  protected void onResume() {
    super.onResume();
    if (colors != null && !colors.samePalette(UiColors.from(this))) {
      recreate();
      return;
    }
    refreshRateOverlayStateRead = false;
    syncRefreshRateOverlayState();
    if (tab == 2 && diagnostics != null) diagnostics.refresh();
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
          .setPositiveButton("OK", null)
          .show();
    } catch (ActivityNotFoundException e) {
      new AlertDialog.Builder(this)
          .setTitle(title)
          .setMessage("Could not open Display settings.\n\n" + e.getMessage())
          .setPositiveButton("OK", null)
          .show();
    }
  }

  private void restartScopes() {
    if (restarting) return;
    new AlertDialog.Builder(this)
        .setTitle("Restart SystemUI and AOD")
        .setMessage(
            "Root is required to restart AOD and SystemUI. The interface may briefly disappear."
                + " Without root, settings still work; restart the scopes manually. An APK update"
                + " requires one full reboot to load system-server changes.")
        .setPositiveButton(
            "Restart",
            (dialog, w) -> {
              restarting = true;
              new Thread(
                      () -> {
                        boolean granted = false, ok = false;
                        try {
                          granted = ScopeRestart.root();
                          if (granted) ok = ScopeRestart.restart();
                        } catch (Exception ignored) {
                        }
                        final boolean root = granted, done = ok;
                        runOnUiThread(
                            () -> {
                              restarting = false;
                              if (isFinishing()) return;
                              new AlertDialog.Builder(this)
                                  .setTitle(done ? "Scopes restarted" : "Scope restart")
                                  .setMessage(
                                      done
                                          ? "Restart request sent to AOD and SystemUI."
                                          : !root
                                              ? "Root permission was not granted. Settings still"
                                                  + " work; restart AOD and SystemUI manually or"
                                                  + " reboot the phone."
                                              : "Restart failed. Restart the scopes manually.")
                                  .setPositiveButton("OK", null)
                                  .show();
                            });
                      },
                      "RestartScopes")
                  .start();
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  private int tab = 0, bg, card, dividerColor, accent;
  private UiColors colors;
  int ink, muted;
  Bundle state;
  private LinearLayout root, body, lastSettingGroup, lastSettingCard, profileCard;
  private ScrollView contentScroll;
  String[] rates = {"60 Hz", "90 Hz", "120 Hz", "144 Hz", "165 Hz"};
  int[] hz = {60, 90, 120, 144, 165};

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    diagnostics = new DiagnosticsPanel(this, b);
    if (b != null) {
      tab = b.getInt("tab");
      profileExpanded = b.getBoolean("profileExpanded");
    }
    detectRefreshRates();
    render();
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("tab", tab);
    b.putBoolean("profileExpanded", profileExpanded);
    diagnostics.saveState(b);
  }

  int dp(float n) {
    return (int) (n * getResources().getDisplayMetrics().density + 0.5f);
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
        Toast.makeText(this, "Save a Custom profile first.", Toast.LENGTH_LONG).show();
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

  private boolean hasUnsavedProfileChanges() {
    return !state.getBoolean("custom_profile_matches", false)
        && !state.getBoolean("profile_matches_preset", false);
  }

  private void selectProfile(String preset) {
    if ("custom".equals(preset) && !state.getBoolean("custom_profile_saved", false)) {
      applyPreset(preset);
      return;
    }
    if (!hasUnsavedProfileChanges()) {
      applyPreset(preset);
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("Unsaved Custom profile")
        .setMessage(
            "Your current settings are applied, but have not been saved as your Custom profile."
                + " Switching profiles will replace them. Use Save Current first to keep them.")
        .setPositiveButton("Switch", (dialog, which) -> applyPreset(preset))
        .setNegativeButton("Cancel", null)
        .show();
  }

  private void saveCurrentProfile() {
    state = getContentResolver().call(Config.URI, "save_custom_profile", null, null);
    if (state == null) throw new IllegalStateException("Could not save custom profile");
    Toast.makeText(this, "Custom profile saved.", Toast.LENGTH_SHORT).show();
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
      Toast.makeText(this, "Reapply requested; the resulting rate is not verified.", Toast.LENGTH_LONG)
          .show();
    } catch (RuntimeException error) {
      android.util.Log.e("LTPO-X-COS", "Unable to request settings reapply", error);
      Toast.makeText(this, "Could not request settings reapply.", Toast.LENGTH_LONG).show();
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
  }

  private GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  RippleDrawable ripple(int color, int radius) {
    return new RippleDrawable(
        ColorStateList.valueOf(0x33000000), shape(color, radius), shape(Color.WHITE, radius));
  }

  private RippleDrawable controlRipple(int color, int radius) {
    return new RippleDrawable(
        ColorStateList.valueOf(UiColors.alpha(accent, 0x66)),
        shape(color, radius), shape(Color.WHITE, radius));
  }

  private RippleDrawable outlinedRipple(int color, int radius, int strokeColor) {
    GradientDrawable content = shape(color, radius);
    content.setStroke(dp(1), strokeColor);
    return new RippleDrawable(
        ColorStateList.valueOf(0x33000000), content, shape(Color.WHITE, radius));
  }

  TextView text(String value, int size, int color) {
    TextView t = new TextView(this);
    t.setText(value);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setPadding(0, dp(3), 0, dp(3));
    return t;
  }

  private TextView badge(String value) {
    TextView badge = text(value, 8, colors.onAccentContainer);
    badge.setTypeface(null, Typeface.BOLD);
    badge.setGravity(Gravity.CENTER);
    badge.setIncludeFontPadding(false);
    badge.setPadding(dp(5), dp(2), dp(5), dp(2));
    badge.setBackground(shape(colors.accentContainer, 7));
    return badge;
  }

  private void titleWithBadge(LinearLayout labels, String title, String requirement) {
    if (requirement == null) {
      labels.addView(text(title, 16, ink));
      return;
    }
    LinearLayout titleRow = new LinearLayout(this);
    titleRow.setBaselineAligned(false);
    titleRow.setGravity(Gravity.CENTER_VERTICAL);
    TextView label = text(title, 16, ink);
    titleRow.addView(label, new LinearLayout.LayoutParams(-2, -2));
    TextView chip = badge(requirement);
    LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, -2);
    chipParams.setMargins(dp(7), 0, 0, 0);
    titleRow.addView(chip, chipParams);
    labels.addView(titleRow);
  }

  LinearLayout vertical() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  private void render() {
    cancelPendingToggleRefresh();
    refreshRateOverlaySwitch = null;
    profileCard = null;
    load();
    boolean dark = (getResources().getConfiguration().uiMode & 0x30) == 0x20;
    colors = UiColors.from(this);
    bg = colors.background;
    card = colors.card;
    ink = colors.text;
    muted = colors.muted;
    dividerColor = colors.divider;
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
    LinearLayout restart = headerAction("Restart");
    ImageView restartIcon = new ImageView(this);
    restartIcon.setImageDrawable(new ToolbarIcon(ink));
    restart.addView(restartIcon, 0, new LinearLayout.LayoutParams(dp(20), dp(20)));
    restart.setContentDescription("Restart SystemUI and AOD, root required");
    restart.setTooltipText("Restart SystemUI and AOD (root required)");
    restart.setOnClickListener(v -> restartScopes());
    LinearLayout.LayoutParams restartParams = new LinearLayout.LayoutParams(dp(48), -2);
    restartParams.setMargins(dp(8), 0, 0, 0);
    header.addView(restart, restartParams);
    LinearLayout helpButton = headerAction("Help");
    TextView helpIcon = text("?", 20, ink);
    helpIcon.setGravity(Gravity.CENTER);
    helpIcon.setIncludeFontPadding(false);
    helpIcon.setPadding(0, 0, 0, 0);
    helpButton.addView(helpIcon, 0, new LinearLayout.LayoutParams(dp(20), dp(20)));
    helpButton.setContentDescription("Activation help");
    helpButton.setTooltipText("Activation help");
    helpButton.setOnClickListener(v -> help());
    LinearLayout.LayoutParams helpParams = new LinearLayout.LayoutParams(dp(48), -2);
    helpParams.setMargins(dp(8), 0, 0, 0);
    header.addView(helpButton, helpParams);
    View spacer = new View(this);
    root.addView(spacer, new LinearLayout.LayoutParams(1, dp(12)));
    FrameLayout viewport = new FrameLayout(this);
    LinearLayout.LayoutParams viewportParams = new LinearLayout.LayoutParams(-1, 0, 1);
    int inset = ScreenLayout.horizontalInset(this);
    viewportParams.setMargins(-inset, 0, -inset, 0);
    root.addView(viewport, viewportParams);
    ScrollView scroll = new RoundedScrollView(this);
    viewport.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
    contentScroll = scroll;
    scroll.setFillViewport(true);
    body = ScreenLayout.scrollContent(this);
    body.setPadding(inset, 0, inset, dp(96));
    scroll.addView(body);
    renderContent();
    FrameLayout dockContainer =
        Build.VERSION.SDK_INT >= 31
            ? new GlassDockBackdrop(this, body, scroll, bg)
            : new FrameLayout(this);
    LinearLayout tabs = new LinearLayout(this);
    tabs.setPadding(dp(8), dp(4), dp(8), dp(4));
    GradientDrawable dock =
        new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            Build.VERSION.SDK_INT >= 31
                ? dark
                    ? new int[] {0x9917181b, 0x80202326}
                    : new int[] {0x99ffffff, 0x80f1f2f3}
                : dark
                    ? new int[] {0xff303135, 0xff25272a}
                    : new int[] {0xfff5f5f5, 0xffe6e7e8});
    dock.setCornerRadius(dp(28));
    dock.setStroke(
        dp(1),
        dark ? 0x55ffffff : 0x33000000);
    tabs.setBackground(dock);
    tabs.setElevation(dp(6));
    dockContainer.addView(tabs, new FrameLayout.LayoutParams(-1, -2));
    FrameLayout.LayoutParams dockParams =
        new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    if (Build.VERSION.SDK_INT >= 31) dockParams.setMargins(0, 0, 0, 0);
    else dockParams.setMargins(inset, 0, inset, dp(8));
    viewport.addView(dockContainer, dockParams);
    LinearLayout scrollBody = body;
    tabs.addOnLayoutChangeListener(
        (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
          int bottomPadding = bottom - top + dp(16);
          if (scrollBody.getPaddingBottom() != bottomPadding)
            scrollBody.setPadding(inset, 0, inset, bottomPadding);
        });
    for (int i = 0; i < 3; i++) {
      final int selected = i;
      LinearLayout item = vertical();
      item.setGravity(Gravity.CENTER);
      item.setPadding(dp(4), dp(4), dp(4), dp(4));
      item.setBackground(ripple(Color.TRANSPARENT, 18));
      item.setSelected(tab == i);
      item.setContentDescription(
          (i == 0 ? "Display and Brightness" : i == 1 ? "Always-on Display" : "Diagnostics")
              + (tab == i ? ", selected" : ""));
      ImageView icon = new ImageView(this);
      icon.setImageDrawable(new NavigationIcon(i, tab == i ? colors.onAccent : muted));
      icon.setPadding(dp(16), dp(4), dp(16), dp(4));
      icon.setBackground(shape(tab == i ? accent : Color.TRANSPARENT, 16));
      item.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(32)));
      TextView label =
          text(i == 0 ? "Display" : i == 1 ? "AOD" : "Diagnostics", 12,
              tab == i ? ink : muted);
      label.setGravity(Gravity.CENTER);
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
  }

  private LinearLayout headerAction(String label) {
    LinearLayout button = vertical();
    button.setGravity(Gravity.CENTER);
    button.setPadding(dp(3), dp(4), dp(3), dp(4));
    button.setMinimumHeight(dp(56));
    button.setBackground(controlRipple(card, 16));
    TextView caption = text(label, 10, ink);
    caption.setIncludeFontPadding(false);
    caption.setPadding(0, 0, 0, 0);
    caption.setGravity(Gravity.CENTER);
    button.addView(caption);
    return button;
  }

  private void renderContent() {
    LinearLayout currentBody = body;
    LinearLayout nextBody = vertical();
    body = nextBody;
    if (reapplyButton != null) reapplyButton.removeCallbacks(reapplyReady);
    reapplyButton = null;
    refreshRateOverlaySwitch = null;
    profileCard = null;
    lastSettingGroup = null;
    lastSettingCard = null;
    if (tab == 0) new DisplayPanel(this).buildView();
    else if (tab == 1) new AodPanel(this).buildView();
    else diagnostics.buildView(body);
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
    LinearLayout oldProfileCard = profileCard;
    int oldProfileCardHeight = oldProfileCard == null ? 0 : oldProfileCard.getHeight();
    int oldProfileCardTop = 0;
    if (oldScroll != null && oldProfileCard != null) {
      int[] scrollLocation = new int[2];
      int[] cardLocation = new int[2];
      oldScroll.getLocationInWindow(scrollLocation);
      oldProfileCard.getLocationInWindow(cardLocation);
      oldProfileCardTop = cardLocation[1] - scrollLocation[1] + scrollY;
    }
    load();
    renderContent();
    ScrollView scroll = oldScroll;
    LinearLayout newProfileCard = profileCard;
    int priorCardTop = oldProfileCardTop;
    int priorCardHeight = oldProfileCardHeight;
    boolean wasBelowProfileCard =
        oldScroll != null && oldProfileCard != null && scrollY >= priorCardTop + priorCardHeight;
    scroll.post(
        () -> {
          int adjustedScrollY = scrollY;
          if (wasBelowProfileCard && newProfileCard != null)
            adjustedScrollY += newProfileCard.getHeight() - priorCardHeight;
          scroll.scrollTo(0, adjustedScrollY);
        });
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
    if (group.getChildCount() > 1) {
      View divider = new View(this);
      divider.setBackgroundColor(dividerColor);
      LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
      dividerParams.setMargins(dp(8), dp(4), dp(8), dp(4));
      group.addView(divider, dividerParams);
    }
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
    TextView disclosure =
        ScreenLayout.info(this, message, muted, accent, ripple(Color.TRANSPARENT, 12));
    settingCard.addView(disclosure, new LinearLayout.LayoutParams(-1, -2));
  }

  void toggle(LinearLayout group, String key, String title, String summary, String master) {
    LinearLayout row = new LinearLayout(this);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(12), dp(8), dp(12), dp(8));
    row.setBackground(ripple(Color.TRANSPARENT, 12));
    addSettingCard(group).addView(row);
    LinearLayout labels = vertical();
    row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    TextView t = text(title, 16, ink);
    labels.addView(t);
    labels.addView(text(summary, 12, muted));
    Switch sw = new Switch(this);
    sw.setContentDescription(title);
    sw.setChecked(on(key));
    sw.setEnabled(master == null || on(master));
    sw.setPadding(dp(12), 0, 0, 0);
    row.addView(sw);
    if (!sw.isEnabled()) row.setAlpha(0.45f);
    sw.setOnCheckedChangeListener(
        (button, value) -> {
          save(key, value);
          if ("refresh".equals(key) || "aod".equals(key)) scheduleToggleRefresh();
          else refreshProfileCard();
        });
    row.setOnClickListener(
        v -> {
          if (sw.isEnabled()) sw.setChecked(!sw.isChecked());
        });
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
    LinearLayout row = new LinearLayout(this);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(12), dp(8), dp(12), dp(8));
    row.setBackground(ripple(Color.TRANSPARENT, 12));
    addSettingCard(group).addView(row);
    LinearLayout labels = vertical();
    row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    titleWithBadge(labels, title, requirement);
    labels.addView(text(subtitle, 12, muted));
    View mark;
    if (selection) {
      ImageView icon = new ImageView(this);
      icon.setImageDrawable(new ExpandMoreIcon(ink));
      icon.setContentDescription("Select");
      mark = icon;
    } else {
      TextView icon = text("↗", 20, ink);
      icon.setIncludeFontPadding(false);
      icon.setGravity(Gravity.CENTER);
      icon.setPadding(0, 0, 0, 0);
      icon.setContentDescription("Open");
      mark = icon;
    }
    row.addView(mark, new LinearLayout.LayoutParams(dp(40), dp(40)));
    row.setOnClickListener(v -> click.run());
  }

  void displayRate(LinearLayout group, String key, String title, String summary) {
    displayRate(group, key, title, summary, null);
  }

  void displayRate(
      LinearLayout group, String key, String title, String summary, String requirement) {
    int current = state.getInt(key, 0);
    String currentLabel = current == 0 ? "Automatic" : current + " Hz";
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
    String currentLabel = current == 0 ? "Off" : current + " Hz";
    action(
        group,
        "Animation rate: " + currentLabel,
        "Off leaves supported launcher and transition animations to native policy. Otherwise sets"
            + " their ceiling; surface, app, Battery Saver, and thermal limits still apply.",
        true,
        () -> {
          int[] rates = {60, 90, 120, 144, 165};
          String[] choices = {"Off", "60 Hz", "90 Hz", "120 Hz", "144 Hz", "165 Hz"};
          int selected = 0;
          if (current != 0) {
            selected = 1;
            for (int i = 0; i < rates.length; i++) {
              if (rates[i] == current) selected = i + 1;
            }
          }
          new AlertDialog.Builder(this)
              .setTitle("Animation rate")
              .setSingleChoiceItems(
                  choices,
                  selected,
                  (dialog, index) -> {
                    Bundle update = new Bundle();
                    update.putInt("animation_rate", index == 0 ? 0 : rates[index - 1]);
                    update.putString("preset", "custom");
                    write(update);
                    dialog.dismiss();
                    renderPreservingScroll();
                  })
              .setNegativeButton("Cancel", null)
              .show();
        });
  }

  private void selectDisplayRate(String key, String title) {
    int current = state.getInt(key, 0);
    String[] choices = new String[hz.length + 1];
    choices[0] = "Automatic";
    for (int i = 0; i < hz.length; i++) choices[i + 1] = hz[i] + " Hz";
    int selected = 0;
    for (int i = 0; i < hz.length; i++) if (hz[i] == current) selected = i + 1;
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setSingleChoiceItems(
            choices,
            selected,
            (dialog, index) -> {
              Bundle update = new Bundle();
              update.putInt(key, index == 0 ? 0 : hz[index - 1]);
              update.putString("preset", "custom");
              write(update);
              dialog.dismiss();
              renderPreservingScroll();
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void openNotificationShadeAccessibility() {
    try {
      startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
    } catch (ActivityNotFoundException error) {
      Toast.makeText(this, "Accessibility settings are unavailable.", Toast.LENGTH_LONG).show();
    }
  }

  void profileSegment(LinearLayout group) {
    profileCard = addSettingCard(group);
    populateProfileCard(profileCard);
  }

  private void refreshProfileCard() {
    if (profileCard == null) return;
    profileCard.removeAllViews();
    populateProfileCard(profileCard);
  }

  private void populateProfileCard(LinearLayout profileCard) {
    final String active = state.getString("preset", "custom");
    final boolean customMatches = state.getBoolean("custom_profile_matches", false);
    final boolean unsaved = hasUnsavedProfileChanges();
    LinearLayout header = new LinearLayout(this);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(dp(8), dp(8), dp(8), dp(8));
    header.setBackground(ripple(Color.TRANSPARENT, 12));
    LinearLayout labels = vertical();
    LinearLayout profileTitle = new LinearLayout(this);
    profileTitle.setGravity(Gravity.CENTER_VERTICAL);
    profileTitle.addView(text("Profile", 16, ink));
    if (unsaved) {
      TextView indicator = badge("UNSAVED");
      indicator.setTextSize(10);
      LinearLayout.LayoutParams indicatorParams = new LinearLayout.LayoutParams(-2, -2);
      indicatorParams.setMargins(dp(8), 0, 0, 0);
      profileTitle.addView(indicator, indicatorParams);
    }
    labels.addView(profileTitle);
    String profileLabel =
        "battery".equals(active)
            ? "Battery"
            : "performance".equals(active) ? "Performance" : "Custom";
    if (unsaved) profileLabel += " · unsaved changes";
    labels.addView(text(profileLabel, 12, muted));
    header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    ImageView expand = new ImageView(this);
    expand.setImageDrawable(new ExpandMoreIcon(ink));
    expand.setRotation(profileExpanded ? 180 : 0);
    header.addView(expand, new LinearLayout.LayoutParams(dp(40), dp(40)));
    header.setContentDescription(
        "Profile, " + profileLabel + (profileExpanded ? ", collapse" : ", expand"));
    header.setOnClickListener(
        v -> {
          profileExpanded = !profileExpanded;
          refreshProfileCard();
        });
    profileCard.addView(header);
    if (!profileExpanded) return;
    LinearLayout seg = new LinearLayout(this);
    seg.setOrientation(LinearLayout.HORIZONTAL);
    seg.setPadding(dp(5), dp(8), dp(5), dp(8));
    String[][] options = {
      {"battery", "Battery"}, {"performance", "Performance"}, {"custom", "Custom"}
    };
    for (String[] option : options) {
      boolean dirtyCustom =
          "custom".equals(option[0]) && "custom".equals(active) && unsaved;
      boolean selected =
          active.equals(option[0]) && (!"custom".equals(option[0]) || customMatches);
      TextView button =
          text(option[1], 14, selected ? colors.onAccent : dirtyCustom ? accent : muted);
      button.setGravity(Gravity.CENTER);
      button.setBackground(
          dirtyCustom
              ? outlinedRipple(UiColors.alpha(accent, 0x33), 18, accent)
              : ripple(selected ? accent : card, 18));
      button.setContentDescription(
          option[1] + " profile" + (dirtyCustom ? ", unsaved changes" : ""));
      button.setOnClickListener(v -> selectProfile(option[0]));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1);
      lp.setMargins(dp(3), 0, dp(3), 0);
      seg.addView(button, lp);
    }
    profileCard.addView(seg);
    boolean canSave = unsaved;
    LinearLayout saveRow = new LinearLayout(this);
    saveRow.setGravity(Gravity.CENTER_VERTICAL);
    saveRow.setPadding(dp(8), dp(8), dp(8), dp(8));
    TextView save = text("Save Current", 14, ink);
    save.setGravity(Gravity.CENTER);
    save.setBackground(ripple(card, 14));
    save.setEnabled(canSave);
    save.setAlpha(canSave ? 1f : 0.45f);
    save.setContentDescription(
        canSave ? "Save current settings as the Custom profile" : "Current profile is up to date");
    if (canSave) save.setOnClickListener(v -> saveCurrentProfile());
    saveRow.addView(save, new LinearLayout.LayoutParams(dp(112), dp(38)));
    TextView saveHint =
        text(
            canSave
                ? state.getBoolean("custom_profile_saved", false)
                    ? "Overwrites saved Custom"
                    : "Creates saved Custom"
                : "No unsaved changes",
            11,
            muted);
    saveHint.setSingleLine(true);
    saveHint.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(0, -2, 1);
    hintParams.setMargins(dp(10), 0, 0, 0);
    saveRow.addView(saveHint, hintParams);
    profileCard.addView(saveRow);
  }

  private void detectRefreshRates() {
    TreeSet<Integer> available = new TreeSet<>(Arrays.asList(60, 90, 120, 144, 165));
    for (android.view.Display.Mode mode :
        getWindowManager().getDefaultDisplay().getSupportedModes()) {
      float refresh = mode.getRefreshRate();
      if (Math.abs(refresh - 185f) < 0.5f) available.add(185);
    }
    hz = new int[available.size()];
    rates = new String[available.size()];
    int index = 0;
    for (int rate : available) {
      hz[index] = rate;
      rates[index] = rate + " Hz";
      index++;
    }
  }

  void refreshRateOverlayToggle(LinearLayout group) {
    Switch overlay = new Switch(this);
    refreshRateOverlaySwitch = overlay;
    overlay.setContentDescription("Show refresh rate");
    overlay.setChecked(
        refreshRateOverlayUpdating ? refreshRateOverlayRequested : refreshRateOverlayEnabled);
    overlay.setEnabled(
        refreshRateOverlayStateRead && !refreshRateOverlayUpdating && !refreshRateOverlayStateLoading);
    overlay.setOnCheckedChangeListener(
        (button, enabled) -> {
          if (!refreshRateOverlaySyncing) setRefreshRateOverlay(overlay, enabled);
        });
    LinearLayout row = new LinearLayout(this);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(12), dp(8), dp(12), dp(8));
    row.setBackground(ripple(Color.TRANSPARENT, 12));
    addSettingCard(group).addView(row);
    LinearLayout labels = vertical();
    row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    titleWithBadge(labels, "Show refresh rate", "ROOT");
    labels.addView(
        text(
            "Green indicator in the top-left corner.",
            12,
            muted));
    row.addView(overlay);
    row.setOnClickListener(
        v -> {
          if (overlay.isEnabled()) overlay.setChecked(!overlay.isChecked());
        });
  }

  void syncRefreshRateOverlayState() {
    Switch toggle = refreshRateOverlaySwitch;
    if (toggle == null || refreshRateOverlayUpdating || refreshRateOverlayStateLoading) return;
    if (refreshRateOverlayStateRead) {
      refreshRateOverlaySyncing = true;
      if (refreshRateOverlayStateKnown) toggle.setChecked(refreshRateOverlayEnabled);
      refreshRateOverlaySyncing = false;
      toggle.setEnabled(true);
      return;
    }
    refreshRateOverlayStateLoading = true;
    toggle.setEnabled(false);
    new Thread(
            () -> {
              boolean enabled = false;
              String failure = null;
              try {
                enabled = RefreshRateOverlay.isEnabled();
              } catch (Exception e) {
                failure = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
              }
              final boolean actual = enabled;
              final String error = failure;
              runOnUiThread(
                  () -> {
                    refreshRateOverlayStateLoading = false;
                    refreshRateOverlayStateRead = true;
                    if (error == null) {
                      refreshRateOverlayStateKnown = true;
                      refreshRateOverlayEnabled = actual;
                    }
                    Switch current = refreshRateOverlaySwitch;
                    if (isFinishing() || current == null) return;
                    refreshRateOverlaySyncing = true;
                    if (refreshRateOverlayStateKnown)
                      current.setChecked(refreshRateOverlayEnabled);
                    refreshRateOverlaySyncing = false;
                    current.setEnabled(true);
                    if (error != null) {
                      new AlertDialog.Builder(this)
                          .setTitle("Show refresh rate")
                          .setMessage(
                              "Could not read the refresh-rate overlay state. Grant root access,"
                                  + " then try again.\n\n"
                                  + error)
                          .setPositiveButton("OK", null)
                          .show();
                    }
                  });
            },
            "ReadRefreshRateOverlay")
        .start();
  }

  private void setRefreshRateOverlay(Switch toggle, boolean enabled) {
    if (refreshRateOverlayUpdating) return;
    refreshRateOverlayUpdating = true;
    refreshRateOverlayRequested = enabled;
    toggle.setEnabled(false);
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
                    refreshRateOverlayUpdating = false;
                    refreshRateOverlayStateRead = true;
                    if (error == null) {
                      refreshRateOverlayStateKnown = true;
                      refreshRateOverlayEnabled = enabled;
                    }
                    Switch current = refreshRateOverlaySwitch;
                    if (isFinishing() || current == null) return;
                    refreshRateOverlaySyncing = true;
                    current.setChecked(refreshRateOverlayEnabled);
                    refreshRateOverlaySyncing = false;
                    current.setEnabled(true);
                    if (error != null) {
                      new AlertDialog.Builder(this)
                          .setTitle("Show refresh rate")
                          .setMessage(
                              "Could not change the setting. Make sure root access is granted, then"
                                  + " try again.\n\n"
                                  + error)
                          .setPositiveButton("OK", null)
                          .show();
                    }
                  });
            },
            "RefreshRateOverlay")
        .start();
  }

  private void apps() {
    new Thread(
            () -> {
              List<ResolveInfo> raw =
                  getPackageManager()
                      .queryIntentActivities(
                          new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
              TreeMap<String, String> packages = new TreeMap<>();
              for (ResolveInfo r : raw) {
                String pkg = r.activityInfo.packageName;
                if (!pkg.equals(getPackageName()))
                  packages.put(pkg, String.valueOf(r.loadLabel(getPackageManager())));
              }
              List<String> ids = new ArrayList<>(packages.keySet());
              ids.sort(Comparator.comparing(packages::get, String.CASE_INSENSITIVE_ORDER));
              String[] labels = new String[ids.size()];
              boolean[] checked = new boolean[ids.size()];
              Set<String> saved =
                  new HashSet<>(Arrays.asList(state.getString("apps", "").split(";")));
              for (int i = 0; i < ids.size(); i++) {
                labels[i] = packages.get(ids.get(i)) + "\n" + ids.get(i);
                checked[i] = saved.contains(ids.get(i));
              }
              runOnUiThread(
                  () -> {
                    if (isFinishing()) return;
                    AlertDialog d =
                        new AlertDialog.Builder(this)
                            .setTitle("Supported apps")
                            .setMultiChoiceItems(labels, checked, (dialog, n, c) -> checked[n] = c)
                            .setPositiveButton("Save", (dialog, w) -> saveApps(ids, checked))
                            .setNegativeButton("Cancel", null)
                            .setNeutralButton("All / None", null)
                            .create();
                    d.setOnShowListener(
                        v ->
                            d.getButton(-3)
                                .setOnClickListener(
                                    button -> {
                                      boolean all = true;
                                      for (boolean c : checked) all &= c;
                                      for (int i = 0; i < checked.length; i++) {
                                        checked[i] = !all;
                                        d.getListView().setItemChecked(i, !all);
                                      }
                                    }));
                    d.show();
                  });
            },
            "DisplayAppList")
        .start();
  }

  private void saveApps(List<String> ids, boolean[] checked) {
    List<String> chosen = new ArrayList<>();
    for (int i = 0; i < ids.size(); i++) if (checked[i]) chosen.add(ids.get(i));
    Bundle b = new Bundle();
    b.putString("apps", String.join(";", chosen));
    write(b);
  }

  private static final class ExpandMoreIcon extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    ExpandMoreIcon(int color) {
      paint.setColor(color);
      paint.setStrokeWidth(2.5f);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    public void draw(Canvas canvas) {
      Rect bounds = getBounds();
      int save = canvas.save();
      canvas.translate((bounds.left + bounds.right) / 2f, (bounds.top + bounds.bottom) / 2f);
      float scale = Math.min(bounds.width(), bounds.height()) / 48f;
      canvas.scale(scale, scale);
      Path path = new Path();
      path.moveTo(-8, -3);
      path.lineTo(0, 5);
      path.lineTo(8, -3);
      canvas.drawPath(path, paint);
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
