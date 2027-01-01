package com.ltpoxcos;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

final class DiagnosticsPanel {
  private static final String[] REPORT_SOURCES = {"system_server", "systemui", "aod"};
  private static final String[] REPORT_TITLES = {MonitoringTexts.SYSTEM_SERVER, MonitoringTexts.SYSTEM_UI, MonitoringTexts.OPLUS_AOD};
  private final MainActivity ui;
  private int muted, accent;
  private TextView rateSummary;
  private TextView rateHeading;
  private LinearLayout rateDetails;
  private boolean rateExpanded;
  private boolean rateUnavailable;
  private TextView testStatus, captureButton, captureExportButton;
  private String[] configurationKeys;
  private String[] configurationValues;
  private final String[] fullReports = new String[REPORT_SOURCES.length];
  private final String[] reportedAt = new String[REPORT_SOURCES.length];
  private final TextView[] reports = new TextView[REPORT_SOURCES.length];
  private final TextView[] reportHeadings = new TextView[REPORT_SOURCES.length];
  private final boolean[] reportCollapsible = new boolean[REPORT_SOURCES.length];
  private boolean[] reportsExpanded = new boolean[REPORT_SOURCES.length];

  DiagnosticsPanel(MainActivity ui, Bundle state) {
    this.ui = ui;
    if (state != null) {
      rateExpanded = state.getBoolean("rateExpanded", false);
      boolean[] saved = state.getBooleanArray("reportsExpanded");
      if (saved != null && saved.length == reportsExpanded.length) reportsExpanded = saved;
    }
  }

  void saveState(Bundle state) {
    state.putBoolean("rateExpanded", rateExpanded);
    state.putBooleanArray("reportsExpanded", reportsExpanded.clone());
  }

  private TextView text(String value, int size, int color) {
    TextView view = new TextView(ui);
    view.setText(value);
    view.setTextSize(size);
    view.setTextColor(color);
    return view;
  }

  void buildView() {
    UiColors colors = ui.colors;
    muted = colors.muted;
    accent = colors.accent;
    LinearLayout overlayCard = ui.group(MonitoringTexts.SECTION_REFRESH);
    ui.refreshRateOverlayToggle(overlayCard);
    ui.syncRefreshRateOverlayState();
    ui.bootNotificationToggle(ui.group(MonitoringTexts.SECTION_STARTUP));

    LinearLayout sections = ui.addSettingCard(ui.group(MonitoringTexts.SECTION_DIAGNOSTICS));
    rateHeading = ScreenLayout.cardHeading(ui, "", accent);
    rateHeading.setBackground(
        ScreenLayout.ripple(ui, Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP));
    rateHeading.setOnClickListener(
        v -> {
          rateExpanded = !rateExpanded;
          updateRateSection();
        });
    sections.addView(rateHeading);
    rateDetails = new LinearLayout(ui);
    rateDetails.setOrientation(LinearLayout.VERTICAL);
    TextView note =
        ScreenLayout.info(
            ui,
            MonitoringTexts.RATE_INFO,
            muted,
            accent);
    rateDetails.addView(note, new LinearLayout.LayoutParams(-1, -2));
    ScreenLayout.addDivider(rateDetails, colors.divider);
    rateSummary = text("", 13, muted);
    rateSummary.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
    rateDetails.addView(rateSummary);
    sections.addView(rateDetails);
    updateRateSection();

    for (int i = 0; i < REPORT_SOURCES.length; i++) {
      ScreenLayout.addDivider(sections, colors.divider);
      addReportSection(sections, i);
    }
    ScreenLayout.addDivider(sections, colors.divider);
    LinearLayout actions = new LinearLayout(ui);
    TextView refresh = CardActionButton.add(ui, actions, MonitoringTexts.REFRESH, true, false, v -> {
      TextView button = (TextView) v;
      CardActionButton.setState(ui, button, false, false);
      button.postDelayed(() -> CardActionButton.setState(ui, button, true, false), 1000L);
      boolean reloaded = refresh();
      Toast.makeText(ui,
          reloaded ? MonitoringTexts.REFRESH_SUCCESS : MonitoringTexts.REFRESH_FAILURE,
          Toast.LENGTH_SHORT).show();
    });
    refresh.setContentDescription(MonitoringTexts.REFRESH_ACCESSIBILITY);
    CardActionButton.add(ui, actions, MonitoringTexts.EXPORT, true, true,
        v -> exportSnapshots()).setContentDescription(MonitoringTexts.EXPORT_ACCESSIBILITY);
    sections.addView(actions);
    addTestCaptureCard(colors);
    refresh();
  }

