package com.ltpoxcos;

import android.content.Context;
import android.os.Bundle;

final class DiagnosticsReporter {
  private DiagnosticsReporter() {}

  static void publish(Context context, String source, String status) {
    if (context == null) {
      android.util.Log.i(
          "LTPO-X-COS",
          "diagnostics report skipped source=" + source + " context unavailable");
      return;
    }
    Bundle data = new Bundle();
    data.putString("status", status);
    try {
      Bundle result =
          context
              .getContentResolver()
              .call(Config.URI, "diagnostics_write", source, data);
      if (result == null)
        android.util.Log.i(
            "LTPO-X-COS", "diagnostics report failed source=" + source + " empty response");
    } catch (RuntimeException error) {
      android.util.Log.i(
          "LTPO-X-COS",
          "diagnostics report failed source=" + source + " " + error.getClass().getSimpleName());
    }
  }
}
