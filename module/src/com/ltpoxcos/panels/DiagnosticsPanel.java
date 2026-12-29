package com.ltpoxcos;

import android.graphics.Color;
import android.graphics.Typeface;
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
  private int ink, muted, accent;
  private TextView rateSummary;
  private TextView rateHeading;
  private LinearLayout rateDetails;
  private boolean rateExpanded = true;
  private boolean rateUnavailable;
  private final TextView[] reports = new TextView[REPORT_SOURCES.length];
  private final TextView[] reportHeadings = new TextView[REPORT_SOURCES.length];
  private final boolean[] reportCollapsible = new boolean[REPORT_SOURCES.length];
  private boolean[] reportsExpanded = new boolean[REPORT_SOURCES.length];

  DiagnosticsPanel(MainActivity ui, Bundle state) {
    this.ui = ui;
    if (state != null) {
      rateExpanded = state.getBoolean("rateExpanded", true);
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
    ink = colors.text;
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
            "Latest reported scene; opening LTPO-X may change the foreground scene."
                + " Reports are limited to one every 10 seconds per component."
                + " Resolved maximum rates are not panel measurements and can include other votes.",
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
    CardActionButton.add(ui, actions, "Export", true, false,
        v -> exportSnapshots()).setContentDescription("Export diagnostic snapshots");
    TextView refresh = CardActionButton.add(ui, actions, "Refresh", true, true, v -> {
      TextView button = (TextView) v;
      CardActionButton.setState(ui, button, false, true);
      button.postDelayed(() -> CardActionButton.setState(ui, button, true, true), 1000L);
      boolean reloaded = refresh();
      Toast.makeText(ui,
          reloaded ? "Diagnostic snapshots reloaded." : "Could not reload diagnostics.",
          Toast.LENGTH_SHORT).show();
    });
    refresh.setContentDescription("Reload diagnostic snapshots");
    sections.addView(actions);
    refresh();
  }

  private void exportSnapshots() {
    StringBuilder snapshot = new StringBuilder();
    for (int i = 0; i < REPORT_SOURCES.length; i++)
      snapshot.append("\n[").append(REPORT_SOURCES[i]).append("]\n")
          .append(i == 0 ? DiagnosticExportFormat.format(reports[i].getText().toString())
              : reports[i].getText().toString()).append('\n');
    ui.exportDiagnostics(snapshot.toString());
  }

  private void addReportSection(LinearLayout sections, int index) {
    TextView heading = ScreenLayout.cardHeading(ui, "", accent);
    TextView report = text("No status reported yet.", 13, ink);
    report.setTypeface(Typeface.MONOSPACE);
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
      heading.setText(REPORT_TITLES[index]);
      heading.setContentDescription(REPORT_TITLES[index]);
    }
    reports[index].setVisibility(!collapsible || expanded ? View.VISIBLE : View.GONE);
  }

  private void updateRateSection() {
    updateHeading(rateHeading, rateUnavailable ? "Rate Status (Unavailable)" : "Rate Status",
        rateExpanded);
    rateDetails.setVisibility(rateExpanded ? View.VISIBLE : View.GONE);
  }

  private void updateHeading(TextView heading, String title, boolean expanded) {
    CollapsibleHeading.update(ui, heading, title, expanded, muted);
  }

  private void setReportContent(int index, String content, boolean collapsible) {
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
      rateSummary.setText(
          rateStatusSummary(systemServerStatus)
              + "\n\u2022 Last reported: "
              + formatTime(snapshots.getString("system_server_at", "")));
      for (int i = 0; i < REPORT_SOURCES.length; i++) {
        String source = REPORT_SOURCES[i];
        String status = snapshots.getString(source + "_status", "");
        setReportContent(i, reportText(snapshots, source, status), !status.isEmpty());
      }
      rateUnavailable = false;
      updateRateSection();
      return true;
    } catch (RuntimeException error) {
      rateUnavailable = true;
      updateRateSection();
      rateSummary.setText("Rate status unavailable.");
      for (int i = 0; i < reports.length; i++)
        setReportContent(i, "Unable to load diagnostics: " + error.getClass().getSimpleName(), true);
      return false;
    }
  }

  private String rateStatusSummary(String status) {
    return "\u2022 Requested default maximum: "
        + DiagnosticRate.label(rateStatusField(status, "requestedDefaultMax"))
        + "\n\u2022 App policy rate: "
        + DiagnosticRate.label(rateStatusField(status, "effectiveAppRate"))
        + "\n\u2022 LTPO-X policy cap: "
        + DiagnosticRate.label(rateStatusField(status, "systemPolicyCap"))
        + "\n\u2022 LTPO-X cap source: "
        + rateStatusField(status, "capReason")
        + "\n\u2022 Last resolved maximum rates (physical/render): "
        + DiagnosticRate.label(rateStatusField(status, "resolvedPhysicalMax"))
        + " / "
        + DiagnosticRate.label(rateStatusField(status, "resolvedRenderMax"))
        + "\n\u2022 Configured animation rate: "
        + DiagnosticRate.label(rateStatusField(status, "animationRate"))
        + "\n\u2022 Modified animation votes: "
        + rateStatusField(status, "animationVotes")
        + "\n\u2022 Last observed adaptive app picker (may be stale): "
        + rateStatusField(status, "adaptivePicker")
        + "\n\u2022 Last observed keyboard bounds (may be stale): "
        + rateStatusField(status, "imeBounds")
        + "\n\u2022 Configuration: "
        + rateStatusField(status, "configStatus")
        + "\n\u2022 Vendor app vote: "
        + rateStatusField(status, "vendorAppRequest")
        + "\n\u2022 Panel rate: "
        + ("unverified".equals(rateStatusField(status, "panelRate"))
            ? "Unverified"
            : rateStatusField(status, "panelRate"));
  }

  private String rateStatusField(String status, String name) {
    int blockStart = status.indexOf("rateStatus{");
    if (blockStart < 0) return "Unknown";
    int blockEnd = status.indexOf('}', blockStart);
    int valueStart = status.indexOf(name + "=", blockStart);
    if (blockEnd < 0 || valueStart < 0 || valueStart >= blockEnd) return "Unknown";
    valueStart += name.length() + 1;
    int valueEnd = status.indexOf(';', valueStart);
    if (valueEnd < 0 || valueEnd > blockEnd) valueEnd = blockEnd;
    return status.substring(valueStart, valueEnd);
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
