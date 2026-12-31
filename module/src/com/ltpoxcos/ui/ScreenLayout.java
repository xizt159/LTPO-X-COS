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
    card.setBackground(shape(context, color, CARD_RADIUS_DP));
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

  static void addDivider(LinearLayout parent, int color) {
    Context context = parent.getContext();
    View line = new View(context);
    line.setBackgroundColor(color);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(context, 1));
    params.setMargins(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4));
    parent.addView(line, params);
  }

  static LinearLayout.LayoutParams cardParams(Context context, boolean last) {
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
    params.setMargins(0, 0, 0, dp(context, last ? LAST_CARD_SPACING_DP : CARD_SPACING_DP));
    return params;
  }

  static LinearLayout vertical(Context context) {
    LinearLayout layout = new LinearLayout(context);
    layout.setOrientation(LinearLayout.VERTICAL);
    return layout;
  }

  static TextView text(Context context, String value, int size, int color) {
    TextView view = new TextView(context);
    view.setText(value);
    view.setTextSize(size);
    view.setTextColor(color);
    view.setPadding(0, dp(context, 3), 0, dp(context, 3));
    return view;
  }

  static GradientDrawable shape(Context context, int color, int radius) {
    GradientDrawable background = new GradientDrawable();
    background.setColor(color);
    background.setCornerRadius(dp(context, radius));
    return background;
  }

  static RippleDrawable ripple(Context context, int color, int radius) {
    return new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR),
        shape(context, color, radius), shape(context, Color.WHITE, radius));
  }

  static RippleDrawable outlinedRipple(Context context, int color, int radius, int strokeColor) {
    GradientDrawable content = shape(context, color, radius);
    content.setStroke(dp(context, 1), strokeColor);
    return new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR),
        content, shape(context, Color.WHITE, radius));
  }

  static TextView info(Context context, String message, int color, int accent) {
    final CharSequence full = infoText(message, accent);
    final CharSequence collapsed = infoText("Tap to show info", accent);
    TextView disclosure = new TextView(context) {
      private Boolean shortHint;

      @Override
      protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // Choose the visible text before TextView measures its height.
        int width = View.MeasureSpec.getSize(widthMeasureSpec)
            - getCompoundPaddingLeft() - getCompoundPaddingRight();
        boolean fits = message.indexOf('\n') < 0
            && (View.MeasureSpec.getMode(widthMeasureSpec) == View.MeasureSpec.UNSPECIFIED
                || (width > 0 && android.text.Layout.getDesiredWidth(full, getPaint()) <= width));
        if (!Boolean.valueOf(fits).equals(shortHint)) {
          shortHint = fits;
          setBackground(fits ? null : ripple(context, Color.TRANSPARENT, 12));
          setOnClickListener(fits ? null : clicked -> {
            boolean expanded = getText().equals(full);
            setText(expanded ? collapsed : full);
            setContentDescription(expanded ? "Show information" : "Hide information. " + message);
          });
          setClickable(!fits);
          setFocusable(!fits);
          setText(fits ? full : collapsed);
          setContentDescription(fits ? null : "Show information");
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
      }
    };
    disclosure.setTextSize(12);
    disclosure.setTextColor(color);
    disclosure.setIncludeFontPadding(false);
    disclosure.setGravity(Gravity.START);
    disclosure.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
    disclosure.setText(collapsed);
    return disclosure;
  }

  private static CharSequence infoText(String message, int accent) {
    String prefix = "\u2139\uFE0E  ";
    SpannableString text = new SpannableString(prefix + message);
    text.setSpan(new ForegroundColorSpan(accent), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return text;
  }
}
