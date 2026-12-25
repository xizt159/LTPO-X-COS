package com.ltpoxcos;

import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

@TargetApi(31)
final class GlassDockBackdrop extends FrameLayout {
  private final View source;
  private final View viewport;
  private final int background;
  private final int blurPadding;
  private final float cornerRadius;
  private final RenderNode backdrop = new RenderNode("dock backdrop");
  private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final int[] sourceLocation = new int[2];
  private final int[] viewportLocation = new int[2];
  private final int[] dockLocation = new int[2];
  private final View.OnScrollChangeListener scrollListener =
      (view, x, y, oldX, oldY) -> invalidate();
  private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::invalidate;
  private final ViewTreeObserver.OnPreDrawListener drawListener;

  GlassDockBackdrop(Context context, View source, View viewport, int background) {
    super(context);
    this.source = source;
    this.viewport = viewport;
    this.background = background;
    setWillNotDraw(false);
    int inset = ScreenLayout.horizontalInset(context);
    int fadeHeight = ScreenLayout.dp(context, 40);
    setPadding(inset, fadeHeight, inset, ScreenLayout.dp(context, 8));
    basePaint.setColor(background);
    fadePaint.setShader(
        new LinearGradient(0, 0, 0, fadeHeight, Color.TRANSPARENT, Color.WHITE,
            Shader.TileMode.CLAMP));
    fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    drawListener =
        () -> {
          if (source.isDirty()) invalidate();
          return true;
        };
    blurPadding = ScreenLayout.dp(context, 48);
    cornerRadius = ScreenLayout.dp(context, 28);
    float radius = ScreenLayout.dp(context, 28);
    backdrop.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
  }

  @Override
  protected void onAttachedToWindow() {
    super.onAttachedToWindow();
    ViewTreeObserver observer = source.getViewTreeObserver();
    viewport.setOnScrollChangeListener(scrollListener);
    observer.addOnGlobalLayoutListener(layoutListener);
    observer.addOnPreDrawListener(drawListener);
  }

  @Override
  protected void onDetachedFromWindow() {
    ViewTreeObserver observer = source.getViewTreeObserver();
    if (observer.isAlive()) {
      observer.removeOnGlobalLayoutListener(layoutListener);
      observer.removeOnPreDrawListener(drawListener);
    }
    viewport.setOnScrollChangeListener(null);
    backdrop.discardDisplayList();
    super.onDetachedFromWindow();
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    canvas.drawRoundRect(
        getPaddingLeft(), getPaddingTop(), getWidth() - getPaddingRight(),
        getHeight() - getPaddingBottom(), cornerRadius, cornerRadius, basePaint);
    if (canvas.isHardwareAccelerated()) {
      int width = getWidth() + blurPadding * 2;
      int height = getHeight() + blurPadding * 2;
      backdrop.setPosition(0, 0, width, height);
      Canvas recording = backdrop.beginRecording(width, height);
      recording.drawColor(background);
      source.getLocationInWindow(sourceLocation);
      viewport.getLocationInWindow(viewportLocation);
      getLocationInWindow(dockLocation);
      int viewportX = blurPadding + viewportLocation[0] - dockLocation[0];
      int viewportY = blurPadding + viewportLocation[1] - dockLocation[1];
      recording.clipRect(
          viewportX, viewportY, viewportX + viewport.getWidth(), viewportY + viewport.getHeight());
      recording.translate(
          blurPadding + sourceLocation[0] - dockLocation[0] - source.getScrollX(),
          blurPadding + sourceLocation[1] - dockLocation[1] - source.getScrollY());
      source.draw(recording);
      backdrop.endRecording();
      int layer = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
      int save = canvas.save();
      canvas.translate(-blurPadding, -blurPadding);
      canvas.drawRenderNode(backdrop);
      canvas.restoreToCount(save);
      canvas.drawColor(UiColors.alpha(background, 0x66));
      canvas.drawRect(0, 0, getWidth(), getHeight(), fadePaint);
      canvas.restoreToCount(layer);
    }
  }
}
