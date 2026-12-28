package com.ltpoxcos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;

final class DiagnosticsPanel {
  private static final String[] REPORT_SOURCES = {"system_server", "systemui", "aod"};
  private static final String[] REPORT_TITLES = {"System Server", "SystemUI", "OPlus AOD"};
  private final Context context;
  private int card, ink, muted, accent;
  private TextView rateSummary;
  private TextView rateHeading;
  private LinearLayout rateDetails;
  private boolean rateExpanded = true;
  private boolean rateUnavailable;
  private final TextView[] reports = new TextView[REPORT_SOURCES.length];
  private final TextView[] reportHeadings = new TextView[REPORT_SOURCES.length];
  private final boolean[] reportCollapsible = new boolean[REPORT_SOURCES.length];
  private boolean[] reportsExpanded = new boolean[REPORT_SOURCES.length];

  DiagnosticsPanel(Context context, Bundle state) {
    this.context = context;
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

  private int dp(float value) {
    return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
  }

  private TextView text(String value, int size, int color) {
    TextView view = new TextView(context);
    view.setText(value);
    view.setTextSize(size);
    view.setTextColor(color);
    return view;
  }

  private static final class CenteredCollapseIconSpan extends ReplacementSpan {
    private final boolean expanded;
    private final int iconSize;
    private final int iconGap;
    private final int iconColor;

    CenteredCollapseIconSpan(Context context, boolean expanded, int color) {
      float density = context.getResources().getDisplayMetrics().density;
      iconSize = Math.round(8 * density);
      iconGap = Math.round(6 * density);
      this.expanded = expanded;
      this.iconColor = color;
    }

    @Override
    public int getSize(
        Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
      return iconGap + iconSize;
    }

    @Override
    public void draw(
        Canvas canvas,
        CharSequence text,
        int start,
        int end,
        float x,
        int top,
        int y,
        int bottom,
        Paint paint) {
      int originalColor = paint.getColor();
      paint.setColor(iconColor);
      paint.setStyle(Paint.Style.FILL);

      float left = x + iconGap;
      float right = left + iconSize;
      float centerY = (top + bottom) / 2f;
      float topY = centerY - iconSize / 2f;
      float bottomY = centerY + iconSize / 2f;
      float centerX = (left + right) / 2f;

      Path path = new Path();
      if (expanded) {
        path.moveTo(centerX, topY);
        path.lineTo(right, bottomY);
        path.lineTo(left, bottomY);
      } else {
        path.moveTo(left, topY);
        path.lineTo(right, topY);
        path.lineTo(centerX, bottomY);
      }
      path.close();
      canvas.drawPath(path, paint);
      paint.setColor(originalColor);
    }
  }

  void buildView(LinearLayout content) {
    UiColors colors = UiColors.from(context);
    card = colors.card;
    ink = colors.text;
    muted = colors.muted;
    accent = colors.accent;
    LinearLayout header = new LinearLayout(context);
    header.setGravity(Gravity.CENTER_VERTICAL);
    TextView title = text("Diagnostics", 22, ink);
    title.setTypeface(null, Typeface.BOLD);
    title.setIncludeFontPadding(false);
    title.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams titleParams =
        new LinearLayout.LayoutParams(0, dp(42), 1);
    header.addView(title, titleParams);
    TextView refresh = text("Refresh", 14, accent);
    refresh.setIncludeFontPadding(false);
    refresh.setGravity(Gravity.CENTER);
    refresh.setPadding(dp(12), 0, dp(12), 0);
    refresh.setMinWidth(dp(84));
    refresh.setBackground(ScreenLayout.ripple(context, card, 14));
    refresh.setContentDescription("Reload diagnostic snapshots");
    refresh.setOnClickListener(
        v -> {
          refresh.setEnabled(false);
          refresh.postDelayed(() -> refresh.setEnabled(true), 1000L);
          boolean reloaded = refresh();
          Toast.makeText(
                  context,
                  reloaded ? "Diagnostic snapshots reloaded." : "Could not reload diagnostics.",
                  Toast.LENGTH_SHORT)
              .show();
        });
    LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(-2, dp(42));
    refreshParams.setMargins(dp(8), 0, 0, 0);
    TextView export = text("Export", 14, accent);
    export.setIncludeFontPadding(false);
    export.setPadding(dp(12), 0, dp(12), 0);
    export.setContentDescription("Export diagnostic snapshots");
    export.setGravity(Gravity.CENTER);
    export.setBackground(ScreenLayout.ripple(context, card, 14));
    export.setOnClickListener(v -> {
      if (context instanceof MainActivity) {
        StringBuilder snapshot = new StringBuilder();
        for (int i = 0; i < REPORT_SOURCES.length; i++)
          snapshot.append("\n[").append(REPORT_SOURCES[i]).append("]\n")
              .append(i == 0 ? DiagnosticExportFormat.format(reports[i].getText().toString()) : reports[i].getText().toString()).append('\n');
        ((MainActivity) context).exportDiagnostics(snapshot.toString());
      }
    });
    LinearLayout.LayoutParams exportParams = new LinearLayout.LayoutParams(-2, dp(42));
    exportParams.setMargins(dp(8), 0, 0, 0);
    header.addView(export, exportParams);
    header.addView(refresh, refreshParams);
    LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, -2);
    headerParams.bottomMargin = dp(16);
    content.addView(header, headerParams);

    LinearLayout rateCard = ScreenLayout.card(context, card);
    rateHeading = ScreenLayout.cardHeading(context, "", muted);
    rateHeading.setBackground(
        ScreenLayout.ripple(context, Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP));
    rateHeading.setOnClickListener(
        v -> {
          rateExpanded = !rateExpanded;
          updateRateCard();
        });
    rateCard.addView(rateHeading);
    rateDetails = new LinearLayout(context);
    rateDetails.setOrientation(LinearLayout.VERTICAL);
    TextView note =
        ScreenLayout.info(
            context,
            "Latest reported scene; opening LTPO-X may change the foreground scene."
                + " Reports are limited to one every 10 seconds per component."
                + " Resolved maximum rates are not panel measurements and can include other votes.",
            muted,
            accent);
    rateDetails.addView(note, new LinearLayout.LayoutParams(-1, -2));
    View divider = new View(context);
    divider.setBackgroundColor(colors.divider);
    LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
    dividerParams.setMargins(dp(8), dp(4), dp(8), dp(4));
    rateDetails.addView(divider, dividerParams);
    rateSummary = text("", 13, muted);
    rateSummary.setPadding(dp(12), dp(8), dp(12), dp(8));
    rateDetails.addView(rateSummary);
    rateCard.addView(rateDetails);
    updateRateCard();

    content.addView(rateCard, ScreenLayout.cardParams(context, false));
    for (int i = 0; i < REPORT_SOURCES.length; i++) addReportCard(content, i);
    refresh();
  }

