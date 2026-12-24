package com.ltpoxcos;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;

final class ScreenLayout {
  static final int CARD_RADIUS_DP = 12;
  private static final int HORIZONTAL_INSET_DP = 20;

  private ScreenLayout() {}

  static int horizontalInset(Context context) {
    return dp(context, HORIZONTAL_INSET_DP);
  }

  static int dp(Context context, float value) {
    return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
  }

  static void styleSystemBars(Activity activity, int background, boolean dark) {
    Window window = activity.getWindow();
    window.setStatusBarColor(background);
    window.setNavigationBarColor(background);
    window.getDecorView().setSystemUiVisibility(
        dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  }

  static LinearLayout root(Context context, int background, int bottomPaddingDp) {
    LinearLayout root = new LinearLayout(context);
    root.setOrientation(LinearLayout.VERTICAL);
    int inset = horizontalInset(context);
    root.setPadding(inset, dp(context, 16), inset, dp(context, bottomPaddingDp));
    root.setClipToPadding(false);
    root.setBackgroundColor(background);
    return root;
  }

  static ScrollView addScroll(LinearLayout root) {
    Context context = root.getContext();
    ScrollView scroll = new RoundedScrollView(context);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 0, 1);
    int inset = horizontalInset(context);
    params.setMargins(-inset, 0, -inset, 0);
    root.addView(scroll, params);
    return scroll;
  }

  static LinearLayout scrollContent(Context context) {
    LinearLayout content = new LinearLayout(context);
    content.setOrientation(LinearLayout.VERTICAL);
    int inset = horizontalInset(context);
    content.setPadding(inset, 0, inset, 0);
    return content;
  }
}
