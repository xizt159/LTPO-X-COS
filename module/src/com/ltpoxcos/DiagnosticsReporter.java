package com.ltpoxcos;

import android.content.Context;
import android.os.Bundle;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class DiagnosticsReporter {
  private static final long COALESCE_MS = 500;
  private static final Map<String, Report> PENDING = new HashMap<>();
  private static final ScheduledExecutorService WRITER =
      Executors.newSingleThreadScheduledExecutor(
          task -> {
            Thread thread = new Thread(task, "LTPO-X-COSDiagnostics");
            thread.setDaemon(true);
            return thread;
          });

  private DiagnosticsReporter() {}

  private static final class Report {
    final Context context;
    final String status;

    Report(Context context, String status) {
      this.context = context;
      this.status = status;
    }
  }

  static void publish(Context context, String source, String status) {
    if (context == null) {
      android.util.Log.i(
          "LTPO-X-COS",
          "diagnostics report skipped source=" + source + " context unavailable");
      return;
    }
    synchronized (PENDING) {
      boolean scheduled = PENDING.containsKey(source);
      PENDING.put(source, new Report(context, status));
      if (!scheduled) {
        try {
          WRITER.schedule(() -> writePending(source), COALESCE_MS, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.RejectedExecutionException error) {
          PENDING.remove(source);
          android.util.Log.i(
              "LTPO-X-COS", "diagnostics scheduling failed source=" + source);
        }
      }
    }
  }

  private static void writePending(String source) {
    Report report;
    synchronized (PENDING) {
      report = PENDING.remove(source);
    }
    Bundle data = new Bundle();
    data.putString("status", report.status);
    try {
      Bundle result =
          report.context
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
