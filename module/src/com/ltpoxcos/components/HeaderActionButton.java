package com.ltpoxcos;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared layout for toolbar actions. */
final class HeaderActionButton {
  private HeaderActionButton() {}

  static LinearLayout add(MainActivity ui, LinearLayout parent, String label, View icon,
      String description, String tooltip, Runnable click) {
    LinearLayout button = ScreenLayout.vertical(ui);
    button.setGravity(Gravity.CENTER);
    button.setPadding(ui.dp(3), ui.dp(4), ui.dp(3), ui.dp(4));
    button.setMinimumHeight(ui.dp(56));
    button.setBackground(ui.ripple(ui.card, 16));
    button.addView(icon, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
    TextView caption = ui.text(label, 10, ui.ink);
    caption.setIncludeFontPadding(false);
    caption.setPadding(0, 0, 0, 0);
    caption.setGravity(Gravity.CENTER);
    button.addView(caption);
    button.setContentDescription(description);
    button.setTooltipText(tooltip);
    button.setOnClickListener(v -> click.run());
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ui.dp(48), -2);
    params.setMargins(ui.dp(8), 0, 0, 0);
    parent.addView(button, params);
    return button;
  }
}
