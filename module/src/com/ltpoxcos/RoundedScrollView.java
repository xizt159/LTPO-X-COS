package com.ltpoxcos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RenderNode;
import android.os.Build;
import android.widget.ScrollView;

final class RoundedScrollView extends ScrollView {
  private final Path clip = new Path();
  private final float inset, radius;
  private final RenderNode content;

  RoundedScrollView(Context context) {
    this(context, false);
  }

  RoundedScrollView(Context context, boolean recordContent) {
    super(context);
    content = recordContent && Build.VERSION.SDK_INT >= 31 ? new RenderNode("scroll content") : null;
    inset = ScreenLayout.horizontalInset(context);
    radius = ScreenLayout.dp(context, ScreenLayout.CARD_RADIUS_DP);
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
    if (content != null && canvas.isHardwareAccelerated()) {
      content.setPosition(0, 0, getWidth(), getHeight());
      Canvas recording = content.beginRecording();
      recording.translate(-getScrollX(), -getScrollY());
      drawClippedContent(recording);
      content.endRecording();
      int save = canvas.save();
      canvas.translate(getScrollX(), getScrollY());
      canvas.drawRenderNode(content);
      canvas.restoreToCount(save);
    } else {
      drawClippedContent(canvas);
    }
  }

  RenderNode recordedContent() {
    return content;
  }

  private void drawClippedContent(Canvas canvas) {
    // Clip the content, not the scrollbar at the edge of the view.
    int save = canvas.save();
    canvas.translate(getScrollX(), getScrollY());
    canvas.clipPath(clip);
    canvas.translate(-getScrollX(), -getScrollY());
    super.dispatchDraw(canvas);
    canvas.restoreToCount(save);
  }

  @Override
  protected void onDetachedFromWindow() {
    if (content != null) content.discardDisplayList();
    super.onDetachedFromWindow();
  }
}
