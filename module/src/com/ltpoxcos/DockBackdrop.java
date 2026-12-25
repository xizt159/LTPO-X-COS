package com.ltpoxcos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.widget.FrameLayout;

final class DockBackdrop extends FrameLayout {
  private final Paint fade = new Paint();

  DockBackdrop(Context context, int background) {
    super(context);
    int inset = ScreenLayout.horizontalInset(context);
    int fadeHeight = ScreenLayout.dp(context, 40);
    int tint = UiColors.dockBackground(background);
    setPadding(inset, fadeHeight, inset, ScreenLayout.dp(context, 8));
    setWillNotDraw(false);
    fade.setShader(
        new LinearGradient(
            0, 0, 0, fadeHeight,
            new int[] {UiColors.alpha(tint, 0), UiColors.alpha(tint, 0x99),
                UiColors.alpha(tint, 0xf2)},
            new float[] {0f, 0.5f, 1f},
            Shader.TileMode.CLAMP));
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    canvas.drawPaint(fade);
  }
}
