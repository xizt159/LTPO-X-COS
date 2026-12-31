package com.ltpoxcos;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Shared row layout for switches, navigation actions and rate selectors. */
final class FeatureRow {
  private FeatureRow() {}

  static LinearLayout addToggle(MainActivity ui, LinearLayout group, String title,
      String subtitle, String requirement, Switch toggle) {
    return addToggle(ui, group, title, subtitle, requirement, toggle, null);
  }

  /** Optional pending indicator occupies the same control slot, without shifting the labels. */
  static LinearLayout addToggle(MainActivity ui, LinearLayout group, String title,
      String subtitle, String requirement, Switch toggle, View pending) {
    LinearLayout row = add(ui, group, title, subtitle, requirement);
    toggle.setPadding(ui.dp(12), 0, 0, 0);
    if (pending == null) {
      row.addView(toggle);
    } else {
      FrameLayout slot = new FrameLayout(ui);
      slot.addView(toggle, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.RIGHT));
      FrameLayout.LayoutParams indicator = new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER);
      indicator.leftMargin = ui.dp(12);
      slot.addView(pending, indicator);
      row.addView(slot);
    }
    row.setOnClickListener(v -> {
      if (toggle.isEnabled()) toggle.setChecked(!toggle.isChecked());
    });
    return row;
  }

  static LinearLayout addAction(MainActivity ui, LinearLayout group, String title,
      String subtitle, String requirement, boolean selection, Runnable click) {
    View mark;
    if (selection) {
      ImageView icon = new ImageView(ui);
      icon.setImageDrawable(new ExpandMoreIcon(ui.ink));
      icon.setContentDescription("Select");
      mark = icon;
    } else {
      TextView icon = ui.text("↗", 20, ui.ink);
      icon.setIncludeFontPadding(false);
      icon.setGravity(Gravity.CENTER);
      icon.setPadding(0, 0, 0, 0);
      icon.setContentDescription("Open");
      mark = icon;
    }
    return addAction(ui, group, title, subtitle, requirement, mark, click);
  }

  static LinearLayout addAction(MainActivity ui, LinearLayout group, String title,
      String subtitle, String requirement, View mark, Runnable click) {
    LinearLayout row = add(ui, group, title, subtitle, requirement);
    row.addView(mark, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
    row.setOnClickListener(v -> click.run());
    return row;
  }

  private static LinearLayout add(MainActivity ui, LinearLayout group, String title,
      String subtitle, String requirement) {
    LinearLayout row = new LinearLayout(ui);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
    row.setBackground(ui.ripple(Color.TRANSPARENT, ScreenLayout.CARD_RADIUS_DP));
    ui.addSettingCard(group).addView(row);
    LinearLayout labels = ScreenLayout.vertical(ui);
    row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
    addTitle(ui, labels, title, requirement);
    labels.addView(ui.text(subtitle, 12, ui.muted));
    return row;
  }

  private static void addTitle(MainActivity ui, LinearLayout labels, String title,
      String requirement) {
    if (requirement == null) {
      labels.addView(ui.text(title, 16, ui.ink));
      return;
    }
    LinearLayout titleRow = new LinearLayout(ui);
    titleRow.setBaselineAligned(false);
    titleRow.setGravity(Gravity.CENTER_VERTICAL);
    // Keep the badge beside the title, but let long titles wrap rather than clip the badge.
    titleRow.addView(ui.text(title, 16, ui.ink), new LinearLayout.LayoutParams(-2, -2, 1f));
    TextView badge = ui.text(requirement, 8, ui.colors.onAccentContainer);
    badge.setTypeface(null, Typeface.BOLD);
    badge.setGravity(Gravity.CENTER);
    badge.setIncludeFontPadding(false);
    badge.setPadding(ui.dp(5), ui.dp(2), ui.dp(5), ui.dp(2));
    badge.setBackground(ScreenLayout.shape(ui, ui.colors.accentContainer, 7));
    LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, -2);
    chipParams.setMargins(ui.dp(7), 0, 0, 0);
    titleRow.addView(badge, chipParams);
    labels.addView(titleRow, new LinearLayout.LayoutParams(-2, -2));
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
}
