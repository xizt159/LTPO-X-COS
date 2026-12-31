package com.ltpoxcos;

import android.app.AlertDialog;
import java.util.function.IntConsumer;

/** Common single-choice dialog for selection feature rows. */
final class ChoiceDialog {
  private ChoiceDialog() {}

  static void show(MainActivity ui, String title, String[] choices, int selected, IntConsumer change) {
    new AlertDialog.Builder(ui)
        .setTitle(title)
        .setSingleChoiceItems(choices, selected, (dialog, index) -> {
          change.accept(index);
          dialog.dismiss();
          ui.renderPreservingScroll();
        })
        .setNegativeButton("Cancel", null)
        .show();
  }
}
