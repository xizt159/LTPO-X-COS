package com.ltpoxcos;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class ScreenLayout {
  static final int CARD_RADIUS_DP = 12;
  static final int CARD_SPACING_DP = 20;
  static final int LAST_CARD_SPACING_DP = 12;
  static final int RIPPLE_COLOR = 0x33000000;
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

  static LinearLayout card(Context context, int color) {
    LinearLayout card = new LinearLayout(context);
    card.setOrientation(LinearLayout.VERTICAL);
    int padding = dp(context, 8);
    card.setPadding(padding, padding, padding, padding);
    GradientDrawable background = new GradientDrawable();
    background.setColor(color);
    background.setCornerRadius(dp(context, CARD_RADIUS_DP));
    card.setBackground(background);
    return card;
  }

  static TextView cardHeading(Context context, String title, int color) {
    TextView heading = new TextView(context);
    heading.setText(title);
    heading.setTextSize(14);
    heading.setTextColor(color);
    heading.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
    heading.setAccessibilityHeading(true);
    return heading;
  }

  static LinearLayout.LayoutParams cardParams(Context context, boolean last) {
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.setMargins(0, 0, 0, dp(context, last ? LAST_CARD_SPACING_DP : CARD_SPACING_DP));
    return params;
  }

  static RippleDrawable ripple(Context context, int color, int radius) {
    GradientDrawable background = new GradientDrawable();
    background.setColor(color);
    background.setCornerRadius(dp(context, radius));
    GradientDrawable mask = new GradientDrawable();
    mask.setColor(Color.WHITE);
    mask.setCornerRadius(dp(context, radius));
    return new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), background, mask);
  }

  static TextView info(Context context, String message, int color, int accent) {
    TextView disclosure = new TextView(context);
    disclosure.setTextSize(12);
    disclosure.setTextColor(color);
    disclosure.setIncludeFontPadding(false);
    disclosure.setGravity(Gravity.START);
    disclosure.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
    // Measure the actual available width, including the info icon and scaled font.
    final CharSequence full = infoText(message, accent);
    disclosure.setText(full);
    disclosure.addOnLayoutChangeListener(
        (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
          int width = right - left - disclosure.getCompoundPaddingLeft()
              - disclosure.getCompoundPaddingRight();
          if (width <= 0) return;
          boolean shortHint = message.indexOf('\n') < 0
              && android.text.Layout.getDesiredWidth(full, disclosure.getPaint()) <= width;
          if (Boolean.valueOf(shortHint).equals(disclosure.getTag())) return;
          disclosure.setTag(shortHint);
          disclosure.setBackground(shortHint ? null : ripple(context, Color.TRANSPARENT, 12));
          disclosure.setOnClickListener(shortHint ? null : clicked -> {
            boolean expanded = disclosure.getText().equals(full);
            disclosure.setText(expanded ? infoText("Tap to show info", accent) : full);
            disclosure.setContentDescription(
                expanded ? "Show information" : "Hide information. " + message);
          });
          disclosure.setClickable(!shortHint);
          disclosure.setFocusable(!shortHint);
          disclosure.setText(shortHint ? full : infoText("Tap to show info", accent));
          disclosure.setContentDescription(shortHint ? null : "Show information");
        });
    return disclosure;
  }

  private static CharSequence infoText(String message, int accent) {
    String prefix = "\u2139\uFE0E  ";
    SpannableString text = new SpannableString(prefix + message);
    text.setSpan(new ForegroundColorSpan(accent), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return text;
  }
}
