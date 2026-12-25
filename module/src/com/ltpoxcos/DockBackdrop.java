package com.ltpoxcos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.widget.FrameLayout;

final class DockBackdrop extends FrameLayout {
  private final Paint fade;

  DockBackdrop(Context context, int background) {
    super(context);
    int inset = ScreenLayout.horizontalInset(context);
    int fadeHeight = Build.VERSION.SDK_INT >= 31 ? ScreenLayout.dp(context, 28) : 0;
    setPadding(inset, fadeHeight, inset, ScreenLayout.dp(context, 8));
    if (fadeHeight > 0) {
      int tint = UiColors.dockBackground(background);
      fade = new Paint();
      fade.setShader(
          new LinearGradient(
              0, 0, 0, fadeHeight,
              new int[] {UiColors.alpha(tint, 0), UiColors.alpha(tint, 0x99),
                  UiColors.alpha(tint, 0xf2)},
              new float[] {0f, 0.5f, 1f},
              Shader.TileMode.CLAMP));
      setWillNotDraw(false);
    } else {
      fade = null;
    }
  }

  int scrollBottomPadding(int tabHeight) {
    int minimum = ScreenLayout.dp(getContext(), 16);
    // The final card already contributes its bottom margin to the clearance.
    int fadeClearance =
        getPaddingTop() + getPaddingBottom()
            - ScreenLayout.dp(getContext(), ScreenLayout.LAST_CARD_SPACING_DP);
    return tabHeight + Math.max(minimum, fadeClearance);
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (fade != null) canvas.drawPaint(fade);
  }

  @Override
  public boolean onTouchEvent(MotionEvent event) {
    return event.getActionMasked() != MotionEvent.ACTION_DOWN || event.getY() >= getPaddingTop();
  }
}
