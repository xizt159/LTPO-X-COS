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
  private int background, card, ink, muted, accent;
  private TextView rateSummary, report;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    buildView();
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

  private void buildView() {
    boolean dark =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    background = dark ? 0xff101214 : 0xfff3f5f7;
    card = dark ? 0xff1d2226 : Color.WHITE;
    ink = dark ? 0xffedf3f5 : 0xff172327;
    muted = dark ? 0xffa3b1b9 : 0xff62737b;
    accent = 0xff56c8d7;
    getWindow().setStatusBarColor(background);
    getWindow().setNavigationBarColor(background);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            dark
                ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(20), dp(16), dp(20), dp(18));
    root.setClipToPadding(false);
    root.setBackgroundColor(background);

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
    root.addView(header);

    TextView note =
        text(
            "Latest reported scene; opening Diagnostics may change the foreground scene."
                + " Reports are limited to one every 10 seconds per component."
                + " Resolved maximum rates are not panel measurements and can include other votes.",
            13,
            muted);
    LinearLayout.LayoutParams noteParams =
        new LinearLayout.LayoutParams(-1, -2);
    noteParams.setMargins(0, dp(8), 0, dp(16));
    root.addView(note, noteParams);

    LinearLayout rateCard = new LinearLayout(this);
    rateCard.setOrientation(LinearLayout.VERTICAL);
    rateCard.setPadding(dp(12), dp(10), dp(12), dp(10));
    rateCard.setBackground(shape(card, 12));
    TextView rateTitle = text("Rate status", 15, ink);
    rateTitle.setTypeface(null, Typeface.BOLD);
    rateCard.addView(rateTitle);
    rateSummary = text("", 13, muted);
    rateSummary.setPadding(0, dp(6), 0, 0);
    rateCard.addView(rateSummary);
    LinearLayout.LayoutParams rateCardParams = new LinearLayout.LayoutParams(-1, -2);
    rateCardParams.setMargins(0, 0, 0, dp(12));

    ScrollView scroll = new RoundedScrollView(this);
    LinearLayout content = new LinearLayout(this);
    content.setOrientation(LinearLayout.VERTICAL);
    content.setPadding(dp(20), 0, dp(20), 0);
    content.addView(rateCard, rateCardParams);
    report = text("", 13, ink);
    report.setTypeface(Typeface.MONOSPACE);
    report.setTextIsSelectable(true);
    report.setPadding(dp(12), dp(12), dp(12), dp(12));
    report.setBackground(shape(card, 12));
    content.addView(report, new LinearLayout.LayoutParams(-1, -2));
    scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
    LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
    scrollParams.setMargins(-dp(20), 0, -dp(20), 0);
    root.addView(scroll, scrollParams);
    setContentView(root);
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
      StringBuilder value = new StringBuilder();
      String systemServerStatus = snapshots.getString("system_server_status", "");
      rateSummary.setText(
          rateStatusSummary(systemServerStatus)
              + "\nLast reported: "
              + formatTime(snapshots.getString("system_server_at", "")));
      append(value, snapshots, "system_server", "System server");
      append(value, snapshots, "systemui", "SystemUI");
      append(value, snapshots, "aod", "OPlus AOD");
      report.setText(value.toString());
      return true;
    } catch (RuntimeException error) {
      rateSummary.setText("Rate status unavailable.");
      report.setText("Unable to load diagnostics: " + error.getClass().getSimpleName());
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

  private void append(StringBuilder output, Bundle snapshots, String source, String title) {
    output.append(title).append('\n');
    String status = snapshots.getString(source + "_status", "");
    String reportedAt = snapshots.getString(source + "_at", "");
    if (status.isEmpty()) {
      output.append("No status has been reported yet.\n");
    } else {
      output.append("Last reported: ").append(formatTime(reportedAt)).append('\n');
      output.append(status).append('\n');
    }
    output.append('\n');
  }

  private String formatTime(String value) {
    try {
      return DateFormat.getDateTimeInstance().format(new Date(Long.parseLong(value)));
    } catch (NumberFormatException error) {
      return "unknown";
    }
  }
}
