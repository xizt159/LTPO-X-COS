package com.ltpoxcos;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;

final class DiagnosticsPanel {
  private static final String[] REPORT_SOURCES = {"system_server", "systemui", "aod"};
  private static final String[] REPORT_TITLES = {"System Server", "SystemUI", "OPlus AOD"};
  private final MainActivity ui;
  private int muted, accent;
  private TextView rateSummary;
  private TextView rateHeading;
  private LinearLayout rateDetails;
  private boolean rateExpanded;
  private boolean rateUnavailable;
  private final String[] fullReports = new String[REPORT_SOURCES.length];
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
    LinearLayout overlayCard = ui.group("Refresh Rate");
    ui.refreshRateOverlayToggle(overlayCard);
    ui.syncRefreshRateOverlayState();

    LinearLayout sections = ui.addSettingCard(ui.group("Diagnostics"));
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
            "Reported limits, not measured panel Hz. Opening LTPO-X may change the scene.",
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
    TextView refresh = CardActionButton.add(ui, actions, "Refresh", true, false, v -> {
      TextView button = (TextView) v;
      CardActionButton.setState(ui, button, false, false);
      button.postDelayed(() -> CardActionButton.setState(ui, button, true, false), 1000L);
      boolean reloaded = refresh();
      Toast.makeText(ui,
          reloaded ? "Diagnostic snapshots reloaded." : "Could not reload diagnostics.",
          Toast.LENGTH_SHORT).show();
    });
    refresh.setContentDescription("Reload diagnostic snapshots");
    CardActionButton.add(ui, actions, "Export", true, true,
        v -> exportSnapshots()).setContentDescription("Export full diagnostic snapshots");
    sections.addView(actions);
    refresh();
  }

  private void exportSnapshots() {
    ui.exportDiagnostics(MonitoringSummary.exportSnapshots(REPORT_SOURCES, fullReports));
  }

  private void addReportSection(LinearLayout sections, int index) {
    TextView heading = ScreenLayout.cardHeading(ui, "", accent);
    TextView report = text("No status reported yet.", 13, muted);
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
      String title = REPORT_TITLES[index] + " (No report)";
      heading.setText(title);
      heading.setContentDescription(title);
    }
    reports[index].setVisibility(collapsible && expanded ? View.VISIBLE : View.GONE);
  }

  private void updateRateSection() {
    updateHeading(rateHeading, rateUnavailable ? "Rate Status (Unavailable)" : "Rate Status",
        rateExpanded);
    rateDetails.setVisibility(rateExpanded ? View.VISIBLE : View.GONE);
  }

  private void updateHeading(TextView heading, String title, boolean expanded) {
    CollapsibleHeading.update(ui, heading, title, expanded, muted);
  }

  private void setReportContent(int index, String content, String fullContent, boolean collapsible) {
    fullReports[index] = fullContent;
    reports[index].setText(content);
    reportCollapsible[index] = collapsible;
    updateReportSection(index);
  }

  boolean refresh() {
    try {
      Bundle snapshots =
          ui.getContentResolver().call(Config.URI, "diagnostics_read", null, null);
      if (snapshots == null) throw new IllegalStateException("Diagnostics are unavailable");
      String systemServerStatus = snapshots.getString("system_server_status", "");
      rateUnavailable = !MonitoringSummary.hasRateStatus(systemServerStatus);
      rateSummary.setText(
          MonitoringSummary.rateStatus(systemServerStatus)
              + (rateUnavailable ? "" : "\nLast reported: "
                  + formatTime(snapshots.getString("system_server_at", ""))));
      for (int i = 0; i < REPORT_SOURCES.length; i++) {
        String source = REPORT_SOURCES[i];
        String status = snapshots.getString(source + "_status", "");
        String full = reportText(snapshots, source, status);
        String content = status.isEmpty() ? full
            : "Last reported: " + formatTime(snapshots.getString(source + "_at", "")) + '\n'
                + (i == 0 ? MonitoringSummary.systemServer(status) : MonitoringSummary.aodHooks(status));
        setReportContent(i, content, full, !status.isEmpty());
      }
      updateRateSection();
      return true;
    } catch (RuntimeException error) {
      rateUnavailable = true;
      updateRateSection();
      rateSummary.setText("Rate status unavailable.");
      String message = "Unable to load diagnostics: " + error.getClass().getSimpleName();
      for (int i = 0; i < reports.length; i++)
        setReportContent(i, message, message, true);
      return false;
    }
  }

  private String reportText(Bundle snapshots, String source, String status) {
    if (status.isEmpty()) return "No status reported yet.";
    String reportedAt = snapshots.getString(source + "_at", "");
    return "Last reported: " + formatTime(reportedAt) + '\n' + status;
  }

  private String formatTime(String value) {
    try {
      return DateFormat.getDateTimeInstance().format(new Date(Long.parseLong(value)));
    } catch (NumberFormatException error) {
      return "unknown";
    }
  }
}
