package com.ltpoxcos;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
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
  private static final String[] REPORT_TITLES = {"System server", "SystemUI", "OPlus AOD"};
  private final Context context;
  private int card, ink, muted, accent;
  private TextView rateSummary;
  private final TextView[] reports = new TextView[REPORT_SOURCES.length];
  private final TextView[] reportHeadings = new TextView[REPORT_SOURCES.length];
  private final boolean[] reportsHaveStatus = new boolean[REPORT_SOURCES.length];
  private boolean[] reportsExpanded = {true, true, true};

  DiagnosticsPanel(Context context, Bundle state) {
    this.context = context;
    if (state != null) {
      boolean[] saved = state.getBooleanArray("reportsExpanded");
      if (saved != null && saved.length == reportsExpanded.length) reportsExpanded = saved;
    }
  }

  void saveState(Bundle state) {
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

  private final class CenteredCollapseIconSpan extends ReplacementSpan {
    private final boolean expanded;
    private final int iconSize = dp(8);
    private final int iconGap = dp(6);
    private final int iconColor;

    CenteredCollapseIconSpan(boolean expanded, int color) {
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
    boolean dark =
        (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    card = dark ? 0xff1d2226 : Color.WHITE;
    ink = dark ? 0xffedf3f5 : 0xff172327;
    muted = dark ? 0xffa3b1b9 : 0xff62737b;
    accent = 0xff56c8d7;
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
    refresh.setBackground(buttonRipple(card, 14));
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
    header.addView(refresh, refreshParams);
    LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, -2);
    headerParams.bottomMargin = dp(16);
    content.addView(header, headerParams);

    LinearLayout rateCard = ScreenLayout.card(context, card);
    rateCard.addView(ScreenLayout.cardHeading(context, "Rate status", muted));
    TextView note =
        ScreenLayout.info(
            context,
            "Latest reported scene; opening LTPO-X may change the foreground scene."
                + " Reports are limited to one every 10 seconds per component."
                + " Resolved maximum rates are not panel measurements and can include other votes.",
            muted,
            accent,
            buttonRipple(Color.TRANSPARENT, 12));
    rateCard.addView(note, new LinearLayout.LayoutParams(-1, -2));
    rateSummary = text("", 13, muted);
    rateSummary.setPadding(dp(12), dp(8), dp(12), dp(8));
    rateCard.addView(rateSummary);

    content.addView(rateCard, ScreenLayout.cardParams(context, false));
    for (int i = 0; i < REPORT_SOURCES.length; i++) addReportCard(content, i);
    refresh();
  }

  private void addReportCard(LinearLayout content, int index) {
    LinearLayout reportCard = ScreenLayout.card(context, card);

    TextView heading = ScreenLayout.cardHeading(context, "", muted);
    heading.setBackground(buttonRipple(Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP));
    TextView report = text("", 13, ink);
    report.setTypeface(Typeface.MONOSPACE);
    report.setTextIsSelectable(true);
    report.setPadding(dp(12), dp(8), dp(12), dp(8));
    reports[index] = report;
    reportHeadings[index] = heading;
    heading.setOnClickListener(
        v -> {
          if (!reportsHaveStatus[index]) return;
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
    TextView heading = reportHeadings[index];
    boolean hasStatus = reportsHaveStatus[index];
    boolean expanded = reportsExpanded[index];
    if (hasStatus) {
      SpannableString label =
          new SpannableString(REPORT_TITLES[index] + " ");
      int icon = label.length() - 1;
      int iconColor =
          Color.argb(
              Math.round(Color.alpha(muted) * 0.7f),
              Color.red(muted), Color.green(muted), Color.blue(muted));
      label.setSpan(
          new CenteredCollapseIconSpan(expanded, iconColor), icon, label.length(),
          Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      heading.setText(label);
    } else {
      heading.setText(REPORT_TITLES[index]);
    }
    heading.setContentDescription(
        hasStatus ? (expanded ? "Collapse " : "Expand ") + REPORT_TITLES[index] : null);
    heading.setClickable(hasStatus);
    heading.setFocusable(hasStatus);
    reports[index].setVisibility(!hasStatus || expanded ? View.VISIBLE : View.GONE);
  }

  private void setReportContent(int index, String content, boolean hasStatus) {
    reports[index].setText(content);
    reportsHaveStatus[index] = hasStatus;
    if (!hasStatus) reportsExpanded[index] = true;
    updateReportCard(index);
  }

  private RippleDrawable buttonRipple(int color, int radius) {
    return new RippleDrawable(
        ColorStateList.valueOf(0x6656c8d7), shape(color, radius), shape(Color.WHITE, radius));
  }

  private GradientDrawable shape(int color, int radius) {
    GradientDrawable content = new GradientDrawable();
    content.setColor(color);
    content.setCornerRadius(dp(radius));
    return content;
  }

  boolean refresh() {
    try {
      Bundle snapshots =
          context.getContentResolver().call(Config.URI, "diagnostics_read", null, null);
      if (snapshots == null) throw new IllegalStateException("Diagnostics are unavailable");
      String systemServerStatus = snapshots.getString("system_server_status", "");
      rateSummary.setText(
          rateStatusSummary(systemServerStatus)
              + "\nLast reported: "
              + formatTime(snapshots.getString("system_server_at", "")));
      for (int i = 0; i < REPORT_SOURCES.length; i++) {
        String source = REPORT_SOURCES[i];
        String status = snapshots.getString(source + "_status", "");
        setReportContent(i, reportText(snapshots, source, status), !status.isEmpty());
      }
      return true;
    } catch (RuntimeException error) {
      rateSummary.setText("Rate status unavailable.");
      for (int i = 0; i < reports.length; i++)
        setReportContent(i, "Unable to load diagnostics: " + error.getClass().getSimpleName(), false);
      return false;
    }
  }

  private String rateStatusSummary(String status) {
    return "Requested default maximum: "
        + rateLabel(rateStatusField(status, "requestedDefaultMax"))
        + "\nApp policy rate: "
        + rateLabel(rateStatusField(status, "effectiveAppRate"))
        + "\nLTPO-X policy cap: "
        + rateLabel(rateStatusField(status, "systemPolicyCap"))
        + "\nLTPO-X cap source: "
        + rateStatusField(status, "capReason")
        + "\nLast resolved maximum rates (physical/render): "
        + rateLabel(rateStatusField(status, "resolvedPhysicalMax"))
        + " / "
        + rateLabel(rateStatusField(status, "resolvedRenderMax"))
        + "\nConfigured animation rate: "
        + rateLabel(rateStatusField(status, "animationRate"))
        + "\nModified animation votes: "
        + rateStatusField(status, "animationVotes")
        + "\nLast observed adaptive app picker (may be stale): "
        + rateStatusField(status, "adaptivePicker")
        + "\nLast observed keyboard bounds (may be stale): "
        + rateStatusField(status, "imeBounds")
        + "\nConfiguration: "
        + rateStatusField(status, "configStatus")
        + "\nVendor app vote: "
        + rateStatusField(status, "vendorAppRequest")
        + "\nPanel rate: "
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

  private String rateLabel(String value) {
    if ("none".equals(value)) return "None";
    if ("unknown".equals(value)) return "Unknown";
    if ("0".equals(value)) return "Off";
    try {
      float rate = Float.parseFloat(value);
      if (!Float.isFinite(rate) || rate < 0) return "Unknown";
      return (rate == (int) rate ? Integer.toString((int) rate) : Float.toString(rate)) + " Hz";
    } catch (NumberFormatException ignored) {
      return value;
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