  private void addReportCard(LinearLayout content, int index) {
    LinearLayout reportCard = ScreenLayout.card(context, card);

    TextView heading = ScreenLayout.cardHeading(context, "", muted);
    TextView report = text("No status reported yet.", 13, ink);
    report.setTypeface(Typeface.MONOSPACE);
    report.setTextIsSelectable(true);
    report.setPadding(dp(12), dp(8), dp(12), dp(8));
    reports[index] = report;
    reportHeadings[index] = heading;
    heading.setOnClickListener(
        v -> {
          if (!reportCollapsible[index]) return;
          reportsExpanded[index] = !reportsExpanded[index];
          updateReportCard(index);
        });
    updateReportCard(index);
    reportCard.addView(heading, new LinearLayout.LayoutParams(-1, -2));
    reportCard.addView(report, new LinearLayout.LayoutParams(-1, -2));
    content.addView(
        reportCard, ScreenLayout.cardParams(context, index == REPORT_SOURCES.length - 1));
  }

  private void updateReportCard(int index) {
    boolean collapsible = reportCollapsible[index];
    boolean expanded = reportsExpanded[index];
    TextView heading = reportHeadings[index];
    heading.setBackground(
        collapsible
            ? ScreenLayout.ripple(context, Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP)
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

  private void updateRateCard() {
    updateHeading(rateHeading, rateUnavailable ? "Rate Status (Unavailable)" : "Rate Status",
        rateExpanded);
    rateDetails.setVisibility(rateExpanded ? View.VISIBLE : View.GONE);
  }

  private void updateHeading(TextView heading, String title, boolean expanded) {
    collapseHeading(context, heading, title, expanded, muted);
  }

  static void collapseHeading(Context context, TextView heading, String title, boolean expanded, int muted) {
    SpannableString label = new SpannableString(title + " ");
    int icon = label.length() - 1;
    int iconColor =
        Color.argb(
            Math.round(Color.alpha(muted) * 0.7f),
            Color.red(muted), Color.green(muted), Color.blue(muted));
    label.setSpan(
        new CenteredCollapseIconSpan(context, expanded, iconColor), icon, label.length(),
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    heading.setText(label);
    heading.setContentDescription((expanded ? "Collapse " : "Expand ") + title);
  }

  private void setReportContent(int index, String content, boolean collapsible) {
    reports[index].setText(content);
    reportCollapsible[index] = collapsible;
    updateReportCard(index);
  }

  boolean refresh() {
    try {
      Bundle snapshots =
          context.getContentResolver().call(Config.URI, "diagnostics_read", null, null);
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
      updateRateCard();
      return true;
    } catch (RuntimeException error) {
      rateUnavailable = true;
      updateRateCard();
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
