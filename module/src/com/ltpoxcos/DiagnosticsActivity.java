package com.ltpoxcos;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.Date;

public final class DiagnosticsActivity extends Activity {
  private int background, card, ink, muted, accent;
  private TextView report;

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
    root.setPadding(dp(20), dp(16), dp(20), dp(12));
    root.setBackgroundColor(background);

    LinearLayout header = new LinearLayout(this);
    header.setGravity(Gravity.CENTER_VERTICAL);
    TextView back = text("‹", 28, ink);
    back.setIncludeFontPadding(false);
    back.setGravity(Gravity.CENTER);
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
          refresh.postDelayed(() -> refresh.setEnabled(true), 500L);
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
            "Status snapshots reported by system components. This view does not read system logcat.",
            13,
            muted);
    LinearLayout.LayoutParams noteParams =
        new LinearLayout.LayoutParams(-1, -2);
    noteParams.setMargins(0, dp(8), 0, dp(16));
    root.addView(note, noteParams);

    ScrollView scroll = new ScrollView(this);
    scroll.setBackground(shape(card, 12));
    scroll.setClipToOutline(true);
    report = text("", 13, ink);
    report.setTypeface(Typeface.MONOSPACE);
    report.setTextIsSelectable(true);
    report.setPadding(dp(12), dp(12), dp(12), dp(12));
    report.setBackgroundColor(Color.TRANSPARENT);
    scroll.addView(report, new ScrollView.LayoutParams(-1, -2));
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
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
      append(value, snapshots, "system_server", "System server");
      append(value, snapshots, "systemui", "SystemUI");
      append(value, snapshots, "aod", "OPlus AOD");
      report.setText(value.toString());
      return true;
    } catch (RuntimeException error) {
      report.setText("Unable to load diagnostics: " + error.getClass().getSimpleName());
      return false;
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
