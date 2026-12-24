package com.ltpoxcos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.widget.ScrollView;

final class RoundedScrollView extends ScrollView {
  private final Path clip = new Path();
  private final float inset, radius;

  RoundedScrollView(Context context) {
    super(context);
    float density = getResources().getDisplayMetrics().density;
    inset = (int) (20 * density + 0.5f);
    radius = (int) (12 * density + 0.5f);
  }

  @Override
  protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
    super.onSizeChanged(width, height, oldWidth, oldHeight);
    clip.reset();
    clip.addRoundRect(inset, 0, Math.max(inset, width - inset), height, radius, radius,
        Path.Direction.CW);
  }

  @Override
  protected void dispatchDraw(Canvas canvas) {
    // Clip the content, not the scrollbar at the edge of the view.
    int save = canvas.save();
    canvas.translate(getScrollX(), getScrollY());
    canvas.clipPath(clip);
    canvas.translate(-getScrollX(), -getScrollY());
    super.dispatchDraw(canvas);
    canvas.restoreToCount(save);
  }
}
