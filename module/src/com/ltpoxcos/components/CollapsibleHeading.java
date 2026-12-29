package com.ltpoxcos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.widget.TextView;

/** Shared collapsible section label and vertically centered disclosure indicator. */
final class CollapsibleHeading {
  private CollapsibleHeading() {}

  static void update(Context context, TextView heading, String title, boolean expanded, int muted) {
    update(context, heading, title, expanded, muted, false);
  }

  static void updateWarning(
      Context context, TextView heading, String title, boolean expanded, int muted) {
    update(context, heading, title, expanded, muted, true);
  }

  private static void update(
      Context context, TextView heading, String title, boolean expanded, int muted, boolean warning) {
    SpannableString label = new SpannableString((warning ? " " : "") + title + " ");
    if (warning) {
      label.setSpan(
          new CenteredWarningIconSpan(context, heading.getCurrentTextColor()), 0, 1,
          Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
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

  /** Draw the warning against the text baseline, independent of system glyph metrics. */
  private static final class CenteredWarningIconSpan extends ReplacementSpan {
    private final int gap;
    private final int color;

    CenteredWarningIconSpan(Context context, int color) {
      gap = ScreenLayout.dp(context, 6);
      this.color = color;
    }

    private float size(Paint paint) {
      return paint.getTextSize();
    }

    @Override
    public int getSize(
        Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
      return (int) Math.ceil(size(paint)) + gap;
    }

    @Override
    public void draw(
        Canvas canvas, CharSequence text, int start, int end, float x,
        int top, int y, int bottom, Paint paint) {
      float size = size(paint);
      float centerX = x + size / 2f;
      float centerY = y + (paint.ascent() + paint.descent()) / 2f;
      float stroke = size * 0.09f;
      float half = (size - stroke) / 2f;

      int originalColor = paint.getColor();
      Paint.Style originalStyle = paint.getStyle();
      float originalWidth = paint.getStrokeWidth();
      Paint.Join originalJoin = paint.getStrokeJoin();
      paint.setColor(color);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(stroke);
      paint.setStrokeJoin(Paint.Join.ROUND);

      Path triangle = new Path();
      triangle.moveTo(centerX, centerY - half);
      triangle.lineTo(centerX + half, centerY + half);
      triangle.lineTo(centerX - half, centerY + half);
      triangle.close();
      canvas.drawPath(triangle, paint);
      canvas.drawLine(centerX, centerY - size * 0.13f,
          centerX, centerY + size * 0.12f, paint);
      paint.setStyle(Paint.Style.FILL);
      canvas.drawCircle(centerX, centerY + size * 0.27f, stroke * 0.65f, paint);

      paint.setStrokeJoin(originalJoin);
      paint.setStrokeWidth(originalWidth);
      paint.setStyle(originalStyle);
      paint.setColor(originalColor);
    }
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
}