  private void addTestCaptureCard(UiColors colors) {
    LinearLayout card = ui.addSettingCard(ui.group(MonitoringTexts.TEST_SECTION));
    card.addView(ScreenLayout.info(ui, MonitoringTexts.TEST_INFO, muted, accent),
        new LinearLayout.LayoutParams(-1, -2));
    testStatus = text("", 13, muted);
    testStatus.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
    card.addView(testStatus);
    ScreenLayout.addDivider(card, colors.divider);
    LinearLayout actions = new LinearLayout(ui);
    captureButton = CardActionButton.add(ui, actions, MonitoringTexts.TEST_CAPTURE, true, true,
        v -> startTestCapture());
    captureExportButton = CardActionButton.add(ui, actions, MonitoringTexts.TEST_EXPORT, false, false,
        v -> {
          TestCapture.State capture = TestCapture.INSTANCE.state();
          if (capture.available()) ui.exportDiagnostics(capture.report);
        });
    card.addView(actions);
    TestCapture.INSTANCE.observe(testCaptureObserver());
    updateTestCapture();
  }

  private void startTestCapture() {
    if (TestCapture.INSTANCE.state().busy()) return;
    refresh();
    String configuration = MonitoringSummary.exportSnapshots(REPORT_SOURCES, fullReports, reportedAt,
        ui.diagnosticBuildInfo(), configurationKeys, configurationValues);
    TestCapture.INSTANCE.start(configuration, testCaptureObserver());
    updateTestCapture();
  }

  private Runnable testCaptureObserver() {
    // Keep no Activity or View alive if the tester switches apps or the Activity is recreated.
    java.lang.ref.WeakReference<DiagnosticsPanel> reference = new java.lang.ref.WeakReference<>(this);
    return () -> {
      DiagnosticsPanel panel = reference.get();
      if (panel != null) panel.ui.runOnUiThread(() -> {
        if (!panel.ui.isFinishing() && !panel.ui.isDestroyed()) panel.updateTestCapture();
      });
    };
  }

  private void updateTestCapture() {
    if (testStatus == null) return;
    TestCapture.State capture = TestCapture.INSTANCE.state();
    String status;
    switch (capture.stage) {
      case ROOT: status = MonitoringTexts.TEST_ROOT; break;
      case WAITING: status = MonitoringTexts.TEST_WAITING; break;
      case COLLECTING: status = MonitoringTexts.TEST_COLLECTING; break;
      case READY: status = MonitoringTexts.TEST_READY; break;
      case PARTIAL: status = MonitoringTexts.TEST_PARTIAL; break;
      case FAILED: status = MonitoringTexts.TEST_FAILED; break;
      default: status = MonitoringTexts.TEST_EMPTY;
    }
    testStatus.setText(status + (capture.evidence == null ? ""
        : "\n\n" + MonitoringTexts.NATIVE_SNAPSHOT_TITLE + "\n" + capture.evidence));
    CardActionButton.setState(ui, captureButton, !capture.busy(), !capture.available());
    CardActionButton.setState(ui, captureExportButton, capture.available(), true);
  }

  private void exportSnapshots() {
    // Reload stored snapshots only; this does not request new component reports.
    // Keep an error export possible if the provider is unavailable.
    if (!refresh())
      Toast.makeText(ui, MonitoringTexts.REFRESH_FAILURE, Toast.LENGTH_SHORT).show();
    ui.exportDiagnostics(MonitoringSummary.exportSnapshots(REPORT_SOURCES, fullReports, reportedAt,
        ui.diagnosticBuildInfo(), configurationKeys, configurationValues));
  }

