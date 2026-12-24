package com.ltpoxcos;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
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
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;

public final class DiagnosticsActivity extends Activity {
  private static final String[] REPORT_SOURCES = {"system_server", "systemui", "aod"};
  private static final String[] REPORT_TITLES = {"System server", "SystemUI", "OPlus AOD"};
  private int background, card, ink, muted, accent;
  private TextView rateSummary;
  private final TextView[] reports = new TextView[REPORT_SOURCES.length];
  private final TextView[] reportHeadings = new TextView[REPORT_SOURCES.length];
  private final boolean[] reportsHaveStatus = new boolean[REPORT_SOURCES.length];
  private boolean[] reportsExpanded = {true, true, true};

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    if (state != null) {
      boolean[] saved = state.getBooleanArray("reportsExpanded");
      if (saved != null && saved.length == reportsExpanded.length) reportsExpanded = saved;
    }
    buildView();
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    super.onSaveInstanceState(state);
    state.putBooleanArray("reportsExpanded", reportsExpanded.clone());
  }

  @Override
  protected void onResume() {
    super.onResume();
    refresh();
  }

  private int dp(float value) {
    return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
  }

  private static final class BackArrow extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int size;

    BackArrow(int color, int size) {
      this.size = size;
      paint.setColor(color);
      paint.setStrokeWidth(2);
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
      Path path = new Path();
      path.moveTo(13, 2);
      path.lineTo(3, 12);
      path.lineTo(13, 22);
      path.moveTo(3, 12);
      path.lineTo(21, 12);
      canvas.drawPath(path, paint);
      canvas.restoreToCount(save);
    }

    @Override
    public int getIntrinsicWidth() {
      return size;
    }

    @Override
    public int getIntrinsicHeight() {
      return size;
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

  private TextView text(String value, int size, int color) {
    TextView view = new TextView(this);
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

  private void buildView() {
    boolean dark =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    background = dark ? 0xff101214 : 0xfff3f5f7;
    card = dark ? 0xff1d2226 : Color.WHITE;
    ink = dark ? 0xffedf3f5 : 0xff172327;
    muted = dark ? 0xffa3b1b9 : 0xff62737b;
    accent = 0xff56c8d7;
    ScreenLayout.styleSystemBars(this, background, dark);
    LinearLayout root = ScreenLayout.root(this, background, 15);

    LinearLayout header = new LinearLayout(this);
    header.setGravity(Gravity.CENTER_VERTICAL);
    ImageButton back = new ImageButton(this);
    back.setImageDrawable(new BackArrow(ink, dp(24)));
    back.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
    back.setPadding(dp(11), dp(11), dp(11), dp(11));
    back.setBackground(buttonRipple(card, 21));
    back.setContentDescription("Back");
    back.setOnClickListener(v -> finish());
    header.addView(back, new LinearLayout.LayoutParams(dp(42), dp(42)));
    TextView title = text("Diagnostics", 22, ink);
    title.setTypeface(null, Typeface.BOLD);
    title.setIncludeFontPadding(false);
    title.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams titleParams =
        new LinearLayout.LayoutParams(0, dp(42), 1);
    titleParams.setMargins(dp(8), 0, 0, 0);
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
                  this,
                  reloaded ? "Diagnostic snapshots reloaded." : "Could not reload diagnostics.",
                  Toast.LENGTH_SHORT)
              .show();
        });
    LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(-2, dp(42));
    refreshParams.setMargins(dp(8), 0, 0, 0);
    header.addView(refresh, refreshParams);
    LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, -2);
    headerParams.bottomMargin = dp(16);
    root.addView(header, headerParams);

    LinearLayout rateCard = ScreenLayout.card(this, card);
    rateCard.addView(ScreenLayout.cardHeading(this, "Rate status", muted));
    TextView note =
        ScreenLayout.info(
            this,
            "Latest reported scene; opening Diagnostics may change the foreground scene."
                + " Reports are limited to one every 10 seconds per component."
                + " Resolved maximum rates are not panel measurements and can include other votes.",
            muted,
            accent,
            buttonRipple(Color.TRANSPARENT, 12));
    rateCard.addView(note, new LinearLayout.LayoutParams(-1, -2));
    rateSummary = text("", 13, muted);
    rateSummary.setPadding(dp(12), dp(8), dp(12), dp(8));
    rateCard.addView(rateSummary);

    ScrollView scroll = ScreenLayout.addScroll(root);
    LinearLayout content = ScreenLayout.scrollContent(this);
    content.addView(rateCard, ScreenLayout.cardParams(this, false));
    for (int i = 0; i < REPORT_SOURCES.length; i++) addReportCard(content, i);
    scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
    setContentView(root);
  }

  private void addReportCard(LinearLayout content, int index) {
    LinearLayout reportCard = ScreenLayout.card(this, card);

    TextView heading = ScreenLayout.cardHeading(this, "", muted);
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
    content.addView(reportCard, ScreenLayout.cardParams(this, index == REPORT_SOURCES.length - 1));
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

  private boolean refresh() {
    try {
      Bundle snapshots =
          getContentResolver().call(Config.URI, "diagnostics_read", null, null);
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
