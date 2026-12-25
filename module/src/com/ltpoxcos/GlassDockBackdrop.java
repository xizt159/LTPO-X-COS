package com.ltpoxcos;

import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

@TargetApi(31)
final class GlassDockBackdrop extends FrameLayout {
  private final View source;
  private final int background;
  private final int blurPadding;
  private final float cornerRadius;
  private final RenderNode backdrop = new RenderNode("dock backdrop");
  private final Path clip = new Path();
  private final int[] sourceLocation = new int[2];
  private final int[] dockLocation = new int[2];
  private final ViewTreeObserver.OnScrollChangedListener scrollListener = this::invalidate;
  private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::invalidate;
  private final ViewTreeObserver.OnPreDrawListener drawListener;

  GlassDockBackdrop(Context context, View source, int background) {
    super(context);
    this.source = source;
    this.background = background;
    setWillNotDraw(false);
    drawListener =
        () -> {
          if (source.isDirty()) invalidate();
          return true;
        };
    blurPadding = ScreenLayout.dp(context, 32);
    cornerRadius = ScreenLayout.dp(context, 28);
    float radius = ScreenLayout.dp(context, 20);
    backdrop.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
  }

  @Override
  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    ViewTreeObserver observer = source.getViewTreeObserver();
    observer.addOnScrollChangedListener(scrollListener);
    observer.addOnGlobalLayoutListener(layoutListener);
    observer.addOnPreDrawListener(drawListener);
  }

  @Override
  protected void onDetachedFromWindow() {
    ViewTreeObserver observer = source.getViewTreeObserver();
    if (observer.isAlive()) {
      observer.removeOnScrollChangedListener(scrollListener);
      observer.removeOnGlobalLayoutListener(layoutListener);
      observer.removeOnPreDrawListener(drawListener);
    }
    backdrop.discardDisplayList();
    super.onDetachedFromWindow();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    clip.reset();
    clip.addRoundRect(0, 0, getWidth(), getHeight(), cornerRadius, cornerRadius, Path.Direction.CW);
    int save = canvas.save();
    canvas.clipPath(clip);
    if (!canvas.isHardwareAccelerated()) {
      canvas.drawColor(background);
    } else {
      int width = getWidth() + blurPadding * 2;
      int height = getHeight() + blurPadding * 2;
      backdrop.setPosition(0, 0, width, height);
      Canvas recording = backdrop.beginRecording(width, height);
      recording.drawColor(background);
      source.getLocationInWindow(sourceLocation);
      getLocationInWindow(dockLocation);
      recording.translate(
          blurPadding + sourceLocation[0] - dockLocation[0] - source.getScrollX(),
          blurPadding + sourceLocation[1] - dockLocation[1] - source.getScrollY());
      source.draw(recording);
      backdrop.endRecording();
      canvas.translate(-blurPadding, -blurPadding);
      canvas.drawRenderNode(backdrop);
    }
    canvas.restoreToCount(save);
  }
}
