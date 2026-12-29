package com.ltpoxcos;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared primary/secondary action buttons for settings cards. */
final class CardActionButton {
  private CardActionButton() {}

  static TextView add(MainActivity ui, LinearLayout parent, String label,
      boolean enabled, boolean primary, View.OnClickListener callback) {
    TextView button = ui.text(label, 14, ui.ink);
    button.setGravity(Gravity.CENTER);
    button.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(10));
    setState(ui, button, enabled, primary);
    button.setOnClickListener(callback);
    LinearLayout.LayoutParams lp = parent.getOrientation() == LinearLayout.HORIZONTAL
        ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
    parent.addView(button, lp);
    return button;
  }

  static void setState(MainActivity ui, TextView button, boolean enabled, boolean primary) {
    boolean filled = enabled && primary;
    button.setTextColor(filled ? ui.colors.onAccent : ui.ink);
    button.setBackground(filled ? ui.ripple(ui.accent, 16)
        : ui.outlinedRipple(ui.card, 14, ui.colors.divider));
    button.setEnabled(enabled);
    button.setAlpha(enabled ? 1f : .45f);
  }
}