  private void addReportSection(LinearLayout sections, int index) {
    TextView heading = ScreenLayout.cardHeading(ui, "", accent);
    TextView report = text(MonitoringTexts.NO_REPORT, 13, muted);
    report.setTextIsSelectable(true);
    report.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
    reports[index] = report;
    reportHeadings[index] = heading;
    heading.setOnClickListener(
        v -> {
          if (!reportCollapsible[index]) return;
          reportsExpanded[index] = !reportsExpanded[index];
          updateReportSection(index);
        });
    updateReportSection(index);
    sections.addView(heading, new LinearLayout.LayoutParams(-1, -2));
    sections.addView(report, new LinearLayout.LayoutParams(-1, -2));
  }

  private void updateReportSection(int index) {
    boolean collapsible = reportCollapsible[index];
    boolean expanded = reportsExpanded[index];
    TextView heading = reportHeadings[index];
    heading.setBackground(
        collapsible
            ? ScreenLayout.ripple(ui, Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP)
            : null);
    heading.setClickable(collapsible);
    heading.setFocusable(collapsible);
    if (collapsible) {
      updateHeading(heading, REPORT_TITLES[index], expanded);
    } else {
      String title = REPORT_TITLES[index] + MonitoringTexts.NO_REPORT_SUFFIX;
      heading.setText(title);
      heading.setContentDescription(title);
    }
    reports[index].setVisibility(collapsible && expanded ? View.VISIBLE : View.GONE);
  }

  private void updateRateSection() {
    updateHeading(rateHeading, rateUnavailable ? MonitoringTexts.RATE_UNAVAILABLE_TITLE : MonitoringTexts.RATE_STATUS,
        rateExpanded);
    rateDetails.setVisibility(rateExpanded ? View.VISIBLE : View.GONE);
  }

  private void updateHeading(TextView heading, String title, boolean expanded) {
    CollapsibleHeading.update(ui, heading, title, expanded, muted);
  }

  private void setReportContent(int index, String content, String fullContent, String timestamp, boolean collapsible) {
    fullReports[index] = fullContent;
    reportedAt[index] = timestamp;
    reports[index].setText(content);
    reportCollapsible[index] = collapsible;
    updateReportSection(index);
  }

  boolean refresh() {
    updateTestCapture();
    try {
      Bundle snapshots =
          ui.getContentResolver().call(Config.URI, "diagnostics_read", null, null);
      if (snapshots == null) throw new IllegalStateException("Diagnostics are unavailable");
      configurationKeys = snapshots.getStringArray("configuration_keys");
      configurationValues = snapshots.getStringArray("configuration_values");
      String systemServerStatus = snapshots.getString("system_server_status", "");
      rateUnavailable = !MonitoringSummary.hasRateStatus(systemServerStatus);
      rateSummary.setText(
          MonitoringSummary.rateStatus(systemServerStatus)
              + (rateUnavailable ? "" : MonitoringTexts.LAST_REPORTED_LINE
                  + DiagnosticExportFormat.timestamp(snapshots.getString("system_server_at", ""))));
      for (int i = 0; i < REPORT_SOURCES.length; i++) {
        String source = REPORT_SOURCES[i];
        String status = snapshots.getString(source + "_status", "");
        String at = snapshots.getString(source + "_at", "");
        String content = status.isEmpty() ? MonitoringTexts.NO_REPORT
            : MonitoringTexts.LAST_REPORTED + DiagnosticExportFormat.timestamp(at) + "\n\n"
                + (i == 0 ? MonitoringSummary.systemServer(status) : MonitoringSummary.aodHooks(status));
        setReportContent(i, content, status, at, !status.isEmpty());
      }
      updateRateSection();
      return true;
    } catch (RuntimeException error) {
      configurationKeys = null;
      configurationValues = null;
      rateUnavailable = true;
      updateRateSection();
      rateSummary.setText(MonitoringTexts.RATE_UNAVAILABLE);
      String message = MonitoringTexts.LOAD_FAILURE + error.getClass().getSimpleName();
      for (int i = 0; i < reports.length; i++)
        setReportContent(i, message, message, "", true);
      return false;
    }
  }

}
