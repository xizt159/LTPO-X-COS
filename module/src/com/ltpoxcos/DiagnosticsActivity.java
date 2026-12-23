package com.ltpoxcos;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.Date;

public final class DiagnosticsActivity extends Activity {
  private int background, ink, muted, accent;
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
    back.setGravity(Gravity.CENTER);
    back.setContentDescription("Back");
    back.setOnClickListener(v -> finish());
    header.addView(back, new LinearLayout.LayoutParams(dp(42), dp(42)));
    TextView title = text("Diagnostics", 22, ink);
    title.setTypeface(null, Typeface.BOLD);
    LinearLayout.LayoutParams titleParams =
        new LinearLayout.LayoutParams(0, -2, 1);
    titleParams.setMargins(dp(8), 0, 0, 0);
    header.addView(title, titleParams);
    TextView refresh = text("Refresh", 14, accent);
    refresh.setGravity(Gravity.CENTER);
    refresh.setPadding(dp(8), dp(8), dp(8), dp(8));
    refresh.setOnClickListener(v -> refresh());
    header.addView(refresh, new LinearLayout.LayoutParams(-2, dp(42)));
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
    report = text("", 13, ink);
    report.setTypeface(Typeface.MONOSPACE);
    report.setTextIsSelectable(true);
    report.setPadding(dp(12), dp(12), dp(12), dp(12));
    report.setBackgroundColor(dark ? 0xff1d2226 : Color.WHITE);
    scroll.addView(report, new ScrollView.LayoutParams(-1, -2));
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
  }

  private void refresh() {
    try {
      Bundle snapshots =
          getContentResolver().call(Config.URI, "diagnostics_read", null, null);
      if (snapshots == null) throw new IllegalStateException("Diagnostics are unavailable");
      StringBuilder value = new StringBuilder();
      append(value, snapshots, "system_server", "System server");
      append(value, snapshots, "systemui", "SystemUI");
      append(value, snapshots, "aod", "OPlus AOD");
      report.setText(value.toString());
    } catch (RuntimeException error) {
      report.setText("Unable to load diagnostics: " + error.getClass().getSimpleName());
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
